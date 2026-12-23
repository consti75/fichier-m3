package io.github.consti75.fichierm3.player

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.text.Normalizer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.InflaterInputStream
import kotlin.math.abs

/**
 * Songtext-Quellen, ab Werk die besseren zuerst (Vorbild: YouTube Music Morphe, GPLv3).
 * Nur Dienste, die ohne Konto, Schlüssel oder Vortäuschen einer anderen App antworten.
 */
enum class LyricSource(val title: String, val site: String, val onByDefault: Boolean = true) {
    LYRICSPLUS("LyricsPlus", "Apple Music, QQ, Musixmatch"),
    LRCRED("lrc.red", "lrc.red"),
    AMLL("AMLL TTML DB", "github.com"),
    LRCLIB("LRCLIB", "lrclib.net"),
    UNISON("Unison", "unison.betterlyrics.org"),
    NETEASE("NetEase Cloud Music", "music.163.com"),
    KUGOU("KuGou", "kugou.com"),
    LUNABEAT("LunaBeat", "github.io", onByDefault = false),
}

data class SourceChoice(val source: LyricSource, val on: Boolean)

/** Gespeichert als `LYRICSPLUS,LRCRED,-LUNABEAT`; ein Minus heißt aus. Neue Quellen kommen ans Ende. */
internal fun readSources(saved: String?): List<SourceChoice> {
    val out = ArrayList<SourceChoice>()
    saved.orEmpty().split(',').forEach { raw ->
        val source = LyricSource.entries.find { it.name == raw.trim().removePrefix("-") } ?: return@forEach
        if (out.none { it.source == source }) out += SourceChoice(source, !raw.trim().startsWith("-"))
    }
    LyricSource.entries.forEach { s -> if (out.none { it.source == s }) out += SourceChoice(s, s.onByDefault) }
    return out
}

internal fun writeSources(list: List<SourceChoice>) = list.joinToString(",") { (if (it.on) "" else "-") + it.source.name }

/** Songtext samt Original (für den Cache) und dem, was die Quelle zum Lied sagt. */
class Found(val raw: String, val lyrics: Lyrics, val title: String = "", val artist: String = "", val durationMs: Long = 0)

/** Treffer der Suche von Hand. */
class LyricHit(val source: LyricSource, val found: Found)

/** Gesuchtes Lied. [loose]: von Hand gesucht, dann auch andere Längen, Fassungen und das Original eines Covers. */
internal class SongQuery(title: String, artist: String, val album: String, val durationMs: Long, val loose: Boolean = false) {
    private val song = songOf(title, artist)
    val title = song.first
    val artist = song.second
    val seconds get() = durationMs / 1000

    /**
     * Schreibweisen, die nacheinander probiert werden. Dienste kennen oft nur einen Teil des Namens:
     * „二口魔菜 Futakuchi Mana“ steht dort als „二口魔菜“.
     */
    val spellings: List<Pair<String, String>> by lazy {
        val bare = this.title.replace(SongMatch.BRACKETS, " ").trim().ifEmpty { this.title }
        val names = listOf(this.artist) + SongMatch.artistParts(this.artist)
        val out = LinkedHashSet<Pair<String, String>>()
        names.take(3).forEach { out += bare to it }
        if (bare != this.title) out += this.title to names.last()
        // Videotitel wie „Interpret - Titel“, obwohl als Interpret der Kanal eingetragen ist
        val split = bare.split(DASH, limit = 2)
        if (split.size == 2 && split.all { it.isNotBlank() }) out += split[1].trim() to split[0].trim()
        out.take(4)
    }

    fun fits(title: String, artist: String, durationMs: Long) =
        if (loose) SongMatch.similar(this, title, artist) else SongMatch.fits(this, title, artist, durationMs)
}

private val DASH = Regex("""\s+[-–—]\s+""")

