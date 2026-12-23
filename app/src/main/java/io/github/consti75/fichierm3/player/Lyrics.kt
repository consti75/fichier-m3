@file:androidx.annotation.OptIn(UnstableApi::class)

package io.github.consti75.fichierm3.player

import android.content.Context
import androidx.media3.common.Metadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.BinaryFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.Charset

/** Ein Wort (oder eine Silbe) mit eigener Zeit; Leerzeichen dahinter gehören zu [text]. */
data class LyricWord(val text: String, val startMs: Long, val endMs: Long)

data class LyricLine(
    val timeMs: Long,
    val text: String,
    /** Ende der Zeile, 0 = unbekannt. */
    val endMs: Long = 0,
    /** Zeiten der einzelnen Wörter; zusammengesetzt ergeben sie [text]. Leer = nur zeilenweise. */
    val words: List<LyricWord> = emptyList(),
    /** Zweite Stimme eines Duetts: steht rechts. */
    val right: Boolean = false,
    /** Hintergrundgesang zur selben Zeile. */
    val background: LyricLine? = null,
    /** Lautschrift, z. B. Romaji. */
    val roman: String? = null,
    val translation: String? = null,
    /** Sprache von [translation], null = unbekannt. */
    val translationLanguage: String? = null,
)

/** Songtext: mit Zeitmarken ([synced]) oder nur Text. */
data class Lyrics(val lines: List<LyricLine>, val synced: Boolean, val source: String = "") {
    val wordSync: Boolean get() = lines.any { it.words.isNotEmpty() }

    /** Wie genau der Text mitläuft: 2 Wort für Wort, 1 zeilenweise, 0 gar nicht. */
    val rank: Int get() = if (wordSync) 2 else if (synced) 1 else 0

    /** Zeile, die bei [positionMs] gesungen wird, oder -1. */
    fun lineAt(positionMs: Long): Int = if (synced) lines.indexOfLast { it.timeMs <= positionMs } else -1

    /**
     * Für die Anzeige: Zeilen ohne Text stehen für Pausen (mit Anfang und Ende). Kurze fallen weg,
     * lange zwischen zwei Zeilen und vor dem ersten Einsatz kommen dazu.
     */
    fun withGaps(): Lyrics {
        if (!synced) return this
        val out = ArrayList<LyricLine>()
        fun gap(from: Long, to: Long) { if (to - from >= MIN_GAP) out += LyricLine(from, "", to) }
        val sung = lines.indices.filter { lines[it].text.isNotBlank() }
        if (sung.isEmpty()) return this
        gap(0, lines[sung[0]].timeMs)
        sung.forEachIndexed { n, i ->
            val line = lines[i]
            out += line
            val next = sung.getOrNull(n + 1)?.let { lines[it].timeMs } ?: return@forEachIndexed
            // Pause: ab einer leeren Zeile oder ab dem bekannten Ende der Zeile
            val from = lines.getOrNull(i + 1)?.takeIf { it.text.isBlank() }?.timeMs ?: maxOf(line.endMs, line.background?.endMs ?: 0)
            if (from > line.timeMs) gap(from, next)
        }
        return copy(lines = out)
    }

    private companion object { const val MIN_GAP = 4_000L }
}

/** Wie weit die Zeile gesungen ist, als Stelle im Text (mit Bruchteil: mitten im Buchstaben). */
fun List<LyricWord>.progressAt(positionMs: Long): Float {
    var chars = 0
    for (w in this) {
        if (positionMs < w.startMs) return chars.toFloat()
        if (positionMs < w.endMs) return chars + w.text.trimEnd().length * (positionMs - w.startMs).toFloat() / (w.endMs - w.startMs)
        chars += w.text.length
    }
    return chars.toFloat()
}

private val STAMP = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
private val WORD_STAMP = Regex("""[<\[](\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?[>\]]""")
private val OFFSET = Regex("""\[offset:\s*([+-]?\d+)]""", RegexOption.IGNORE_CASE)
private val TAG = Regex("""^\[[a-zA-Z#]+:.*]$""")
private val VOICE = Regex("""^\s*v(\d):\s*""")

