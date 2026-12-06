package io.github.consti75.fichierm3.transfer

import android.content.Context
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
) {
    val progress: Float get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("kind", kind.name).put("name", name).put("total", total).put("done", done)
        .put("status", status.name).put("error", error).put("fileUrl", fileUrl).put("localUri", localUri)
        .put("contentType", contentType).put("folderId", folderId).put("folderName", folderName)
        .put("created", created)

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
        )
    }
}

/** Liste aller Übertragungen, im Speicher und als JSON-Datei (übersteht Neustarts der App). */
class TransferStore private constructor(context: Context) {
    private val file = File(context.filesDir, "transfers.json")
    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<Transfer>> = _items.asStateFlow()
    private var lastSave = 0L

    operator fun get(id: String): Transfer? = _items.value.firstOrNull { it.id == id }

    fun add(transfers: List<Transfer>) {
        _items.update { it + transfers }
        save(force = true)
    }

    /** Ändert einen Eintrag. [persist] = false für reine Fortschrittsmeldungen (seltener speichern). */
    fun update(id: String, persist: Boolean = true, change: (Transfer) -> Transfer) {
        _items.update { list -> list.map { if (it.id == id) change(it) else it } }
        save(force = persist)
    }

    fun remove(ids: Collection<String>) {
        _items.update { list -> list.filterNot { it.id in ids } }
        save(force = true)
    }

    @Synchronized
    private fun save(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSave < 3000) return
        lastSave = now
        val array = JSONArray()
        _items.value.forEach { array.put(it.toJson()) }
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(array.toString())
            tmp.renameTo(file)
        }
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