/** Vergleicht Titel und Interpret, ohne an Schreibweisen, Zusätzen oder Schriften zu scheitern. */
internal object SongMatch {
    val BRACKETS = Regex("""[(\[（【「『].*?[)\]）】」』]""")
    private val FEAT = Regex("""\s(feat|ft|featuring|with)\.?\s.*$""")
    private val SEPARATORS = Regex("""\s*(?:[,&/、，;×]|\bfeat\.?|\bft\.?|\bwith\b|\bx\b)\s*""", RegexOption.IGNORE_CASE)
    private val VARIANTS = listOf(
        "live", "remix", "acoustic", "instrumental", "karaoke", "cover", "piano", "tv size", "sped up", "slowed", "nightcore", "mixed", "metal version",
        "ライブ", "リミックス", "伴奏", "纯音乐",
    )

    private fun folded(s: String) = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase()
    private fun letters(s: String) = s.filter { it.isLetterOrDigit() }

    fun plain(s: String): String {
        val f = folded(s)
        return letters(f.replace(BRACKETS, " ").replace(FEAT, "")).ifEmpty { letters(f) }
    }

    /** Andere Fassung desselben Lieds (live, Remix …)? Deren Zeiten passen nicht. */
    fun variants(s: String) = folded(s).let { f -> VARIANTS.filter { Regex("(?<![a-z])" + Regex.escape(it) + "(?![a-z])").containsMatchIn(f) } }

    private fun latin(c: Char) = c.isLetter() && Character.UnicodeScript.of(c.code) == Character.UnicodeScript.LATIN

    /** Einzelne Namen: getrennt nach Mitwirkenden und nach Schrift („二口魔菜“ und „Futakuchi Mana“). */
    fun artistParts(artist: String): List<String> {
        val out = LinkedHashSet<String>()
        artist.replace(BRACKETS) { " , " + it.value.drop(1).dropLast(1) + " , " }.split(SEPARATORS).map { it.trim() }.filter { it.isNotEmpty() }.forEach { name ->
            val (west, east) = name.split(' ').filter { it.isNotBlank() }.partition { w -> w.none { it.isLetter() && !latin(it) } }
            if (west.any { w -> w.any(::latin) } && east.isNotEmpty()) { out += east.joinToString(" "); out += west.joinToString(" ") } else out += name
        }
        return out.filter { it != artist }
    }

    /** „アイドル (Idol)“ heißt sowohl „アイドル“ als auch „Idol“. */
    private fun titles(s: String): Set<String> =
        (listOf(plain(s), letters(folded(s))) + BRACKETS.findAll(s).map { plain(it.value.drop(1).dropLast(1)) }).filter { it.isNotEmpty() }.toSet()

    fun sameArtist(a: String, b: String): Boolean {
        fun all(s: String) = (artistParts(s) + s).map(::plain).filter { it.length >= 2 }
        val other = all(b)
        return all(a).any { x -> other.any { it == x || (minOf(it.length, x.length) >= 3 && (it in x || x in it)) } }
    }

    /** Dateien sind oft ein paar Sekunden länger (Stille am Ende). */
    fun lengthFits(file: Long, lyrics: Long) = file <= 0 || lyrics <= 0 || file - lyrics in -3_000..8_000

    /** Für die Suche von Hand: gleicher Titel, oder ähnlicher Titel vom selben Interpreten. */
    fun similar(q: SongQuery, title: String, artist: String): Boolean {
        val a = titles(title)
        val b = titles(q.title)
        return a.any { it in b } || (sameArtist(artist, q.artist) && a.any { x -> b.any { it in x || x in it } })
    }

    fun fits(q: SongQuery, title: String, artist: String, durationMs: Long): Boolean {
        if (!lengthFits(q.durationMs, durationMs) || variants(title) != variants(q.title)) return false
        val close = q.durationMs > 0 && durationMs > 0 && abs(q.durationMs - durationMs) <= 2_000
        val sameTitle = titles(title).any { it in titles(q.title) }
        if (q.artist.isBlank() || artist.isBlank()) return sameTitle && close
        if (!sameArtist(artist, q.artist)) return false
        if (sameTitle) return true
        // Derselbe Titel in anderer Schrift („Idol“ / „アイドル“): Dann entscheidet die Länge
        fun western(s: String) = s.any(::latin)
        return close && western(title) != western(q.title)
    }
}

/** Sucht in allen eingeschalteten Quellen und merkt sich Gefundenes. */
internal class OnlineLyrics(context: Context) {
    private val dir = File(context.cacheDir, "lyrics2")
    private val old = File(context.cacheDir, "lyrics")
    private val amll = AmllDb(File(dir, "amll-index.jsonl"))
    private val luna = LunaBeat(File(dir, "lunabeat-index.tsv"))

