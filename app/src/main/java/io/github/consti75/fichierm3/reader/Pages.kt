package io.github.consti75.fichierm3.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.runtime.mutableStateMapOf
import io.github.consti75.fichierm3.ui.sortedNaturally
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import java.util.zip.ZipFile
import kotlin.math.min
import kotlin.math.sqrt

/** Seiten eines Comics oder PDFs. */
abstract class Pages(val count: Int) : Closeable {
    /** Leserichtung, wenn die Datei sie nennt (Manga: von rechts nach links). */
    open val rightToLeft: Boolean? = null

    private val cache = object : LruCache<Int, Bitmap>((Runtime.getRuntime().maxMemory() / 3).coerceIn(48_000_000, 160_000_000).toInt()) {
        override fun sizeOf(key: Int, value: Bitmap) = value.allocationByteCount
    }

    /** Seitenverhältnisse (Höhe durch Breite) der schon gezeigten Seiten, damit beim Scrollen nichts springt. */
    private val ratios = mutableStateMapOf<Int, Float>()
    fun ratio(page: Int): Float = ratios[page] ?: ratios.values.firstOrNull() ?: 1.41f

    fun ready(page: Int): Bitmap? = cache.get(page)

    /** Seite in der Breite [width] (Bildpunkte), null = nicht lesbar. */
    suspend fun bitmap(page: Int, width: Int): Bitmap? = cache.get(page) ?: load(page, width)?.also {
        ratios[page] = it.height.toFloat() / it.width
        cache.put(page, it)
    }

    protected abstract suspend fun load(page: Int, width: Int): Bitmap?

    /** Diese Seite wird gerade gelesen. */
    open fun focus(page: Int) = Unit
}

/** ZIP/CBZ: jede Seite direkt aus der Datei. */
internal class ZipPages(private val zip: ZipFile, private val names: List<String>, override val rightToLeft: Boolean?) : Pages(names.size) {
    override suspend fun load(page: Int, width: Int): Bitmap? = withContext(Dispatchers.IO) {
        val bytes = zip.getInputStream(zip.getEntry(names[page])).use { it.readBytes() }
        decodePage(ByteBuffer.wrap(bytes), width)
    }

    override fun close() = zip.close()
}

/**
 * RAR, 7z, TAR: Der Reihe nach in den Cache auspacken, die gerade gelesene Seite zuerst.
 * [ahead]: höchstens so viele Seiten im Voraus (beim Lesen vom Server), null = alles auspacken.
 */
internal class UnpackedPages(
    private val open: suspend () -> ParcelFileDescriptor,
    private val items: List<ArchiveItem>,
    private val dir: File,
    private val ahead: Int?,
    start: Int = 0,
    override val rightToLeft: Boolean? = null,
) : Pages(items.size) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val wanted = MutableStateFlow(start)
    /** Zählt hoch, sobald eine Seite fertig oder etwas schiefgegangen ist. */
    private val news = MutableStateFlow(0)
    private val pageOf = items.withIndex().associate { (p, item) -> item.index to p }
    private val bad = HashSet<Int>()
    @Volatile private var failure: Exception? = null
    private var started = false

    private fun fileOf(page: Int) = File(dir, items[page].index.toString())
    private fun missing(page: Int) = !fileOf(page).exists() && synchronized(bad) { page !in bad }

    private fun window(): IntRange = wanted.value.let { w -> if (ahead == null) w until items.size else w..min(w + ahead, items.lastIndex) }
    private fun needed(): Boolean = window().any(::missing) || (ahead == null && items.indices.any(::missing))

    private suspend fun work() {
        dir.mkdirs()
        while (true) {
            if (!needed()) {
                val w = wanted.value
                wanted.first { it != w }
                continue
            }
            // Fehlt ab der gelesenen Seite nichts mehr, auch das davor holen
            val all = ahead == null && window().none(::missing)
            val goal = if (all) items.indices else window()
            val met = HashSet<Int>()
            var last = -1
            open().use { fd ->
                Archives.walk(fd) { item, content ->
                    last = item.index
                    val page = pageOf[item.index]?.also { met += it }
                    if (page != null && missing(page) && (all || page in window())) {
                        val part = File(dir, "${item.index}.part")
                        try {
                            part.outputStream().buffered(64 * 1024).use { content.copyTo(it) }
                            part.renameTo(fileOf(page))
                        } catch (e: ReadException) {
                            synchronized(bad) { bad += page }
                            if (e.reason == ReadException.Reason.LOCKED) throw e
                        } finally {
                            part.delete()
                        }
                        news.value++
                    }
                    // Vom Server: warten, bis weitergeblättert wird, statt alles zu laden
                    while (ahead != null && window().none(::missing)) {
                        val w = wanted.value
                        wanted.first { it != w }
                    }
                    // Weiter, solange dahinter noch etwas fehlt; sonst neu von vorn
                    (if (all) items.indices else window()).any { missing(it) && items[it].index > item.index }
                }
            }
            // Hört das Archiv vorher auf (abgeschnittene Datei), gibt es diese Seiten nicht
            goal.filter { it !in met && items[it].index > last }.takeIf { it.isNotEmpty() && goal.none { p -> missing(p) && p in met } }?.let { gone ->
                synchronized(bad) { bad += gone }
                news.value++
            }
        }
    }

    override suspend fun load(page: Int, width: Int): Bitmap? {
        synchronized(this) {
            if (!started) {
                started = true
                scope.launch {
                    try {
                        work()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failure = e
                        news.value++
                    }
                }
            }
        }
        news.first { !missing(page) || failure != null }
        if (!fileOf(page).exists()) failure?.let { throw it }
        return withContext(Dispatchers.IO) {
            fileOf(page).takeIf { it.exists() }?.let { decodePage(ByteBuffer.wrap(it.readBytes()), width) }
        }
    }

    override fun focus(page: Int) { wanted.value = page }

    override fun close() = scope.cancel()
}