private fun MatchResult.stampMs(): Long {
    val (min, sec, frac) = destructured
    return min.toLong() * 60_000 + sec.toLong() * 1000 + if (frac.isEmpty()) 0 else frac.padEnd(3, '0').toLong()
}

/** Erkennt das Format selbst: TTML, Lyricsfile (YAML), LRC (auch mit Wort-Zeiten) oder normaler Text. */
fun parseLyrics(raw: String, source: String = ""): Lyrics? {
    val text = raw.trim('\uFEFF', ' ', '\n', '\r', '\u0000')
    if (text.isBlank()) return null
    if (text.startsWith("<") && "<tt" in text.take(2000)) return runCatching { parseTtml(text, source) }.getOrNull()
    if (text.startsWith("version:") && LYRICSFILE.containsMatchIn(text)) return runCatching { parseLyricsfile(text, source) }.getOrNull()
    val shift = OFFSET.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0
    val timed = ArrayList<LyricLine>()
    for (line in text.lineSequence()) {
        val first = STAMP.matchAt(line.trimStart(), 0) ?: continue
        timed += lrcLine(line.trimStart(), first, shift)
    }
    if (timed.isNotEmpty()) {
        // Zweite Zeile zur selben Zeit: Übersetzung
        val lines = timed.sortedBy { it.timeMs }.groupBy { it.timeMs }.values.map { same ->
            val sung = same.filter { it.text.isNotBlank() }
            if (sung.size < 2) sung.firstOrNull() ?: same[0]
            else (sung.firstOrNull { it.words.isNotEmpty() } ?: sung[0]).let { main -> main.copy(translation = sung.filter { it !== main }.joinToString("\n") { it.text }) }
        }
        return Lyrics(lines, true, source)
    }
    val plain = text.lineSequence().map { it.trim() }.filterNot { TAG.matches(it) }.map { LyricLine(0, it) }.toList()
    return Lyrics(plain, false, source)
}

/** `[01:23.45]Text`, mehrere Marken davor oder mit Wort-Zeiten: `[01:23.45]<01:23.45>Wort <01:23.90>Wort`. */
private fun lrcLine(line: String, first: MatchResult, shift: Long): List<LyricLine> {
    fun at(ms: Long) = (ms - shift).coerceAtLeast(0)
    var end = first.range.last + 1
    val starts = mutableListOf(first.stampMs())
    while (true) { // [..][..]Text: dieselbe Zeile mehrmals
        val m = STAMP.matchAt(line, end) ?: break
        starts += m.stampMs()
        end = m.range.last + 1
    }
    var rest = line.substring(end)
    val voice = VOICE.find(rest)
    if (voice != null) rest = rest.substring(voice.range.last + 1)
    val right = voice?.groupValues?.get(1) == "2"
    val stamps = WORD_STAMP.findAll(rest).toList()
    if (stamps.isEmpty()) return starts.map { LyricLine(at(it), rest.trim(), right = right) }

    val pieces = ArrayList<Pair<Long, String>>()
    rest.substring(0, stamps[0].range.first).let { if (it.isNotBlank()) pieces += starts[0] to it.trimStart() }
    stamps.forEachIndexed { i, m -> pieces += m.stampMs() to rest.substring(m.range.last + 1, stamps.getOrNull(i + 1)?.range?.first ?: rest.length) }
    val words = ArrayList<LyricWord>()
    pieces.forEachIndexed { i, (from, t) ->
        if (t.isBlank()) { // Leerzeichen zwischen zwei Marken gehört zum Wort davor
            if (t.isNotEmpty() && words.isNotEmpty()) words[words.lastIndex] = words.last().let { it.copy(text = it.text.trimEnd() + " ") }
            return@forEachIndexed
        }
        val until = pieces.getOrNull(i + 1)?.first ?: (from + 600)
        words += LyricWord(t.replace(Regex("\\s+"), " "), at(from), at(maxOf(until, from)))
    }
    return listOf(lineOf(at(starts[0]), words, right))
}