    /** Wartet nicht auf langsame Anfragen, die niemand mehr braucht. */
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Fragt die Quellen in ihrer Reihenfolge, die nächste schon nach kurzer Zeit, damit eine langsame
     * nicht aufhält. [onBetter] bekommt sofort, was genauer mitläuft als das Bisherige ([have], siehe
     * [Lyrics.rank]). Mit Wort-Zeiten ist die Suche fertig. IOException, wenn keine Quelle erreichbar war.
     */
    suspend fun find(q: SongQuery, sources: List<LyricSource>, have: Int, fresh: Boolean, onBetter: (Lyrics) -> Unit): Boolean {
        val file = File(dir, sha1("${q.title}|${q.artist}|${q.album}|${q.seconds}") + ".txt")
        var rank = have
        val cached = withContext(Dispatchers.IO) {
            if (old.exists()) old.deleteRecursively()
            if (fresh) null else runCatching { file.takeIf { it.exists() }?.readText() }.getOrNull()?.let(::unpack)
        }
        if (cached != null && cached.rank > rank) {
            onBetter(cached)
            rank = cached.rank
            // Ohne Wort-Zeiten nach ein paar Tagen neu suchen: Vielleicht gibt es inzwischen bessere
            if (cached.wordSync || System.currentTimeMillis() - file.lastModified() < 3 * DAY) return true
        }
        val answers = Channel<Triple<Int, Found?, Throwable?>>(Channel.UNLIMITED)
        val open = sources.map { CompletableDeferred<Unit>() }
        val enough = AtomicBoolean(false)
        val job = background.launch {
            sources.forEachIndexed { i, source ->
                if (enough.get()) return@launch
                launch {
                    val r = runCatching { ask(source, q) }
                    answers.trySend(Triple(i, r.getOrNull(), r.exceptionOrNull()))
                    open[i].complete(Unit)
                }
                withTimeoutOrNull(HEAD_START) { open[i].await() }
            }
        }
        var failed = 0
        var best = -1
        try {
            var left = sources.size
            var deadline = Long.MAX_VALUE
            while (left > 0) {
                val (i, found, error) = withTimeoutOrNull(minOf(deadline - System.currentTimeMillis(), PATIENCE).coerceAtLeast(1)) { answers.receive() } ?: break
                left--
                if (error != null) failed++
                val l = found?.lyrics
                if (l != null && (l.rank > rank || (l.rank == rank && best >= 0 && i < best))) {
                    rank = l.rank
                    best = i
                    onBetter(l)
                    withContext(Dispatchers.IO) { runCatching { dir.mkdirs(); file.writeText(pack(found)) } }
                }
                if (rank == 2) {
                    enough.set(true)
                    // Weiter oben stehenden Quellen noch einen Moment geben
                    if ((0 until best.coerceAtLeast(0)).all { open[it].isCompleted }) break
                    if (deadline == Long.MAX_VALUE) deadline = System.currentTimeMillis() + GRACE
                }
            }
        } finally {
            job.cancel()
        }
        if (best < 0 && cached == null && failed == sources.size && failed > 0) throw IOException("lyrics")
        return best >= 0 || cached != null
    }

    fun clear() { dir.deleteRecursively() }

    /** Suche von Hand: alle Treffer aller Quellen, sobald sie da sind. */
    fun search(title: String, artist: String, durationMs: Long, sources: List<LyricSource>): Flow<LyricHit> = channelFlow {
        val few = Semaphore(3)
        val out = this
        val jobs = sources.map { source ->
            background.launch {
                few.withPermit {
                    val q = SongQuery(title, artist, "", durationMs, loose = true)
                    runCatching { askAll(source, q) }.getOrDefault(emptyList()).forEach { out.send(LyricHit(source, it)) }
                }
            }
        }
        try { jobs.joinAll() } finally { jobs.forEach { it.cancel() } }
    }

    private fun ask(source: LyricSource, q: SongQuery): Found? = askAll(source, q).maxByOrNull { it.lyrics.rank }

