@file:androidx.annotation.OptIn(UnstableApi::class)

package io.github.consti75.fichierm3.player

import androidx.media3.common.Metadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.BinaryFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.Charset

data class LyricLine(val timeMs: Long, val text: String)

/** Songtext: mit Zeitmarken ([synced]) oder nur Text. */
data class Lyrics(val lines: List<LyricLine>, val synced: Boolean, val source: String = "") {
    /** Zeile, die bei [positionMs] gesungen wird, oder -1. */
    fun lineAt(positionMs: Long): Int = if (synced) lines.indexOfLast { it.timeMs <= positionMs } else -1
}

private val STAMP = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
private val OFFSET = Regex("""\[offset:\s*([+-]?\d+)]""", RegexOption.IGNORE_CASE)
private val TAG = Regex("""^\[[a-zA-Z#]+:.*]$""")

/** LRC-Format (`[01:23.45]Text`, auch mehrere Marken je Zeile) oder normaler Text. */
fun parseLyrics(raw: String, source: String = ""): Lyrics? {
    val text = raw.trim('\uFEFF', ' ', '\n', '\r', '\u0000')
    if (text.isBlank()) return null
    val shift = OFFSET.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0
    val timed = ArrayList<LyricLine>()
    for (line in text.lineSequence()) {
        val stamps = STAMP.findAll(line).toList()
        if (stamps.isEmpty()) continue
        val words = line.substring(stamps.last().range.last + 1).trim()
        for (m in stamps) {
            val (min, sec, frac) = m.destructured
            val ms = if (frac.isEmpty()) 0 else frac.padEnd(3, '0').toLong()
            timed += LyricLine((min.toLong() * 60_000 + sec.toLong() * 1000 + ms - shift).coerceAtLeast(0), words)
        }
    }
    if (timed.isNotEmpty()) return Lyrics(timed.sortedBy { it.timeMs }, true, source)
    val plain = text.lineSequence().map { it.trim() }.filterNot { TAG.matches(it) }.map { LyricLine(0, it) }.toList()
    return Lyrics(plain, false, source)
}

/** In der Musikdatei gespeicherter Songtext (ID3 „USLT“, Vorbis/FLAC „LYRICS“). */
internal fun embeddedLyrics(metadata: Metadata): String? {
    for (i in 0 until metadata.length()) {
        when (val e = metadata[i]) {
            is VorbisComment -> if (e.key.uppercase() in setOf("LYRICS", "UNSYNCEDLYRICS", "UNSYNCED LYRICS", "SYNCEDLYRICS")) return e.value
            is BinaryFrame -> if (e.id == "USLT" || e.id == "ULT") decodeUslt(e.data)?.let { return it }
        }
    }
    return null
}

/** USLT: 1 Byte Kodierung, 3 Byte Sprache, Beschreibung (mit 0 beendet), Text. */
internal fun decodeUslt(data: ByteArray): String? {
    if (data.size < 5) return null
    val charset: Charset = when (data[0].toInt()) {
        0 -> Charsets.ISO_8859_1
        1 -> Charsets.UTF_16
        2 -> Charsets.UTF_16BE
        3 -> Charsets.UTF_8
        else -> return null
    }
    val wide = data[0].toInt() == 1 || data[0].toInt() == 2
    var i = 4
    while (i < data.size) {
        if (wide) {
            if (i + 1 < data.size && data[i] == 0.toByte() && data[i + 1] == 0.toByte()) { i += 2; break }
            i += 2
        } else {
            if (data[i] == 0.toByte()) { i++; break }
            i++
        }
    }
    if (i >= data.size) return null
    return String(data, i, data.size - i, charset).trim('\u0000').takeIf { it.isNotBlank() }
}

/**
 * Freie Songtext-Datenbank lrclib.net (ohne Anmeldung). Wird nur auf Wunsch benutzt, weil dabei
 * Titel und Interpret an diesen Dienst gehen.
 */
internal object LrcLib {
    suspend fun find(title: String, artist: String, album: String, durationMs: Long): Lyrics? = withContext(Dispatchers.IO) {
        fun q(s: String) = URLEncoder.encode(s, "UTF-8")
        if (artist.isNotBlank()) {
            val url = "https://lrclib.net/api/get?track_name=${q(title)}&artist_name=${q(artist)}" +
                (if (album.isNotBlank()) "&album_name=${q(album)}" else "") +
                (if (durationMs > 0) "&duration=${durationMs / 1000}" else "")
            fetch(url)?.let { lyricsOf(JSONObject(it)) }?.let { return@withContext it }
        }
        val list = fetch("https://lrclib.net/api/search?q=${q("$artist $title".trim())}")?.let { JSONArray(it) } ?: return@withContext null
        val found = (0 until list.length()).map { list.getJSONObject(it) }
        // Nur Treffer mit passender Länge: sonst laufen die Zeitmarken falsch.
        val best = found.firstOrNull { durationMs > 0 && kotlin.math.abs(it.optDouble("duration") - durationMs / 1000.0) < 4 && lyricsOf(it) != null }
        (best ?: found.firstOrNull { lyricsOf(it) != null })?.let { o ->
            lyricsOf(o)?.let { if (best == null && it.synced) it.copy(synced = false) else it }
        }
    }

    private fun lyricsOf(o: JSONObject): Lyrics? {
        fun text(key: String) = if (o.isNull(key)) "" else o.optString(key)
        return parseLyrics(text("syncedLyrics"), "lrclib.net") ?: parseLyrics(text("plainLyrics"), "lrclib.net")
    }

    private fun fetch(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", "FichierM3")
            return if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null
        } finally {
            c.disconnect()
        }
    }
}
