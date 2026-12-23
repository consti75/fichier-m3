package io.github.consti75.fichierm3.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.Session
import io.github.consti75.fichierm3.tr
import io.github.consti75.fichierm3.transfer.TransferManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class BackupConfig(
    val enabled: Boolean = false,
    /** Ordner auf dem Gerät (SAF-Baum-Adressen mit dauerhafter Leseberechtigung). */
    val folders: List<String> = emptyList(),
    val targetId: Long = 0,
    val targetName: String = "",
    val intervalHours: Int = 1,
    val wifiOnly: Boolean = true,
    val chargingOnly: Boolean = false,
    val lastRun: Long = 0,
    val lastFound: Int = 0,
    val lastError: String? = null,
)

/**
 * Automatisches Sichern: prüft regelmäßig (WorkManager, übersteht App-Schließen und Neustart)
 * die gewählten Ordner und reiht neue Dateien als Uploads ein.
 */
class Backup private constructor(private val context: Context) {
    private val prefs = context.getSharedPreferences("backup", Context.MODE_PRIVATE)
    private val seenFile = File(context.filesDir, "backup_seen.json")
    private val _config = MutableStateFlow(read())
    val config: StateFlow<BackupConfig> = _config.asStateFlow()

    fun update(change: (BackupConfig) -> BackupConfig) {
        val next = change(_config.value)
        _config.value = next
        prefs.edit()
            .putBoolean("enabled", next.enabled)
            .putString("folders", JSONArray(next.folders).toString())
            .putLong("target_id", next.targetId)
            .putString("target_name", next.targetName)
            .putInt("interval", next.intervalHours)
            .putBoolean("wifi_only", next.wifiOnly)
            .putBoolean("charging_only", next.chargingOnly)
            .putLong("last_run", next.lastRun)
            .putInt("last_found", next.lastFound)
            .putString("last_error", next.lastError)
            .apply()
    }