    internal fun askAll(source: LyricSource, q: SongQuery): List<Found> = when (source) {
        LyricSource.LYRICSPLUS -> LyricsPlus.find(q)
        LyricSource.LRCRED -> LrcRed.find(q)
        LyricSource.AMLL -> synchronized(amll) { amll.find(q) }
        LyricSource.LRCLIB -> LrcLib.find(q)
        LyricSource.UNISON -> Unison.find(q)
        LyricSource.NETEASE -> NetEase.find(q)
        LyricSource.KUGOU -> KuGou.find(q)
        LyricSource.LUNABEAT -> synchronized(luna) { luna.find(q) }
    }.filter { it.lyrics.lines.count { l -> l.text.isNotBlank() } >= 2 }

    companion object {
        private const val DAY = 86_400_000L
        private const val HEAD_START = 1_200L
        private const val GRACE = 2_000L
        private const val PATIENCE = 30_000L

        fun pack(f: Found) = f.lyrics.source + "\n" + f.raw
        fun unpack(t: String) = parseLyrics(t.substringAfter('\n'), t.substringBefore('\n'))
    }
}

/** Vom Nutzer gewählter Songtext je Datei; geht der Automatik vor. Leer = keinen anzeigen. */
internal class OwnLyrics(context: Context) {
    private val dir = File(context.filesDir, "own_lyrics")
    private fun file(url: String) = File(dir, sha1(url) + ".txt")

    fun has(url: String) = file(url).exists()
    fun get(url: String): Lyrics? = runCatching { OnlineLyrics.unpack(file(url).readText()) }.getOrNull()
    fun set(url: String, found: Found?) { dir.mkdirs(); file(url).writeText(found?.let(OnlineLyrics::pack) ?: "\n") }
    fun remove(url: String) { file(url).delete() }
    fun clear() { dir.deleteRecursively() }
}

internal fun sha1(s: String) = java.security.MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
private fun JSONObject.text(key: String) = if (isNull(key)) "" else optString(key)
private fun found(raw: String, source: LyricSource, title: String = "", artist: String = "", durationMs: Long = 0): Found? =
    parseLyrics(raw, source.title)?.let { Found(raw, it, title, artist, durationMs) }

/** Probiert die Schreibweisen der Reihe nach, bis eine etwas liefert. */
private fun SongQuery.each(ask: (title: String, artist: String) -> List<Found>): List<Found> {
    for ((t, a) in spellings) ask(t, a).let { if (it.isNotEmpty()) return it }
    return emptyList()
}

/** LyricsPlus (github.com/ibratabian17/LyricsPlus): sammelt mehrere große Anbieter, meist mit Wort-Zeiten. */
internal object LyricsPlus {
    private val HOSTS = listOf("https://lyricsplus.binimum.org", "https://lyricsplus.prjktla.my.id")

    fun find(q: SongQuery): List<Found> = q.each { t, a ->
        if (a.isBlank()) return@each emptyList()
        val query = "/v1/ttml/get?title=${enc(t)}&artist=${enc(a)}" + if (q.durationMs > 0) "&duration=${q.seconds}" else ""
        listOfNotNull(load(query)?.let { read(JSONObject(it), q) })
    }

    private fun load(query: String): String? {
        var error: IOException? = null
        for (h in HOSTS) try { return fetch(h + query) } catch (e: IOException) { error = e }
        throw error ?: IOException()
    }

    internal fun read(o: JSONObject, q: SongQuery): Found? {
        val about = o.optJSONObject("processingTime")?.optJSONObject("selectedSongMetadata")
        val length = about?.optDouble("durationMs", 0.0)?.toLong()?.takeIf { it > 0 } ?: ((about?.optDouble("duration", 0.0) ?: 0.0) * 1000).toLong()
        val f = found(o.text("ttml"), LyricSource.LYRICSPLUS, about?.text("title").orEmpty(), about?.text("artist").orEmpty(), length) ?: return null
        // Der Dienst vergleicht selbst; hier nur noch grobe Fehlgriffe aussortieren
        val ok = q.loose || (SongMatch.lengthFits(q.durationMs, length) && AmllDb.fits(f.lyrics, q.durationMs) &&
            (f.artist.isEmpty() || SongMatch.sameArtist(f.artist, q.artist) || SongMatch.fits(q, f.title, "", length)))
        return f.takeIf { ok }
    }
}