/** Zeile aus ihren Wörtern; das letzte Leerzeichen fällt weg. */
private fun lineOf(start: Long, words: List<LyricWord>, right: Boolean = false): LyricLine {
    if (words.isEmpty()) return LyricLine(start, "", right = right)
    val clean = words.toMutableList()
    clean[0] = clean[0].let { it.copy(text = it.text.trimStart()) }
    clean[clean.lastIndex] = clean.last().let { it.copy(text = it.text.trimEnd()) }
    return LyricLine(start, clean.joinToString("") { it.text }, clean.maxOf { it.endMs }, clean, right)
}

private val LYRICSFILE = Regex("""(?m)^(lines|plain):""")

/**
 * Lyricsfile von LRCLIB (YAML, github.com/tranxuanthang/lyricsfile). Liest nur, was hier gebraucht wird:
 * `lines` mit `text`, `start_ms`, `end_ms` und `words`.
 */
internal fun parseLyricsfile(text: String, source: String): Lyrics? {
    class Item(val indent: Int) { var text = ""; var start = -1L; var end = 0L; val words = ArrayList<Item>() }
    val rows = text.lines()
    val lines = ArrayList<Item>()
    var i = rows.indexOfFirst { it.trimEnd() == "lines:" } + 1
    if (i == 0) return null
    var line: Item? = null
    var item: Item? = null
    while (i < rows.size) {
        val row = rows[i++]
        if (row.isBlank()) continue
        var indent = row.indexOfFirst { it != ' ' }
        var body = row.substring(indent)
        if (indent == 0 && !body.startsWith("-")) break // nächster Abschnitt
        if (body.startsWith("- ")) {
            val l = line
            val fresh = Item(indent)
            if (l == null || indent <= l.indent) { lines += fresh; line = fresh } else l.words += fresh
            item = fresh
            body = body.substring(2).trimStart()
            indent = row.length - body.length
        } else if (line != null && item !== line && indent <= (item?.indent ?: 0)) {
            item = line // wieder eine Angabe der Zeile, nicht des letzten Worts
        }
        val target = item ?: continue
        val key = body.substringBefore(':')
        var value = body.substringAfter(':', "").trim()
        // Text in Anführungszeichen über mehrere Zeilen
        val quote = value.firstOrNull()
        if (quote == '"' || quote == '\'') while (!closed(value, quote) && i < rows.size) value += " " + rows[i++].trim()
        if (quote == '|' || quote == '>') { // Textblock: alles, was weiter eingerückt ist
            value = ""
            while (i < rows.size && (rows[i].isBlank() || rows[i].indexOfFirst { it != ' ' } > indent)) value += " " + rows[i++].trim()
            value = value.trim()
        }
        when (key) {
            "text" -> target.text = scalar(value)
            "start_ms" -> target.start = value.toLongOrNull() ?: -1
            "end_ms" -> target.end = value.toLongOrNull() ?: 0
        }
    }
    val out = lines.filter { it.start >= 0 }.map { l ->
        val words = l.words.filter { it.start >= 0 }
        val timed = words.mapIndexed { n, w ->
            LyricWord(w.text, w.start, maxOf(w.start, if (w.end > 0) w.end else words.getOrNull(n + 1)?.start ?: l.end))
        }
        // Nur wenn die Wörter wirklich die Zeile ergeben, sonst lieber zeilenweise
        if (timed.isNotEmpty() && timed.joinToString("") { it.text }.trim() == l.text.trim()) lineOf(l.start, timed).let { it.copy(endMs = maxOf(it.endMs, l.end)) }
        else LyricLine(l.start, l.text.trim(), l.end)
    }.sortedBy { it.timeMs }
    return if (out.isEmpty()) null else Lyrics(out, true, source)
}