    /** Ordner hinzufügen. [includeExisting] = false: was jetzt schon drin ist, wird nicht hochgeladen. */
    suspend fun addFolder(tree: Uri, includeExisting: Boolean) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        update { it.copy(folders = (it.folders + tree.toString()).distinct()) }
        if (!includeExisting) {
            withContext(Dispatchers.IO) {
                val seen = loadSeen()
                val set = seen.getOrPut(tree.toString()) { mutableSetOf() }
                scan(tree).forEach { set += it.key }
                saveSeen(seen)
            }
        }
        schedule()
        runNow()
    }

    fun removeFolder(tree: String) {
        update { it.copy(folders = it.folders - tree) }
        runCatching {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(tree), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val seen = loadSeen()
        seen.remove(tree)
        saveSeen(seen)
        if (_config.value.folders.isEmpty()) update { it.copy(enabled = false) }
        schedule()
    }

    /** Regelmäßige Prüfung ein-/ausschalten bzw. neu einplanen (nach geänderten Einstellungen). */
    fun schedule() {
        val wm = WorkManager.getInstance(context)
        val c = _config.value
        if (!c.enabled || c.folders.isEmpty()) {
            wm.cancelUniqueWork(PERIODIC)
            return
        }
        val request = PeriodicWorkRequestBuilder<BackupWorker>(c.intervalHours.toLong().coerceAtLeast(1), TimeUnit.HOURS)
            .setConstraints(constraints(c))
            .build()
        wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun runNow() {
        val c = _config.value
        if (!c.enabled || c.folders.isEmpty()) return
        val request = OneTimeWorkRequestBuilder<BackupWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(ONCE, ExistingWorkPolicy.KEEP, request)
    }

    private fun constraints(c: BackupConfig) = Constraints.Builder()
        .setRequiredNetworkType(if (c.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .setRequiresCharging(c.chargingOnly)
        .setRequiresBatteryNotLow(true)
        .build()

    /** Eine Prüfung: neue Dateien finden und als Uploads einreihen. Gibt die Anzahl zurück. */
    suspend fun check(): Int = withContext(Dispatchers.IO) {
        val c = _config.value
        if (!c.enabled || Session.get(context).api.value == null || Session.get(context).demo.value) return@withContext 0
        val seen = loadSeen()
        val manager = TransferManager.get(context)
        var found = 0
        var error: String? = null
        for (tree in c.folders) {
            try {
                val set = seen.getOrPut(tree) { mutableSetOf() }
                val fresh = scan(Uri.parse(tree)).filter { it.key !in set }
                if (fresh.isNotEmpty()) {
                    manager.upload(fresh.map { it.uri }, c.targetId, c.targetName.ifEmpty { tr(R.string.my_files) }, auto = true)
                    fresh.forEach { set += it.key }
                    found += fresh.size
                    saveSeen(seen)
                }
            } catch (e: SecurityException) {
                error = "no_access"
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
            }
        }
        update { it.copy(lastRun = System.currentTimeMillis(), lastFound = found, lastError = error) }
        found
    }

    private data class Found(val uri: Uri, val key: String)

    /** Alle Dateien eines Ordnerbaums (bis 8 Ebenen tief, ohne versteckte Dateien). */
    private fun scan(tree: Uri): List<Found> {
        val resolver = context.contentResolver
        val result = mutableListOf<Found>()
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        fun walk(docId: String, depth: Int) {
            if (depth > 8) return
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            resolver.query(
                children,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                ),
                null, null, null,
            )?.use { cur ->
                while (cur.moveToNext()) {
                    val id = cur.getString(0) ?: continue
                    val name = cur.getString(1).orEmpty()
                    if (name.startsWith(".")) continue
                    val mime = cur.getString(2).orEmpty()
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        walk(id, depth + 1)
                    } else {
                        val size = if (cur.isNull(3)) -1 else cur.getLong(3)
                        // Pending-Dateien (z. B. Kamera nimmt noch auf) haben oft Größe 0: später erneut prüfen.
                        if (size == 0L) continue
                        result += Found(DocumentsContract.buildDocumentUriUsingTree(tree, id), "$id|$size")
                    }
                }
            }
        }
        walk(rootId, 0)
        return result
    }

    @Synchronized
    private fun loadSeen(): MutableMap<String, MutableSet<String>> = runCatching {
        val o = JSONObject(seenFile.readText())
        o.keys().asSequence().associateWith { k ->
            val a = o.getJSONArray(k)
            (0 until a.length()).map { a.getString(it) }.toMutableSet()
        }.toMutableMap()
    }.getOrDefault(mutableMapOf())

    @Synchronized
    private fun saveSeen(map: Map<String, Set<String>>) {
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k, JSONArray(v.toList())) }
        val tmp = File(seenFile.parentFile, seenFile.name + ".tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(seenFile)
    }

    private fun read(): BackupConfig = BackupConfig(
        enabled = prefs.getBoolean("enabled", false),
        folders = runCatching {
            val a = JSONArray(prefs.getString("folders", "[]"))
            (0 until a.length()).map { a.getString(it) }
        }.getOrDefault(emptyList()),
        targetId = prefs.getLong("target_id", 0),
        targetName = prefs.getString("target_name", "").orEmpty(),
        intervalHours = prefs.getInt("interval", 1),
        wifiOnly = prefs.getBoolean("wifi_only", true),
        chargingOnly = prefs.getBoolean("charging_only", false),
        lastRun = prefs.getLong("last_run", 0),
        lastFound = prefs.getInt("last_found", 0),
        lastError = prefs.getString("last_error", null),
    )

    companion object {
        private const val PERIODIC = "backup-periodic"
        private const val ONCE = "backup-once"

        @Volatile private var instance: Backup? = null
        fun get(context: Context): Backup =
            instance ?: synchronized(this) {
                instance ?: Backup(context.applicationContext).also { instance = it }
            }

        /** Lesbarer Name eines gewählten Ordners, z. B. „DCIM/Camera“. */
        fun folderLabel(tree: String): String {
            val id = runCatching { DocumentsContract.getTreeDocumentId(Uri.parse(tree)) }.getOrDefault(tree)
            val path = id.substringAfter(':', id)
            val volume = id.substringBefore(':', "")
            return when {
                path.isNotEmpty() -> path
                volume == "primary" -> "/"
                else -> id
            }
        }
    }
}

class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Backup.get(applicationContext).check()
        return Result.success()
    }
}