/** lrc.red: Songtexte Wort für Wort, gesucht über Titel, Interpret und Länge. */
internal object LrcRed {
    private val ISRC = Regex("[A-Za-z0-9]{8,16}")

    fun find(q: SongQuery): List<Found> = q.each { t, a ->
        if (a.isBlank()) return@each emptyList()
        val url = "https://lrc.red/match.json?track=${enc(t)}&artist=${enc(a)}" + if (q.durationMs > 0) "&duration=${q.seconds}" else ""
        fetch(url)?.let { JSONObject(it).optJSONArray("hits") }.objects()
            .filter { ISRC.matches(it.text("isrc")) && q.fits(it.text("title"), it.text("artist"), (it.optDouble("duration", 0.0) * 1000).toLong()) }
            .take(if (q.loose) 3 else 1)
            .mapNotNull { h ->
                fetch("https://lrc.red/s/${h.text("isrc")}.song.json")?.let { JSONObject(it) }?.let {
                    found(it.text("source"), LyricSource.LRCRED, h.text("title"), h.text("artist"), (h.optDouble("duration", 0.0) * 1000).toLong())
                }
            }
    }
}

/** Unison (Better Lyrics): von Nutzern eingereichte Songtexte. */
internal object Unison {
    fun find(q: SongQuery): List<Found> = q.each { t, a ->
        if (a.isBlank()) return@each emptyList()
        val url = "https://unison.betterlyrics.org/lyrics?song=${enc(t)}&artist=${enc(a)}" + if (q.durationMs > 0) "&duration=${q.seconds}" else ""
        val o = fetch(url)?.let { JSONObject(it).optJSONObject("data") } ?: return@each emptyList()
        val length = (o.optDouble("duration", 0.0) * 1000).toLong()
        if (!q.fits(o.text("song"), o.text("artist"), length)) return@each emptyList()
        listOfNotNull(found(o.text("lyrics"), LyricSource.UNISON, o.text("song"), o.text("artist"), length)).filter { q.loose || AmllDb.fits(it.lyrics, q.durationMs) }
    }
}

/** Hinweise zu Mitwirkenden, die asiatische Dienste als Zeilen in den Text schreiben. */
private val CREDIT = Regex(
    """^\s*(作词|作詞|作曲|编曲|編曲|词|詞|曲|制作人|製作人|监制|混音|母带.*|和声|录音.*|吉他|贝斯|鼓|钢琴|弦乐.*|出品.*|发行.*|OP|SP|ISRC|""" +
        """lyrics by|composed by|produced by|arranged by|written by|lyricist|composer|producer|arranger)\s*[:：].*""",
    RegexOption.IGNORE_CASE,
)
private val INSTRUMENTAL = listOf("纯音乐", "此歌曲为没有填词", "暂无歌词")

/** Entfernt Mitwirkende und Titelzeile; null, wenn danach kein Songtext übrig ist. */
internal fun withoutCredits(lrc: String, title: String): String? {
    if (INSTRUMENTAL.any { it in lrc }) return null
    val name = SongMatch.plain(title)
    var sung = 0
    val rows = lrc.lines().filter { row ->
        val stamp = Regex("""^\s*(\[\d+:\d+(?:[.:]\d+)?])+""").find(row) ?: return@filter false
        val text = row.substring(stamp.range.last + 1).replace(Regex("""<\d+:\d+(?:[.:]\d+)?>"""), "").trim()
        val head = sung == 0 && " - " in text && name.isNotEmpty() && name in SongMatch.plain(text)
        val keep = !CREDIT.matches(text) && !head
        if (keep && text.isNotEmpty()) sung++
        keep
    }
    return if (sung >= 2) rows.joinToString("\n") else null
}

private fun stamp(ms: Long, open: Char = '[', close: Char = ']') = "%c%02d:%02d.%03d%c".format(java.util.Locale.ROOT, open, ms / 60_000, ms / 1000 % 60, ms % 1000, close)

private val TIMED_LINE = Regex("""^\[(\d+),(\d+)](.*)$""")
private val YRC_WORD = Regex("""\((\d+),(\d+),\d+\)((?:(?!\(\d+,\d+,\d+\)).)*)""")
private val KRC_WORD = Regex("""<(\d+),(\d+),\d+>((?:(?!<\d+,\d+,\d+>).)*)""")