private fun closed(value: String, quote: Char): Boolean {
    var i = 1
    while (i < value.length) {
        if (quote == '"' && value[i] == '\\') i++
        else if (value[i] == quote) if (quote == '\'' && value.getOrNull(i + 1) == quote) i++ else return true
        i++
    }
    return false
}

private fun scalar(value: String): String {
    if (value.length < 2) return value
    if (value[0] == '\'') return value.substring(1, value.lastIndexOf('\'')).replace("''", "'")
    if (value[0] != '"') return value
    val v = value.substring(1, value.lastIndexOf('"'))
    val out = StringBuilder()
    var i = 0
    while (i < v.length) {
        val c = v[i++]
        if (c != '\\' || i >= v.length) { out.append(c); continue }
        when (val e = v[i++]) {
            'n' -> out.append('\n')
            't' -> out.append('\t')
            'x', 'u', 'U' -> {
                val n = when (e) { 'x' -> 2; 'u' -> 4; else -> 8 }
                v.substring(i, minOf(i + n, v.length)).toIntOrNull(16)?.let { out.appendCodePoint(it) }
                i += n
            }
            else -> out.append(e)
        }
    }
    return out.toString()
}

private fun ttmlTime(raw: String?): Long? {
    val parts = raw?.trim()?.removeSuffix("s")?.split(':') ?: return null
    var seconds = 0.0
    for (p in parts) seconds = seconds * 60 + (p.toDoubleOrNull() ?: return null)
    return Math.round(seconds * 1000)
}

/** TTML mit Wort-Zeiten, wie es die AMLL-Sammlung und Apple Music benutzen. */
internal fun parseTtml(text: String, source: String): Lyrics? {
    val x = android.util.Xml.newPullParser()
    x.setInput(text.reader())
    val lines = ArrayList<LyricLine>()
    val groups = HashSet<String>()
    var lead: String? = null // erste Stimme: links
    var event = x.eventType
    while (event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
        if (event == org.xmlpull.v1.XmlPullParser.START_TAG) {
            if (x.name.substringAfter(':') == "agent" && x.attr("type") == "group") x.attr("id")?.let { groups += it }
            if (x.name == "p") {
                val agent = x.attr("agent")
                if (lead == null && agent !in groups) lead = agent
                readTtmlLine(x)?.let { lines += it.copy(right = agent != null && agent != lead && agent !in groups) }
            }
        }
        event = x.next()
    }
    return if (lines.isEmpty()) null else Lyrics(lines.sortedBy { it.timeMs }, true, source)
}

/** Attribut ohne Rücksicht auf den Namensraum davor (`ttm:role`, `xml:lang`). */
private fun org.xmlpull.v1.XmlPullParser.attr(name: String): String? =
    (0 until attributeCount).firstOrNull { getAttributeName(it).substringAfter(':') == name }?.let(::getAttributeValue)