/** PDF mit dem Renderer von Android. */
internal class PdfPages(private val renderer: PdfRenderer) : Pages(renderer.pageCount) {
    private val lock = Mutex()
    private var closed = false

    override suspend fun load(page: Int, width: Int): Bitmap? = withContext(Dispatchers.IO) {
        lock.withLock {
            if (closed) return@withLock null
            renderer.openPage(page).use { p ->
                val scale = fit(p.width, p.height, width, grow = true)
                val b = Bitmap.createBitmap((p.width * scale).toInt().coerceAtLeast(1), (p.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                b.eraseColor(Color.WHITE)
                p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                b
            }
        }
    }

    override fun close() {
        // Nicht mitten im Zeichnen schließen
        CoroutineScope(Dispatchers.IO).launch { lock.withLock { closed = true; runCatching { renderer.close() } } }
    }
}

/** Verkleinerung auf [width]; dazu Grenzen, die jedes Handy zeichnen kann (sehr lange Webtoon-Streifen). */
private fun fit(w: Int, h: Int, width: Int, grow: Boolean = false): Float {
    val scale = minOf(width.toFloat() / w, 16_000f / h, sqrt(12_000_000.0 / (w.toDouble() * h)).toFloat())
    return if (grow) scale else min(1f, scale)
}

internal fun decodePage(data: ByteBuffer, width: Int): Bitmap? = try {
    if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(data)) { decoder, info, _ ->
            val scale = fit(info.size.width, info.size.height, width)
            if (scale < 1f) decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
        }
    } else {
        val bytes = data.array()
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        val scale = fit(o.outWidth.coerceAtLeast(1), o.outHeight.coerceAtLeast(1), width)
        var sample = 1
        while (scale * sample * 2 <= 1f) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }
} catch (e: java.io.IOException) {
    null
} catch (e: OutOfMemoryError) {
    null
}

private val PAGE_TYPES = setOf("jpg", "jpeg", "jpe", "jfif", "png", "webp", "gif", "bmp", "avif", "heic", "heif")

internal fun isPage(path: String): Boolean {
    val name = path.substringAfterLast('/')
    return name.substringAfterLast('.', "").lowercase() in PAGE_TYPES && !name.startsWith('.') && !path.startsWith("__MACOSX")
}

/** „Kapitel 2/seite 10“ kommt nach „Kapitel 2/seite 9“. */
internal fun <T> List<T>.pageOrder(path: (T) -> String): List<T> = sortedNaturally { path(it) }

/** ComicInfo.xml nennt Manga mit „YesAndRightToLeft“. */
internal fun rightToLeft(info: String): Boolean? = Regex("<Manga>\\s*(\\w+)\\s*</Manga>", RegexOption.IGNORE_CASE).find(info)?.groupValues?.get(1)?.let { it.equals("YesAndRightToLeft", true) }

private fun pagesDir(context: Context, id: String): File {
    val root = File(context.cacheDir, "pages")
    val dir = File(root, ReadSource.scratch(context, id, "p").name)
    // Zuletzt Gelesenes behalten, Älteres löschen
    root.listFiles().orEmpty().filter { it != dir }.sortedByDescending { it.lastModified() }.drop(2).forEach { it.deleteRecursively() }
    dir.mkdirs()
    dir.setLastModified(System.currentTimeMillis())
    return dir
}

