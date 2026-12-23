package io.github.consti75.fichierm3.stats

import android.annotation.SuppressLint
import android.content.Context
import io.github.consti75.fichierm3.writeAtomically
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Ein gemerkter Stand der Download-Zahlen. */
data class StatsPoint(val time: Long, val total: Long)

/** Eine einzeln ausgewertete Datei mit ihrem letzten Stand. */
data class PopularFile(val name: String, val total: Long, val time: Long)

/**
 * Merkt sich bei jeder Abfrage die Gesamtzahl (nur auf dem Gerät), damit sichtbar wird, wie viele
 * Downloads seit dem letzten Mal dazugekommen sind. 1fichier selbst nennt nur den aktuellen Stand.
 */
class StatsHistory private constructor(context: Context) {
    private val file = File(context.filesDir, "stats_history.json")

    /** Schlüssel: Link einer Datei, bei Ordnern die Menge der Dateien. */
    fun key(files: List<StatsFile>): String =
        if (files.size == 1) files[0].url else "set:" + files.map { it.url }.sorted().joinToString("|").hashCode() + ":" + files.size

    @Synchronized
    fun record(files: List<StatsFile>, title: String, total: Long): List<StatsPoint> {
        val all = load()
        val key = key(files)
        val entry = all.optJSONObject(key) ?: JSONObject().also { all.put(key, it) }
        val points = points(entry).toMutableList()
        val now = System.currentTimeMillis()
        // Höchstens ein Stand pro Tag: 1fichier aktualisiert die Zahlen nur alle 24 Stunden.
        if (points.isNotEmpty() && now - points.last().time < 12 * 3_600_000L) points[points.lastIndex] = StatsPoint(now, total)
        else points += StatsPoint(now, total)
        entry.put("name", title).put("single", files.size == 1)
            .put("points", JSONArray().apply { points.takeLast(MAX_POINTS).forEach { put(JSONArray().put(it.time).put(it.total)) } })
        val keys = all.keys().asSequence().toList()
        if (keys.size > MAX_ENTRIES) {
            keys.sortedBy { points(all.getJSONObject(it)).lastOrNull()?.time ?: 0 }.take(keys.size - MAX_ENTRIES).forEach { all.remove(it) }
        }
        writeAtomically(file, all.toString())
        return points.takeLast(MAX_POINTS)
    }

    @Synchronized
    fun popular(limit: Int): List<PopularFile> {
        val all = load()
        return all.keys().asSequence().map { all.getJSONObject(it) }.filter { it.optBoolean("single") }
            .mapNotNull { e -> points(e).lastOrNull()?.let { PopularFile(e.optString("name"), it.total, it.time) } }
            .filter { it.total > 0 }.sortedByDescending { it.total }.take(limit).toList()
    }

    @Synchronized
    fun clear() { file.delete() }

    private fun load(): JSONObject = runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject())

    private fun points(entry: JSONObject): List<StatsPoint> {
        val a = entry.optJSONArray("points") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONArray(it) }.map { StatsPoint(it.getLong(0), it.getLong(1)) }
    }

    companion object {
        private const val MAX_POINTS = 60
        private const val MAX_ENTRIES = 500

        @SuppressLint("StaticFieldLeak") // Application-Kontext
        @Volatile private var instance: StatsHistory? = null
        fun get(context: Context): StatsHistory =
            instance ?: synchronized(this) {
                instance ?: StatsHistory(context.applicationContext).also { instance = it }
            }
    }
}
