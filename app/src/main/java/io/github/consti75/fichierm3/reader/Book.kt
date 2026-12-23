package io.github.consti75.fichierm3.reader

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.net.URLDecoder
import java.util.zip.ZipFile

/** E-Book im EPUB-Format: Kapitel in Lesereihenfolge und Inhaltsverzeichnis. */
internal class Book(file: File) : Closeable {
    /** [path]: Stelle im Archiv, [mark]: Sprungmarke auf der Seite. */
    class Entry(val title: String, val chapter: Int, val mark: String, val level: Int)
    class Resource(val type: String, val data: InputStream)

    private val zip = try {
        ZipFile(file)
    } catch (e: java.io.IOException) {
        throw ReadException(ReadException.Reason.UNREADABLE, e)
    }
    private val types = HashMap<String, String>()
    var title = ""
        private set
    val chapters: List<String>
    val contents: List<Entry>

    init {
        try {
            val protection = text("META-INF/encryption.xml")
            // Verschleierte Schriften sind erlaubt, verschlüsselter Text ist Kopierschutz
            if (protection != null && Regex("Algorithm=\"([^\"]+)\"").findAll(protection).any { m -> "xmlenc" in m.groupValues[1] && "aes" in m.groupValues[1] }) {
                throw ReadException(ReadException.Reason.DRM)
            }
            var opf = ""
            parse("META-INF/container.xml") { p -> if (p.name == "rootfile" && opf.isEmpty()) opf = p.attr("full-path") }
            val byId = HashMap<String, String>()
            val spine = ArrayList<String>()
            var nav: String? = null
            var ncx: String? = null
            parse(opf) { p ->
                when (p.name) {
                    "title" -> if (title.isEmpty()) title = p.textOf()
                    "item" -> {
                        val path = resolve(opf, p.attr("href"))
                        byId[p.attr("id")] = path
                        types[path] = p.attr("media-type")
                        if ("nav" in p.attr("properties").split(' ')) nav = path
                        if (p.attr("media-type") == "application/x-dtbncx+xml") ncx = path
                    }
                    "itemref" -> if (p.attr("linear") != "no") byId[p.attr("idref")]?.let { spine += it }
                }
            }
            chapters = spine.filter { zip.getEntry(it) != null }
            if (chapters.isEmpty()) throw ReadException(ReadException.Reason.EMPTY)
            contents = (nav?.let(::readNav).orEmpty().ifEmpty { ncx?.let(::readNcx).orEmpty() })
        } catch (e: ReadException) {
            zip.close()
            throw e
        } catch (e: Exception) {
            zip.close()
            throw ReadException(ReadException.Reason.UNREADABLE, e)
        }
    }

    /** Kapitelname laut Inhaltsverzeichnis: das letzte, das hier oder davor beginnt. */
    fun titleOf(chapter: Int): String? = contents.lastOrNull { it.chapter <= chapter && it.chapter >= 0 }?.title

    /** Kapitel zu einer Adresse in der Datei, −1 = keines. */
    fun chapterOf(path: String): Int = chapters.indexOf(path)

    fun resource(path: String): Resource? {
        val entry = zip.getEntry(path) ?: return null
        val type = types[path] ?: ReadSource.mimeOf(path)
        return Resource(type, zip.getInputStream(entry))
    }

    /** Kapitel mit eigener Gestaltung [css] am Ende des Kopfbereichs. */
    fun chapter(path: String, css: String): Resource? {
        val r = resource(path) ?: return null
        val html = decodeText(r.data.use { it.readBytes() }, "html")
        val style = "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\" /><style type=\"text/css\">$css</style>"
        val at = html.indexOf("</head>", ignoreCase = true)
        val styled = if (at >= 0) html.substring(0, at) + style + html.substring(at)
        else Regex("<body", RegexOption.IGNORE_CASE).find(html)?.let { html.substring(0, it.range.first) + "<head>$style</head>" + html.substring(it.range.first) } ?: html
        // Die Angabe zum Zeichensatz stimmt nach dem Umwandeln nicht mehr
        val clean = styled.replaceFirst(Regex("(<\\?xml[^>]*?)\\s+encoding=[\"'][^\"']*[\"']"), "$1")
        return Resource(if (r.type.contains("xhtml")) "application/xhtml+xml" else "text/html", ByteArrayInputStream(clean.toByteArray()))
    }