/** Wort-Zeiten von NetEase (YRC, absolut) und KuGou (KRC, ab Zeilenanfang) als LRC mit Wort-Marken. */
internal fun wordsToLrc(text: String, relative: Boolean): String = text.lineSequence().mapNotNull { row ->
    val (start, _, rest) = TIMED_LINE.find(row.trim())?.destructured ?: return@mapNotNull null
    val from = start.toLong()
    val words = (if (relative) KRC_WORD else YRC_WORD).findAll(rest).toList()
    if (words.isEmpty()) return@mapNotNull null
    var end = from
    stamp(from) + words.joinToString("") { w ->
        val at = w.groupValues[1].toLong() + if (relative) from else 0
        end = at + w.groupValues[2].toLong()
        stamp(at, '<', '>') + w.groupValues[3]
    } + stamp(end, '<', '>')
}.joinToString("\n")

/** NetEase Cloud Music: sehr großer Bestand, auch Covers und kleine Künstler. */
internal object NetEase {
    private val HEADERS = mapOf("Referer" to "https://music.163.com/")

    fun find(q: SongQuery): List<Found> = q.each { t, a ->
        val body = "s=${enc("$a $t".trim())}&type=1&offset=0&limit=10"
        val songs = fetch("https://music.163.com/api/cloudsearch/pc", HEADERS, body)?.let { JSONObject(it).optJSONObject("result")?.optJSONArray("songs") }.objects()
        songs.filter { q.fits(it.text("name"), artists(it), it.optLong("dt")) }.take(if (q.loose) 4 else 2).firstOrAll(q.loose) { s ->
            fetch("https://music.163.com/api/song/lyric/v1?id=${s.optLong("id")}&lv=-1&tv=-1&rv=-1&yv=-1&ytv=-1&yrv=-1&cp=false", HEADERS)
                ?.let { read(JSONObject(it), s.text("name"), artists(s), s.optLong("dt")) }
        }
    }

    private fun artists(o: JSONObject) = o.optJSONArray("ar").objects().joinToString(", ") { it.text("name") }

    internal fun read(o: JSONObject, title: String, artist: String, durationMs: Long): Found? {
        val words = o.optJSONObject("yrc")?.text("lyric").orEmpty()
        val lines = o.optJSONObject("lrc")?.text("lyric").orEmpty()
        return listOf(wordsToLrc(words, false), lines).firstNotNullOfOrNull { l ->
            l.takeIf { it.isNotBlank() }?.let { withoutCredits(it, title) }?.let { found(it, LyricSource.NETEASE, title, artist, durationMs) }
        }
    }
}

/** KuGou: großer Bestand, Texte mit Wort-Zeiten (KRC). */
internal object KuGou {
    private val KEY = intArrayOf(64, 71, 97, 119, 94, 50, 116, 71, 81, 54, 49, 45, 206, 210, 110, 105)

    fun find(q: SongQuery): List<Found> = q.each { t, a ->
        val songs = fetch("https://mobiles.kugou.com/api/v3/search/song?version=10000&plat=0&correct=1&pagesize=10&keyword=${enc("$a $t".trim())}")
            ?.let { JSONObject(it).optJSONObject("data")?.optJSONArray("info") }.objects()
        songs.filter { q.fits(it.text("songname"), it.text("singername"), it.optLong("duration") * 1000) }.take(if (q.loose) 4 else 2).firstOrAll(q.loose) { s ->
            val length = s.optLong("duration") * 1000
            val hit = fetch("https://lyrics.kugou.com/search?ver=1&man=yes&client=mobi&hash=${enc(s.text("hash"))}&duration=$length&keyword=")
                ?.let { JSONObject(it).optJSONArray("candidates") }.objects().firstOrNull() ?: return@firstOrAll null
            val krc = fetch("https://lyrics.kugou.com/download?ver=1&client=pc&fmt=krc&charset=utf8&id=${enc(hit.text("id"))}&accesskey=${enc(hit.text("accesskey"))}")
                ?.let { JSONObject(it).text("content") }.orEmpty()
            val text = runCatching { unpack(Base64.decode(krc, Base64.DEFAULT)) }.getOrNull() ?: return@firstOrAll null
            withoutCredits(wordsToLrc(text, true), s.text("songname"))?.let { found(it, LyricSource.KUGOU, s.text("songname"), s.text("singername"), length) }
        }
    }

