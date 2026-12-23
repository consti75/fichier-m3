package io.github.consti75.fichierm3

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Markierung einer Datei oder eines Ordners: Favorit und/oder Farbe (0 = keine).
 * [owner]: E-Mail, wenn die Datei in einem fremden, freigegebenen Ordner liegt (dann nur lesen).
 */
data class Mark(val entry: Entry, val favorite: Boolean = false, val color: Int = 0, val owner: String? = null)

/** Favoriten und Farben. Nur auf diesem Gerät gespeichert, 1fichier kennt so etwas nicht. */
class Marks internal constructor(private val file: File) {
    private val _state = MutableStateFlow(read())

    /** Schlüssel der Einträge ([Entry.key]) → Markierung. */
    val state: StateFlow<Map<String, Mark>> = _state.asStateFlow()

    fun toggleFavorite(entry: Entry, owner: String? = null) = change(entry, owner) { it.copy(favorite = !it.favorite) }

    /** Dieselbe Farbe noch einmal wählen entfernt sie. */
    fun setColor(entry: Entry, color: Int, owner: String? = null) = change(entry, owner) { it.copy(color = if (it.color == color) 0 else color) }

    private fun change(entry: Entry, owner: String?, block: (Mark) -> Mark) {
        val next = block(_state.value[entry.key] ?: Mark(entry, owner = owner)).copy(entry = entry)
        set(if (next.favorite || next.color != 0) _state.value + (entry.key to next) else _state.value - entry.key)
    }

    /** Nach dem Umbenennen. */
    fun update(key: String, change: (Entry) -> Entry) {
        val mark = _state.value[key] ?: return
        set(_state.value + (key to mark.copy(entry = change(mark.entry))))
    }

    fun remove(keys: Collection<String>) {
        if (keys.any { it in _state.value }) set(_state.value - keys.toSet())
    }

    fun clear() {
        _state.value = emptyMap()
        file.delete()
    }

    @Synchronized
    private fun set(marks: Map<String, Mark>) {
        _state.value = marks
        val a = JSONArray()
        marks.values.forEach { m ->
            val o = JSONObject().put("fav", m.favorite).put("color", m.color).put("owner", m.owner)
            when (val e = m.entry) {
                is Entry.File -> o.put("file", e.file.toJson())
                is Entry.Folder -> o.put("folder", e.folder.toJson())
            }
            a.put(o)
        }
        writeAtomically(file, a.toString())
    }

    private fun read(): Map<String, Mark> = runCatching {
        val a = JSONArray(file.readText())
        (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
            val entry = o.optJSONObject("file")?.let { Entry.File(fileFromJson(it)) } ?: Entry.Folder(folderFromJson(o.getJSONObject("folder")))
            Mark(entry, o.optBoolean("fav"), o.optInt("color"), o.optString("owner").ifEmpty { null })
        }.associateBy { it.entry.key }
    }.getOrDefault(emptyMap())

    companion object {
        /** Farben zum Markieren (1…6). */
        val COLORS = listOf(0xFFE5484D, 0xFFF08C00, 0xFFE2B203, 0xFF2F9E44, 0xFF228BE6, 0xFF9C5BD6)

        @Volatile private var instance: Marks? = null
        fun get(context: Context): Marks = instance ?: synchronized(this) {
            instance ?: Marks(File(context.applicationContext.filesDir, "marks.json")).also { instance = it }
        }
    }
}
