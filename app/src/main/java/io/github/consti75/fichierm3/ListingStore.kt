package io.github.consti75.fichierm3

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Merkt sich Ordnerinhalte im Speicher und auf dem Gerät. Beim Öffnen ist der letzte Stand sofort da
 * und wird im Hintergrund aufgefrischt. Eigene Änderungen (löschen, umbenennen, hochladen) werden
 * direkt eingetragen, ohne den Ordner neu abzufragen: 1fichier erlaubt nur eine Abfrage pro Ordner
 * alle 30 Sekunden.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ListingStore private constructor(private val context: Context) {

    /** [fetchedAt] = 0: veraltet, beim nächsten Öffnen neu laden. */
    data class Entry(val listing: Listing, val fetchedAt: Long) {
        val age get() = System.currentTimeMillis() - fetchedAt
    }

    private val dir = File(context.filesDir, "listings")
    private val memory = ConcurrentHashMap<String, Entry>()

    /** Dateizugriffe strikt nacheinander. */
    private val disk = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + disk)

    private val _changes = MutableSharedFlow<String>(extraBufferCapacity = 64)

    /** Schlüssel geänderter Ordner (siehe [key]). */
    val changes: SharedFlow<String> = _changes.asSharedFlow()

    fun key(id: Long, owner: String?) = if (owner == null) "$id" else "$id-" + Integer.toHexString(owner.hashCode())

    /** Nur aus dem Arbeitsspeicher (sofort). */
    fun peek(id: Long, owner: String?): Entry? = memory[key(id, owner)]

    /** Aus dem Speicher, sonst vom Gerät. */
    suspend fun get(id: Long, owner: String?): Entry? {
        val k = key(id, owner)
        memory[k]?.let { return it }
        if (demo()) return null
        val fromDisk = withContext(disk) {
            runCatching { listingFromJson(JSONObject(File(dir, "$k.json").readText())) }.getOrNull()
        } ?: return null
        // Vom letzten App-Start: zeigen, aber immer auffrischen.
        return memory.putIfAbsent(k, Entry(fromDisk, 0)) ?: memory[k]
    }

    fun put(listing: Listing, owner: String?) {
        val k = key(listing.id, owner)
        memory[k] = Entry(listing, System.currentTimeMillis())
        save(k, listing)
    }

    /** Einen bekannten Ordner ändern (unbekannte Ordner werden beim Öffnen ohnehin geladen). */
    fun patch(id: Long, owner: String? = null, change: (Listing) -> Listing) {
        val k = key(id, owner)
        val old = memory[k] ?: return
        val next = old.copy(listing = change(old.listing))
        memory[k] = next
        save(k, next.listing)
        _changes.tryEmit(k)
    }

    /** Dateien überall entfernen, wo sie bekannt sind. */
    fun removeFiles(urls: Set<String>) = forEachListing { l ->
        if (l.files.any { it.url in urls }) l.copy(files = l.files.filterNot { it.url in urls }) else l
    }

    fun changeFiles(urls: Set<String>, change: (RemoteFile) -> RemoteFile) = forEachListing { l ->
        if (l.files.any { it.url in urls }) l.copy(files = l.files.map { if (it.url in urls) change(it) else it }) else l
    }

    fun removeFolder(id: Long) {
        forget(id)
        forEachListing { l -> if (l.folders.any { it.id == id }) l.copy(folders = l.folders.filterNot { it.id == id }) else l }
    }

    fun changeFolder(id: Long, change: (RemoteFolder) -> RemoteFolder) = forEachListing { l ->
        if (l.folders.any { it.id == id }) l.copy(folders = l.folders.map { if (it.id == id) change(it) else it }) else l
    }

    /** Neue Datei (z. B. Upload fertig) eintragen; gibt es die Datei schon, wird sie ersetzt. */
    fun addFile(folderId: Long, file: RemoteFile) = patch(folderId) { l ->
        l.copy(files = l.files.filterNot { it.url == file.url } + file)
    }

    fun markStale(id: Long, owner: String? = null) {
        val k = key(id, owner)
        memory.computeIfPresent(k) { _, e -> e.copy(fetchedAt = 0) }
        _changes.tryEmit(k)
    }

    private fun forget(id: Long) {
        val k = key(id, null)
        memory.remove(k)
        scope.launch { File(dir, "$k.json").delete() }
    }

    fun clear() {
        memory.clear()
        scope.launch { dir.deleteRecursively() }
    }

    private fun forEachListing(change: (Listing) -> Listing) {
        for ((k, e) in memory) {
            val next = change(e.listing)
            if (next !== e.listing) {
                memory[k] = e.copy(listing = next)
                save(k, next)
                _changes.tryEmit(k)
            }
        }
    }

    private fun demo() = Session.get(context).demo.value

    private fun save(k: String, listing: Listing) {
        if (demo()) return
        scope.launch {
            // Inzwischen geändert oder gelöscht? Dann schreibt der spätere Auftrag.
            if (memory[k]?.listing !== listing) return@launch
            runCatching {
                dir.mkdirs()
                writeAtomically(File(dir, "$k.json"), listing.toJson().toString())
            }
        }
    }

    companion object {
        @Volatile private var instance: ListingStore? = null
        fun get(context: Context): ListingStore =
            instance ?: synchronized(this) {
                instance ?: ListingStore(context.applicationContext).also { instance = it }
            }
    }
}

/** Erst daneben schreiben, dann umbenennen: ein Absturz hinterlässt nie eine halbe Datei. */
internal fun writeAtomically(target: File, text: String) {
    val tmp = File(target.parentFile, target.name + ".tmp")
    tmp.writeText(text)
    if (!tmp.renameTo(target)) {
        target.delete()
        tmp.renameTo(target)
    }
}

// ---------- JSON ----------

internal fun RemoteFile.toJson(): JSONObject = JSONObject()
    .put("n", name).put("s", size).put("u", url).put("d", date)
    .put("t", contentType).put("p", hasPassword).put("c", checksum)

internal fun fileFromJson(o: JSONObject) = RemoteFile(
    name = o.optString("n"), size = o.optLong("s"), url = o.optString("u"), date = o.optString("d"),
    contentType = o.optString("t"), hasPassword = o.optBoolean("p"), checksum = o.optString("c"),
)

internal fun RemoteFolder.toJson(): JSONObject = JSONObject()
    .put("i", id).put("n", name).put("o", owner).put("s", shared).put("p", hasPassword).put("d", created)

internal fun folderFromJson(o: JSONObject) = RemoteFolder(
    id = o.optLong("i"), name = o.optString("n"), owner = o.optString("o").takeIf { it.isNotEmpty() },
    shared = o.optBoolean("s"), hasPassword = o.optBoolean("p"), created = o.optString("d"),
)

internal fun Listing.toJson(): JSONObject = JSONObject().put("id", id).put("name", name)
    .put("folders", JSONArray().also { a -> folders.forEach { a.put(it.toJson()) } })
    .put("files", JSONArray().also { a -> files.forEach { a.put(it.toJson()) } })

internal fun listingFromJson(o: JSONObject): Listing {
    val folders = o.getJSONArray("folders")
    val files = o.getJSONArray("files")
    return Listing(
        id = o.getLong("id"),
        name = o.optString("name"),
        folders = (0 until folders.length()).map { folderFromJson(folders.getJSONObject(it)) },
        files = (0 until files.length()).map { fileFromJson(files.getJSONObject(it)) },
    )
}