    internal fun unpack(raw: ByteArray): String {
        val body = ByteArray(raw.size - 4) { i -> (raw[i + 4].toInt() xor KEY[i % KEY.size]).toByte() }
        return InflaterInputStream(body.inputStream()).use { it.readBytes() }.decodeToString()
    }
}

/** Automatisch reicht der erste Treffer, von Hand werden alle gezeigt. */
private inline fun <T> List<T>.firstOrAll(all: Boolean, load: (T) -> Found?): List<Found> =
    if (all) mapNotNull { load(it) } else listOfNotNull(firstNotNullOfOrNull { load(it) })

/** Freie Songtext-Datenbank lrclib.net (ohne Anmeldung). */
internal object LrcLib {
    fun find(q: SongQuery): List<Found> {
        if (q.loose) return search(q.title, q.artist).filter { q.fits(it.text("trackName"), it.text("artistName"), 0) }.mapNotNull(::of).sortedByDescending { it.lyrics.rank }.take(6)
        return q.each { t, a -> listOfNotNull(one(t, a, q)) }
    }

    private fun search(title: String, artist: String): List<JSONObject> =
        fetch("https://lrclib.net/api/search?q=${enc("$artist $title".trim())}")?.let { JSONArray(it) }.objects()

    private fun one(title: String, artist: String, q: SongQuery): Found? {
        var exact: Found? = null
        if (artist.isNotBlank()) {
            val url = "https://lrclib.net/api/get?track_name=${enc(title)}&artist_name=${enc(artist)}" +
                (if (q.album.isNotBlank()) "&album_name=${enc(q.album)}" else "") + (if (q.durationMs > 0) "&duration=${q.seconds}" else "")
            exact = fetch(url)?.let { of(JSONObject(it)) }
            if (exact?.lyrics?.wordSync == true) return exact
            Thread.sleep(300) // so bittet lrclib.net darum
        }
        val hits = search(title, artist).filter { artist.isBlank() || SongMatch.sameArtist(it.text("artistName"), artist) }
        val other = choose(hits, title, q.durationMs)
        // Oft hat ein anderer Eintrag zum selben Lied Wort-Zeiten
        return if (exact == null || (other != null && other.lyrics.rank > exact.lyrics.rank)) other ?: exact else exact
    }

    /** Nur Treffer mit passender Länge behalten ihre Zeiten: Sonst laufen sie falsch. */
    internal fun choose(found: List<JSONObject>, title: String, durationMs: Long): Found? {
        fun length(o: JSONObject) = (o.optDouble("duration", 0.0) * 1000).toLong()
        val fitting = found.filter { durationMs > 0 && SongMatch.lengthFits(durationMs, length(it)) && SongMatch.variants(it.optString("trackName")) == SongMatch.variants(title) }
            .sortedBy { abs(durationMs - length(it)) }.mapNotNull(::of)
        fitting.maxByOrNull { it.lyrics.rank }?.let { return it }
        val other = found.firstNotNullOfOrNull(::of) ?: return null
        if (!other.lyrics.synced) return other
        val plain = other.lyrics.lines.joinToString("\n") { it.text }
        return found(plain, LyricSource.LRCLIB, other.title, other.artist, other.durationMs)
    }

    internal fun of(o: JSONObject): Found? {
        fun found(raw: String) = found(raw, LyricSource.LRCLIB, o.text("trackName"), o.text("artistName"), (o.optDouble("duration", 0.0) * 1000).toLong())
        if (o.optBoolean("hasWordSync")) found(o.text("lyricsfile"))?.takeIf { it.lyrics.wordSync }?.let { return it }
        return found(o.text("syncedLyrics")) ?: found(o.text("plainLyrics"))
    }
}

private const val WEEK = 7 * 86_400_000L

