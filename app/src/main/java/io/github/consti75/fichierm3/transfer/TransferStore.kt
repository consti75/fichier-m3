package io.github.consti75.fichierm3.transfer

import io.github.consti75.fichierm3.RemoteFile
import android.content.Context
import io.github.consti75.fichierm3.writeAtomically
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class TransferKind { DOWNLOAD, UPLOAD }

enum class TransferStatus { QUEUED, RUNNING, PAUSED, DONE, FAILED, CANCELED;
    val finished get() = this == DONE || this == FAILED || this == CANCELED
}

enum class CheckResult { NONE, RUNNING, OK, BAD }

data class Transfer(
    val id: String,
    val kind: TransferKind,
    val name: String,
    val total: Long,
    val done: Long = 0,
    val status: TransferStatus = TransferStatus.QUEUED,
    val error: String? = null,
    /** Download: Link der Datei bei 1fichier. Upload: Link nach dem Hochladen. */
    val fileUrl: String? = null,
    /** Download: Ziel (content://…). Upload: Quelle (content://… oder Datei im Cache). */
    val localUri: String? = null,
    val contentType: String = "",
    val folderId: Long = 0,
    val folderName: String = "",
    val created: Long = System.currentTimeMillis(),
    /** Bytes pro Sekunde, nur während der Übertragung. */
    val speed: Long = 0,
    /** Von der App selbst eingereiht (Sichern, Abgleich), nicht vom Nutzer angetippt. */
    val auto: Boolean = false,
    /** Download: Unterordner unter „Download/Fichier M3“ (z. B. „Urlaub/Tag 1“). */
    val subPath: String = "",
    /** Wie oft das System die Übertragung im Hintergrund gestoppt hat. */
    val stops: Int = 0,
    /** Passwort eines fremden Links, mit dem Android Keystore verschlüsselt. */
    val sealedPassword: String? = null,
    /** Prüfsumme laut 1fichier (Whirlpool) und Ergebnis der Prüfung nach dem Download. */
    val checksum: String = "",
    val check: CheckResult = CheckResult.NONE,
) {
    val progress: Float get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("kind", kind.name).put("name", name).put("total", total).put("done", done)
        .put("status", status.name).put("error", error).put("fileUrl", fileUrl).put("localUri", localUri)
        .put("contentType", contentType).put("folderId", folderId).put("folderName", folderName)
        .put("created", created).put("auto", auto).put("subPath", subPath).put("stops", stops)
        .put("sealed", sealedPassword).put("checksum", checksum).put("check", check.name)

    companion object {
        fun fromJson(o: JSONObject) = Transfer(
            id = o.getString("id"),
            kind = TransferKind.valueOf(o.getString("kind")),
            name = o.optString("name"),
            total = o.optLong("total", -1),
            done = o.optLong("done"),
            status = TransferStatus.valueOf(o.optString("status", "QUEUED")),
            error = o.optString("error").takeIf { it.isNotBlank() && it != "null" },
            fileUrl = o.optString("fileUrl").takeIf { it.isNotBlank() && it != "null" },
            localUri = o.optString("localUri").takeIf { it.isNotBlank() && it != "null" },
            contentType = o.optString("contentType"),
            folderId = o.optLong("folderId"),
            folderName = o.optString("folderName"),
            created = o.optLong("created"),
            auto = o.optBoolean("auto"),
            subPath = o.optString("subPath"),
            stops = o.optInt("stops"),
            sealedPassword = o.optString("sealed").takeIf { it.isNotBlank() && it != "null" },
            checksum = o.optString("checksum"),
            check = runCatching { CheckResult.valueOf(o.optString("check")) }.getOrDefault(CheckResult.NONE)
                .let { if (it == CheckResult.RUNNING) CheckResult.NONE else it },
        )
    }
}

/**
 * Liste aller Übertragungen, im Speicher und als JSON-Datei (übersteht Neustarts der App).
 * Gespeichert wird gesammelt im Hintergrund: Auch „Alle pausieren“ mit hunderten Dateien schreibt
 * die Liste nur einmal.
 */
class TransferStore private constructor(context: Context) {
    private val file = File(context.filesDir, "transfers.json")
    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<Transfer>> = _items.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val saveNow = Channel<Unit>(Channel.CONFLATED)
    private val saveLater = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            for (x in saveNow) {
                delay(150) // weitere Änderungen mitnehmen
                write()
            }
        }
        scope.launch {
            // Reine Fortschrittsmeldungen: höchstens alle 5 Sekunden
            for (x in saveLater) {
                delay(5000)
                write()
            }
        }
    }

    operator fun get(id: String): Transfer? = _items.value.firstOrNull { it.id == id }

    fun add(transfers: List<Transfer>) {
        if (transfers.isEmpty()) return
        _items.update { it + transfers }
        saveNow.trySend(Unit)
    }

    /** Ändert einen Eintrag. [persist] = false für reine Fortschrittsmeldungen (seltener speichern). */
    fun update(id: String, persist: Boolean = true, change: (Transfer) -> Transfer) {
        _items.update { list -> list.map { if (it.id == id) change(it) else it } }
        (if (persist) saveNow else saveLater).trySend(Unit)
    }

    /** Viele Einträge auf einmal ändern. */
    fun updateAll(ids: Set<String>, change: (Transfer) -> Transfer) {
        if (ids.isEmpty()) return
        _items.update { list -> list.map { if (it.id in ids) change(it) else it } }
        saveNow.trySend(Unit)
    }

    fun remove(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val set = ids.toSet()
        _items.update { list -> list.filterNot { it.id in set } }
        saveNow.trySend(Unit)
    }

    @Synchronized
    private fun write() {
        val array = JSONArray()
        _items.value.forEach { array.put(it.toJson()) }
        runCatching { writeAtomically(file, array.toString()) }
    }

    private fun load(): List<Transfer> = runCatching {
        val array = JSONArray(file.readText())
        (0 until array.length()).map { Transfer.fromJson(array.getJSONObject(it)) }
            // Was beim letzten Beenden lief, steht wieder in der Warteschlange.
            .map { if (it.status == TransferStatus.RUNNING) it.copy(status = TransferStatus.QUEUED, speed = 0) else it }
    }.getOrDefault(emptyList())

    companion object {
        @Volatile private var instance: TransferStore? = null
        fun get(context: Context): TransferStore =
            instance ?: synchronized(this) {
                instance ?: TransferStore(context.applicationContext).also { instance = it }
            }
    }
}

/** Fertig hochgeladene Datei, wie sie bei 1fichier liegt; null, solange es dort noch nichts gibt. */
fun Transfer.remoteFile(): RemoteFile? =
    if (kind == TransferKind.UPLOAD && status == TransferStatus.DONE && fileUrl != null) RemoteFile(name, total.coerceAtLeast(done), fileUrl, "", contentType) else null