private fun readTtmlLine(x: org.xmlpull.v1.XmlPullParser): LyricLine? {
    class Voice { val words = ArrayList<LyricWord>(); val plain = StringBuilder() }
    class Span(val role: String, val begin: Long?, val end: Long?)
    val start = ttmlTime(x.attr("begin"))
    val end = ttmlTime(x.attr("end"))
    val main = Voice()
    val back = Voice()
    val roman = StringBuilder()
    val translation = StringBuilder()
    var language: String? = null
    val open = ArrayList<Span>()
    while (true) {
        when (x.next()) {
            org.xmlpull.v1.XmlPullParser.START_TAG -> {
                val role = x.attr("role") ?: open.lastOrNull()?.role.orEmpty()
                if (role == "x-translation") language = x.attr("lang") ?: language ?: "zh"
                open += Span(role, ttmlTime(x.attr("begin")), ttmlTime(x.attr("end")))
            }
            org.xmlpull.v1.XmlPullParser.END_TAG -> if (x.name == "p") break else open.removeLastOrNull()
            org.xmlpull.v1.XmlPullParser.TEXT -> {
                val t = x.text.orEmpty()
                val span = open.lastOrNull()
                when (span?.role) {
                    "x-roman" -> roman.append(t)
                    "x-translation" -> translation.append(t)
                    else -> {
                        val voice = if (span?.role == "x-bg") back else main
                        val from = span?.begin
                        if (from != null && span.end != null && t.isNotBlank()) voice.words += LyricWord(t, from, maxOf(from, span.end))
                        else if (t.isBlank()) { // Umbrüche im Quelltext zählen nicht, echte Leerzeichen schon
                            if ('\n' !in t && t.isNotEmpty() && voice.words.isNotEmpty()) voice.words[voice.words.lastIndex] = voice.words.last().let { it.copy(text = it.text.trimEnd() + " ") }
                        } else voice.plain.append(t)
                    }
                }
            }
            org.xmlpull.v1.XmlPullParser.END_DOCUMENT -> return null
        }
    }
    fun line(v: Voice, at: Long): LyricLine? = when {
        v.words.isNotEmpty() -> lineOf(at, v.words)
        v.plain.isNotBlank() -> LyricLine(at, v.plain.toString().replace(Regex("\\s+"), " ").trim(), end ?: 0)
        else -> null
    }
    val at = start ?: main.words.firstOrNull()?.startMs ?: return null
    val bg = line(back, back.words.firstOrNull()?.startMs ?: at)
    val sung = line(main, at) ?: bg ?: return null
    return sung.copy(
        endMs = maxOf(sung.endMs, if (sung.words.isEmpty()) end ?: 0 else 0),
        background = bg.takeIf { it !== sung },
        roman = roman.toString().trim().ifEmpty { null },
        translation = translation.toString().trim().ifEmpty { null },
        translationLanguage = language,
    )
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

private fun fetch(url: String): String? {
    val c = URL(url).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 15_000
        c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", "FichierM3")
        return when (val code = c.responseCode) {
            200 -> c.inputStream.bufferedReader().use { it.readText() }
            404 -> null
            else -> throw IOException("HTTP $code")
        }
    } finally {
        c.disconnect()
    }
}

/**
 * Songtexte aus freien Sammlungen, nur auf Wunsch. Am liebsten mit Wort-Zeiten: erst lrclib.net,
 * dann die AMLL-Sammlung; gibt es keine, dann zeilenweise bzw. ohne Zeiten.
 * Gefundenes bleibt im Cache, damit nicht bei jedem Abspielen gefragt wird.
 */
internal class OnlineLyrics(context: Context) {
    private val dir = File(context.cacheDir, "lyrics")
    private val amll = AmllDb(File(dir, "amll-index.jsonl"))

    suspend fun find(name: String, by: String, album: String, durationMs: Long): Lyrics? = withContext(Dispatchers.IO) {
        val (title, artist) = songOf(name, by)
        val file = File(dir, sha1("$title|$artist|$album|${durationMs / 1000}") + ".txt")
        runCatching { file.takeIf { it.exists() }?.readText() }.getOrNull()?.let { t ->
            // Texte ohne Wort-Zeiten nach einer Woche neu suchen: Vielleicht gibt es inzwischen bessere
            parseLyrics(t.substringAfter('\n'), t.substringBefore('\n'))
                ?.takeIf { it.wordSync || System.currentTimeMillis() - file.lastModified() < 7 * 86_400_000L }?.let { return@withContext it }
        }
        val first = runCatching { LrcLib.find(title, artist, album, durationMs) }
        val lines = first.getOrNull()
        val best = lines?.takeIf { it.lyrics.wordSync } ?: runCatching { amll.find(title, artist, durationMs) }.getOrNull() ?: lines
        ensureActive()
        if (best == null) first.exceptionOrNull()?.let { throw it as? IOException ?: IOException(it) }
        best?.let { b -> runCatching { dir.mkdirs(); file.writeText(b.lyrics.source + "\n" + b.raw) } }
        best?.lyrics
    }

    fun clear() { dir.deleteRecursively() }
}