/** Titelliste einer Sammlung, die auf dem Gerät durchsucht wird; einmal pro Woche neu geladen. */
private fun freshIndex(index: File, load: () -> String?): File? {
    if (!index.exists() || System.currentTimeMillis() - index.lastModified() > WEEK) {
        val fresh = try { load() } catch (e: IOException) { if (index.exists()) null else throw e }
        if (fresh != null) { index.parentFile?.mkdirs(); index.writeText(fresh) }
    }
    return index.takeIf { it.exists() }
}

/**
 * AMLL TTML DB (github.com/amll-dev/amll-ttml-db, CC0): von Hand Wort für Wort getimte Songtexte.
 * Gesucht wird auf dem Gerät in der Titelliste (ca. 1,5 MB), geladen dann nur der Treffer.
 */
internal class AmllDb(private val index: File) {
    fun find(q: SongQuery): List<Found> {
        if (q.artist.isBlank()) return emptyList()
        val file = freshIndex(index) { fetch("$BASE/metadata/raw-lyrics-index.jsonl") } ?: return emptyList()
        val name = file.useLines { search(it, q.title, q.artist) } ?: return emptyList()
        val f = fetch("$BASE/raw-lyrics/$name")?.let { found(it, LyricSource.AMLL, q.title, q.artist) } ?: return emptyList()
        return listOf(f).filter { it.lyrics.wordSync && (q.loose || fits(it.lyrics, q.durationMs)) }
    }

    companion object {
        private const val BASE = "https://raw.githubusercontent.com/amll-dev/amll-ttml-db/main"
        private val FILE = Regex("""[A-Za-z0-9_-]+\.ttml""")

        /** Andere Fassung desselben Lieds? Dann passen die Zeiten nicht. */
        internal fun fits(l: Lyrics, durationMs: Long): Boolean {
            if (durationMs <= 0 || !l.synced) return true
            val end = l.lines.maxOf { maxOf(it.endMs, it.timeMs) }
            return end <= durationMs + 2_000 && end >= durationMs / 2
        }

        /** Datei zum Titel aus der Liste (JSON Lines); die neueste Fassung steht am Ende. */
        internal fun search(lines: Sequence<String>, title: String, artist: String): String? {
            val t = SongMatch.plain(title)
            if (t.isEmpty() || SongMatch.plain(artist).length < 2) return null
            val v = SongMatch.variants(title)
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
                if (names.none { SongMatch.plain(it) == t && SongMatch.variants(it) == v }) continue
                if (artists.none { SongMatch.sameArtist(it, artist) }) continue
                o.optString("rawLyricFile").takeIf { FILE.matches(it) }?.let { hit = it }
            }
            return hit
        }
    }
}

/** LunaBeat ttml-hub: kleinere Sammlung Wort für Wort, vor allem chinesische Lieder; Suche auf dem Gerät. */
internal class LunaBeat(private val index: File) {
    fun find(q: SongQuery): List<Found> {
        if (q.artist.isBlank()) return emptyList()
        val file = freshIndex(index) {
            fetch("$BASE/api/v1/songs.json")?.let { raw ->
                JSONObject(raw).optJSONArray("songs").objects().joinToString("\n") { o ->
                    val names = o.optJSONArray("artists").let { a -> (0 until (a?.length() ?: 0)).joinToString(", ") { a!!.optString(it) } }
                    listOf(o.text("path"), o.text("title"), names).joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') }
                }
            }
        } ?: return emptyList()
        val t = SongMatch.plain(q.title)
        val hit = file.useLines { rows ->
            rows.map { it.split('\t') }.firstOrNull { r ->
                r.size == 3 && PATH.matches(r[0]) && SongMatch.plain(r[1]) == t && SongMatch.variants(r[1]) == SongMatch.variants(q.title) && SongMatch.sameArtist(r[2], q.artist)
            }
        } ?: return emptyList()
        val f = fetch("$BASE/${hit[0]}")?.let { found(it, LyricSource.LUNABEAT, hit[1], hit[2]) } ?: return emptyList()
        return listOf(f).filter { q.loose || AmllDb.fits(it.lyrics, q.durationMs) }
    }

    private companion object {
        const val BASE = "https://2755337087.github.io/ttml-hub"
        val PATH = Regex("""lyrics/[A-Za-z0-9/_-]+\.ttml""")
    }
}