/** Comic öffnen. Was in der Datei steckt, zählt, nicht ihre Endung: Viele CBR-Dateien sind in Wahrheit ZIP. */
internal suspend fun openComic(context: Context, source: ReadSource, onProgress: (Float) -> Unit): Pages = withContext(Dispatchers.IO) {
    if (source.remote(context)) streamZip(context, source)?.let { return@withContext it }
    val file = source.file(context, onProgress)
    openZip(file)?.let { return@withContext it }
    val open: suspend () -> ParcelFileDescriptor = { ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY) }
    var info: Boolean? = null
    val items = ArrayList<ArchiveItem>()
    try { open().use { fd ->
        Archives.walk(fd) { item, content ->
            if (item.name.equals("ComicInfo.xml", true) && !item.locked) {
                val out = java.io.ByteArrayOutputStream()
                runCatching { content.copyTo(out, 1_000_000) }.onFailure { if (it is CancellationException) throw it }
                info = rightToLeft(out.toString("UTF-8"))
            } else if (!item.folder && isPage(item.path)) items += item
            true
        }
    } } catch (e: ReadException) {
        // Beschädigt oder abgeschnitten: zeigen, was da ist
        if (items.isEmpty()) throw e
    }
    if (items.isEmpty()) throw ReadException(ReadException.Reason.EMPTY)
    if (items.all { it.locked }) throw ReadException(ReadException.Reason.LOCKED)
    UnpackedPages(open, items.pageOrder { it.path }, pagesDir(context, source.key + file.length()), null, rightToLeft = info)
}

/** Große CBZ auf dem Server: gleich losblättern und nur die nächsten Seiten holen. Null, wenn das nicht geht. */
internal suspend fun streamZip(context: Context, source: ReadSource): Pages? {
    var info: Boolean? = null
    val items = ArrayList<ArchiveItem>()
    source.descriptor(context).use { fd ->
        val zip = ZipDirectory.open(fd) ?: return null
        zip.walk { item, content ->
            if (item.name.equals("ComicInfo.xml", true) && !item.locked) {
                val out = java.io.ByteArrayOutputStream()
                try {
                    content.copyTo(out, 1_000_000)
                    info = rightToLeft(out.toString("UTF-8"))
                } catch (_: ReadException) {
                    // nicht wichtig
                }
            } else if (!item.folder && !item.locked && isPage(item.path)) items += item
            true
        }
    }
    if (items.isEmpty()) return null
    return UnpackedPages({ source.descriptor(context) }, items.pageOrder { it.path }, pagesDir(context, source.key + source.size), 5, rightToLeft = info)
}

private fun openZip(file: File): Pages? {
    val magic = ByteArray(4)
    file.inputStream().use { it.read(magic) }
    if (magic[0] != 'P'.code.toByte() || magic[1] != 'K'.code.toByte()) return null
    val zip = runCatching { ZipFile(file) }.getOrNull() ?: return null
    val all = zip.entries().asSequence().filter { !it.isDirectory }.toList()
    val names = all.map { it.name }.filter(::isPage).pageOrder { it }
    if (names.isEmpty()) {
        zip.close()
        throw ReadException(ReadException.Reason.EMPTY)
    }
    // Seltene Packarten kann Android nicht, libarchive schon
    if (runCatching { zip.getInputStream(zip.getEntry(names[0])).use { it.read() } }.isFailure) {
        zip.close()
        return null
    }
    val info = all.find { it.name.substringAfterLast('/').equals("ComicInfo.xml", true) && it.size < 1_000_000 }
        ?.let { runCatching { zip.getInputStream(it).use { s -> s.readBytes().decodeToString() } }.getOrNull() }
    return ZipPages(zip, names, info?.let(::rightToLeft))
}

/** Bilder eines Ordners im Archiv ansehen. */
internal suspend fun openImages(context: Context, source: ReadSource, items: List<ArchiveItem>, start: Int): Pages = withContext(Dispatchers.IO) {
    UnpackedPages({ source.descriptor(context) }, items, pagesDir(context, source.key + source.size), if (source.remote(context)) 3 else null, start)
}

internal suspend fun openPdf(context: Context, source: ReadSource, onProgress: (Float) -> Unit): Pages = withContext(Dispatchers.IO) {
    val fd = ParcelFileDescriptor.open(source.file(context, onProgress), ParcelFileDescriptor.MODE_READ_ONLY)
    try {
        PdfPages(PdfRenderer(fd))
    } catch (e: SecurityException) {
        fd.close()
        throw ReadException(ReadException.Reason.LOCKED, e)
    } catch (e: java.io.IOException) {
        fd.close()
        throw ReadException(ReadException.Reason.UNREADABLE, e)
    }
}
