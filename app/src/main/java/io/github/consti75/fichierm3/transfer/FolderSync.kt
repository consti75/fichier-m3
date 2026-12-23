package io.github.consti75.fichierm3.transfer

import android.annotation.SuppressLint
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.consti75.fichierm3.FichierApi
import io.github.consti75.fichierm3.RemoteFile
import io.github.consti75.fichierm3.RemoteFolder
import io.github.consti75.fichierm3.Session
import io.github.consti75.fichierm3.writeAtomically
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** Ein 1fichier-Ordner, dessen neue Dateien automatisch aufs Handy geladen werden. */
data class SyncFolder(
    val id: Long,
    val name: String,
    val owner: String? = null,
    val lastRun: Long = 0,
    val lastFound: Int = 0,
    val lastError: String? = null,
)

/**
 * Ordner-Abgleich in eine Richtung: neue Dateien in gewählten 1fichier-Ordnern werden regelmäßig
 * heruntergeladen (nur im WLAN). Gelöscht wird nie etwas, weder am Handy noch bei 1fichier.
 */
class FolderSync private constructor(private val context: Context) {
    private val file = File(context.filesDir, "folder_sync.json")
    private val seenFile = File(context.filesDir, "folder_sync_seen.json")
    private val lock = Mutex()
    private val _folders = MutableStateFlow(read())
    val folders: StateFlow<List<SyncFolder>> = _folders.asStateFlow()

    /** [existing] = false: was jetzt schon im Ordner liegt, wird nicht geladen. */
    suspend fun add(api: FichierApi, folder: RemoteFolder, existing: Boolean) {
        if (!existing) {
            val now = ArrayList<String>()
            walk(api, folder.id, folder.owner) { f, _ -> now += f.url }
            lock.withLock { saveSeen(loadSeen().apply { put(folder.id, now.toMutableSet()) }) }
        }
        set(_folders.value.filterNot { it.id == folder.id } + SyncFolder(folder.id, folder.name, folder.owner))
        schedule()
        runNow()
    }

    suspend fun remove(id: Long) {
        set(_folders.value.filterNot { it.id == id })
        lock.withLock { withContext(Dispatchers.IO) { saveSeen(loadSeen().apply { remove(id) }) } }
        schedule()
    }

    fun clear() {
        _folders.value = emptyList()
        file.delete()
        seenFile.delete()
        schedule()
    }

    fun schedule() {
        val wm = WorkManager.getInstance(context)
        if (_folders.value.isEmpty()) {
            wm.cancelUniqueWork(PERIODIC)
            return
        }
        val request = PeriodicWorkRequestBuilder<FolderSyncWorker>(HOURS, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun runNow() {
        if (_folders.value.isEmpty()) return
        val request = OneTimeWorkRequestBuilder<FolderSyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(ONCE, ExistingWorkPolicy.KEEP, request)
    }

    /** Neue Dateien finden und als Downloads einreihen. */
    suspend fun check(): Int = lock.withLock {
        withContext(Dispatchers.IO) {
            val session = Session.get(context)
            val api = session.api.value ?: return@withContext 0
            if (session.demo.value) return@withContext 0
            val seen = loadSeen()
            var total = 0
            for (f in _folders.value) {
                val known = seen.getOrPut(f.id) { mutableSetOf() }
                val fresh = ArrayList<DownloadItem>()
                var error: String? = null
                try {
                    walk(api, f.id, f.owner) { file, path ->
                        if (file.url !in known) fresh += DownloadItem(file, if (path.isEmpty()) f.name else "${f.name}/$path")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = e.message ?: e.javaClass.simpleName
                }
                // Auch bei einem Fehler unterwegs: was gefunden wurde, laden.
                if (fresh.isNotEmpty()) {
                    TransferManager.get(context).downloadItems(fresh, null, auto = true)
                    fresh.forEach { known += it.file.url }
                    saveSeen(seen)
                    total += fresh.size
                }
                set(_folders.value.map { if (it.id == f.id) it.copy(lastRun = System.currentTimeMillis(), lastFound = fresh.size, lastError = error) else it })
            }
            total
        }
    }

    private suspend fun walk(api: FichierApi, id: Long, owner: String?, onFile: (RemoteFile, String) -> Unit) {
        val todo = ArrayDeque(listOf(id to ""))
        var requests = 0
        while (todo.isNotEmpty() && requests++ < MAX_FOLDERS) {
            val (folder, path) = todo.removeFirst()
            val listing = api.list(folder, owner)
            listing.files.forEach { onFile(it, path) }
            listing.folders.forEach { todo += it.id to if (path.isEmpty()) it.name else "$path/${it.name}" }
        }
    }

    private fun set(list: List<SyncFolder>) {
        _folders.value = list
        val a = JSONArray()
        list.forEach {
            a.put(
                JSONObject().put("id", it.id).put("name", it.name).put("owner", it.owner)
                    .put("run", it.lastRun).put("found", it.lastFound).put("error", it.lastError),
            )
        }
        writeAtomically(file, a.toString())
    }

    private fun read(): List<SyncFolder> = runCatching {
        val a = JSONArray(file.readText())
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            SyncFolder(
                it.getLong("id"), it.optString("name"), it.optString("owner").ifBlank { null },
                it.optLong("run"), it.optInt("found"), it.optString("error").ifBlank { null },
            )
        }
    }.getOrDefault(emptyList())

    private fun loadSeen(): MutableMap<Long, MutableSet<String>> = runCatching {
        val o = JSONObject(seenFile.readText())
        o.keys().asSequence().associateTo(HashMap<Long, MutableSet<String>>()) { k ->
            val a = o.getJSONArray(k)
            k.toLong() to (0 until a.length()).mapTo(HashSet<String>()) { a.getString(it) }
        }
    }.getOrDefault(HashMap())

    private fun saveSeen(seen: Map<Long, Set<String>>) {
        val o = JSONObject()
        seen.forEach { (k, v) -> o.put(k.toString(), JSONArray(v)) }
        writeAtomically(seenFile, o.toString())
    }

    companion object {
        private const val PERIODIC = "folder-sync"
        private const val ONCE = "folder-sync-now"
        private const val HOURS = 6L
        /** So viele Unterordner je Lauf: jede Ebene ist eine Anfrage an 1fichier. */
        private const val MAX_FOLDERS = 60

        @SuppressLint("StaticFieldLeak") // Application-Kontext
        @Volatile private var instance: FolderSync? = null
        fun get(context: Context): FolderSync =
            instance ?: synchronized(this) {
                instance ?: FolderSync(context.applicationContext).also { instance = it }
            }
    }
}

class FolderSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        FolderSync.get(applicationContext).check()
        return Result.success()
    }
}