private val TRACK_NUMBER = Regex("""^\s*\d{1,3}\s*[.)_-]\s*""")
private val EXTRA = Regex("""\s*[(\[][^)\]]*\b(official|video|audio|lyrics?|visuali[sz]er|remaster(ed)?|hd|hq|4k|mv|m/v|explicit)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)

/** Titel und Interpret zum Suchen; ohne Angaben in der Datei aus „01 - Interpret - Titel (Official Video)“. */
internal fun songOf(title: String, artist: String): Pair<String, String> {
    val clean = title.replace(EXTRA, "").trim().ifEmpty { title.trim() }
    if (artist.isNotBlank()) return clean to artist.trim()
    val name = clean.replace('_', ' ')
    val bare = name.replace(TRACK_NUMBER, "").ifBlank { name }
    val parts = bare.split(Regex("""\s+[-–—]\s+"""), limit = 2)
    return if (parts.size == 2 && parts.all { it.isNotBlank() }) parts[1].trim() to parts[0].trim() else bare.trim() to ""
}

/** Songtext samt Original, damit er unverändert in den Cache kann. */
internal class Found(val raw: String, val lyrics: Lyrics)

private fun sha1(s: String) = java.security.MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

/** Freie Songtext-Datenbank lrclib.net (ohne Anmeldung). Titel und Interpret gehen an diesen Dienst. */
internal object LrcLib {
    fun find(title: String, artist: String, album: String, durationMs: Long): Found? {
        fun q(s: String) = URLEncoder.encode(s, "UTF-8")
        var exact: Found? = null
        if (artist.isNotBlank()) {
            val url = "https://lrclib.net/api/get?track_name=${q(title)}&artist_name=${q(artist)}" +
                (if (album.isNotBlank()) "&album_name=${q(album)}" else "") +
                (if (durationMs > 0) "&duration=${durationMs / 1000}" else "")
            exact = fetch(url)?.let { of(JSONObject(it)) }
            if (exact?.lyrics?.wordSync == true) return exact
            Thread.sleep(300) // so bittet lrclib.net darum
        }
        val list = fetch("https://lrclib.net/api/search?q=${q("$artist $title".trim())}")?.let { JSONArray(it) } ?: return exact
        val other = choose((0 until list.length()).map { list.getJSONObject(it) }, title, durationMs)
        // Oft hat ein anderer Eintrag zum selben Lied Wort-Zeiten
        return if (exact == null || other?.lyrics?.wordSync == true || (other?.lyrics?.synced == true && !exact.lyrics.synced)) other ?: exact else exact
    }

    /** Nur Treffer mit passender Länge behalten ihre Zeiten: Sonst laufen sie falsch. */
    internal fun choose(found: List<JSONObject>, title: String, durationMs: Long): Found? {
        fun longer(o: JSONObject) = durationMs / 1000.0 - o.optDouble("duration", 0.0)
        fun off(o: JSONObject) = kotlin.math.abs(longer(o))
        // Dateien sind oft ein paar Sekunden länger (Stille am Ende)
        val fitting = found.filter { durationMs > 0 && longer(it) in -3.0..8.0 && AmllDb.variants(it.optString("trackName")) == AmllDb.variants(title) }
            .sortedBy(::off).mapNotNull(::of)
        fitting.firstOrNull { it.lyrics.wordSync }?.let { return it }
        fitting.firstOrNull { it.lyrics.synced }?.let { return it }
        fitting.firstOrNull()?.let { return it }
        val other = found.firstNotNullOfOrNull(::of) ?: return null
        if (!other.lyrics.synced) return other
        val plain = other.lyrics.lines.joinToString("\n") { it.text }
        return parseLyrics(plain, other.lyrics.source)?.let { Found(plain, it) }
    }

    internal fun of(o: JSONObject): Found? {
        fun text(key: String) = if (o.isNull(key)) "" else o.optString(key)
        fun found(raw: String) = parseLyrics(raw, "lrclib.net")?.let { Found(raw, it) }
        if (o.optBoolean("hasWordSync")) found(text("lyricsfile"))?.takeIf { it.lyrics.wordSync }?.let { return it }
        return found(text("syncedLyrics")) ?: found(text("plainLyrics"))
    }
}

/**
 * AMLL TTML DB (github.com/amll-dev/amll-ttml-db, CC0): von Hand Wort für Wort getimte Songtexte.
 * Gesucht wird auf dem Gerät in der Titelliste (ca. 1,5 MB, einmal pro Woche), geladen dann nur der Treffer.
 */
internal class AmllDb(private val index: File) {
    fun find(title: String, artist: String, durationMs: Long): Found? {
        if (artist.isBlank()) return null
        if (!index.exists() || System.currentTimeMillis() - index.lastModified() > WEEK) {
            val fresh = runCatching { fetch("$BASE/metadata/raw-lyrics-index.jsonl") }.getOrNull()
            if (fresh != null) {
                index.parentFile?.mkdirs()
                index.writeText(fresh)
            } else if (!index.exists()) return null
        }
        val name = index.useLines { search(it, title, artist) } ?: return null
        val raw = fetch("$BASE/raw-lyrics/$name") ?: return null
        val lyrics = parseLyrics(raw, "AMLL TTML DB") ?: return null
        return if (lyrics.wordSync && fits(lyrics, durationMs)) Found(raw, lyrics) else null
    }

    companion object {
        private const val BASE = "https://raw.githubusercontent.com/amll-dev/amll-ttml-db/main"
        private const val WEEK = 7 * 86_400_000L
        private val FILE = Regex("""[A-Za-z0-9_-]+\.ttml""")
        private val BRACKETS = Regex("""[(\[（【「『].*?[)\]）】」』]""")
        private val FEAT = Regex("""\s(feat|ft|featuring|with)\.?\s.*$""")
        private val VARIANTS = listOf("live", "remix", "acoustic", "instrumental", "karaoke", "cover", "piano", "tv size", "sped up", "slowed", "nightcore", "ライブ", "リミックス")

        /** Andere Fassung desselben Lieds? Dann passen die Zeiten nicht. */
        internal fun fits(l: Lyrics, durationMs: Long): Boolean {
            if (durationMs <= 0) return true
            val end = l.lines.maxOf { maxOf(it.endMs, it.timeMs) }
            return end <= durationMs + 2_000 && end >= durationMs / 2
        }

        private fun folded(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFKC).lowercase()
        private fun plain(s: String): String {
            fun letters(t: String) = t.filter { it.isLetterOrDigit() }
            val f = folded(s)
            return letters(f.replace(BRACKETS, " ").replace(FEAT, "")).ifEmpty { letters(f) }
        }
        internal fun variants(s: String) = folded(s).let { f -> VARIANTS.filter { Regex("(?<![a-z])" + Regex.escape(it) + "(?![a-z])").containsMatchIn(f) } }

        /** Datei zum Titel aus der Liste (JSON Lines); die neueste Fassung steht am Ende. */
        internal fun search(lines: Sequence<String>, title: String, artist: String): String? {
            val t = plain(title)
            val a = plain(artist)
            if (t.isEmpty() || a.length < 2) return null
            val v = variants(title)
            var hit: String? = null
            for (line in lines) {
                if (line.isBlank()) continue
                val o = runCatching { JSONObject(line) }.getOrNull() ?: continue
                val meta = o.optJSONArray("metadata") ?: continue
                var names = emptyList<String>()
                var artists = emptyList<String>()
                for (i in 0 until meta.length()) {
                    val pair = meta.optJSONArray(i) ?: continue
                    val values = pair.optJSONArray(1)?.let { x -> (0 until x.length()).map { x.optString(it) } }.orEmpty()
                    when (pair.optString(0)) { "musicName" -> names = values; "artists" -> artists = values }
                }
                if (names.none { plain(it) == t && variants(it) == v }) continue
                if (artists.map(::plain).none { it.length >= 2 && (it in a || a in it) }) continue
                o.optString("rawLyricFile").takeIf { FILE.matches(it) }?.let { hit = it }
            }
            return hit
        }
    }
}