    private fun readNav(path: String): List<Entry> {
        val out = ArrayList<Entry>()
        var inToc = false
        var level = 0
        walk(path) { p, event ->
            when (event) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "nav" -> inToc = (0 until p.attributeCount).any { p.getAttributeName(it).endsWith("type") && p.getAttributeValue(it) == "toc" }
                    "ol" -> level++
                    "a" -> if (inToc) p.attr("href").let { href -> add(out, path, href, p.textOf(), level - 1) }
                }
                XmlPullParser.END_TAG -> when (p.name) {
                    "nav" -> inToc = false
                    "ol" -> level--
                }
            }
        }
        return out
    }

    private fun readNcx(path: String): List<Entry> {
        val out = ArrayList<Entry>()
        var level = -1
        var name = ""
        walk(path) { p, event ->
            if (event == XmlPullParser.START_TAG) when (p.name) {
                "navPoint" -> { level++; name = "" }
                "text" -> if (level >= 0 && name.isEmpty()) name = p.textOf()
                "content" -> if (level >= 0) add(out, path, p.attr("src"), name, level)
            } else if (event == XmlPullParser.END_TAG && p.name == "navPoint") level--
        }
        return out
    }

    private fun add(out: MutableList<Entry>, base: String, href: String, title: String, level: Int) {
        val chapter = chapterOf(resolve(base, href.substringBefore('#')))
        if (chapter >= 0 && title.isNotBlank()) out += Entry(title.trim(), chapter, href.substringAfter('#', ""), level.coerceIn(0, 4))
    }

    private fun text(path: String): String? = zip.getEntry(path)?.let { e -> decodeText(zip.getInputStream(e).use { it.readBytes() }, "xml") }

    private fun parse(path: String, onStart: (XmlPullParser) -> Unit) = walk(path) { p, event -> if (event == XmlPullParser.START_TAG) onStart(p) }

    private fun walk(path: String, on: (XmlPullParser, Int) -> Unit) {
        val source = text(path) ?: throw ReadException(ReadException.Reason.UNREADABLE)
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        runCatching { p.setFeature(Xml.FEATURE_RELAXED, true) }
        p.setInput(source.reader())
        while (p.eventType != XmlPullParser.END_DOCUMENT) {
            on(p, p.eventType)
            p.next()
        }
    }

    private fun XmlPullParser.attr(name: String): String = (0 until attributeCount).firstOrNull { getAttributeName(it) == name }?.let(::getAttributeValue).orEmpty()

    /** Text bis zum Ende des Elements, auch wenn darin weitere Elemente stecken. */
    private fun XmlPullParser.textOf(): String {
        val out = StringBuilder()
        var depth = 1
        while (depth > 0) when (next()) {
            XmlPullParser.TEXT, XmlPullParser.ENTITY_REF -> out.append(text.orEmpty())
            XmlPullParser.START_TAG -> depth++
            XmlPullParser.END_TAG -> depth--
            XmlPullParser.END_DOCUMENT -> depth = 0
        }
        return out.toString().replace(Regex("\\s+"), " ").trim()
    }

    override fun close() = zip.close()

    companion object {
        /** Verweis [href] aus der Datei [base] als Stelle im Archiv. */
        fun resolve(base: String, href: String): String {
            val plain = runCatching { URLDecoder.decode(href.substringBefore('#').replace("+", "%2B"), "UTF-8") }.getOrDefault(href)
            if (plain.isEmpty()) return base
            val out = ArrayList<String>()
            for (part in (if (plain.startsWith('/')) plain.drop(1) else base.substringBeforeLast('/', "") + "/" + plain).split('/')) when (part) {
                "", "." -> Unit
                ".." -> out.removeLastOrNull()
                else -> out += part
            }
            return out.joinToString("/")
        }
    }
}
