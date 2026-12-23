package io.github.consti75.fichierm3.reader

import android.os.ParcelFileDescriptor
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import me.zhanghai.android.libarchive.Archive
import me.zhanghai.android.libarchive.ArchiveEntry
import me.zhanghai.android.libarchive.ArchiveException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** Eintrag in einem Archiv. [index]: Stelle im Archiv, [size]: −1 = unbekannt. */
class ArchiveItem(val index: Int, val path: String, val size: Long, val folder: Boolean, val locked: Boolean) {
    val name get() = path.substringAfterLast('/')
    val parent get() = path.substringBeforeLast('/', "")
}

/**
 * Archive lesen mit libarchive (ZIP, RAR4, RAR5, 7z, TAR …). Gelesen wird der Reihe nach über eine
 * Dateinummer; Nichtgebrauchtes überspringt libarchive, bei großen Dateien auf dem Server also ohne Herunterladen.
 */
internal object Archives {
    interface Content {
        /** Eintrag auspacken. Liefert die Zahl der Bytes; hört nach [limit] auf. */
        suspend fun copyTo(out: OutputStream, limit: Long = Long.MAX_VALUE, onBytes: (Int) -> Unit = {}): Long
    }

    private class Data(private val archive: Long) : Content {
        override suspend fun copyTo(out: OutputStream, limit: Long, onBytes: (Int) -> Unit): Long {
            val buffer = ByteBuffer.allocateDirect(64 * 1024)
            val bytes = ByteArray(64 * 1024)
            var sum = 0L
            while (sum < limit) {
                currentCoroutineContext().ensureActive()
                buffer.clear()
                try {
                    Archive.readData(archive, buffer)
                } catch (e: ArchiveException) {
                    throw explain(e)
                }
                buffer.flip()
                val n = buffer.remaining()
                if (n == 0) break
                buffer.get(bytes, 0, n)
                out.write(bytes, 0, n)
                sum += n
                onBytes(n)
            }
            return sum
        }
    }

    /**
     * Alle Einträge der Reihe nach besuchen, bis [visit] `false` liefert. [single]: Name für den Inhalt
     * einer einzeln gepackten Datei (`.gz`). [file] wird nicht geschlossen.
     */
    suspend fun walk(file: ParcelFileDescriptor, single: String? = null, visit: suspend (ArchiveItem, Content) -> Boolean) {
        ZipDirectory.open(file)?.let { return it.walk(visit) }
        val sealed = rar5Locked(file)
        val archive = Archive.readNew()
        val entry = ArchiveEntry.new1()
        try {
            try {
                Archive.setCharset(archive, "UTF-8".toByteArray())
                Archive.readSupportFilterAll(archive)
                if (single == null) Archive.readSupportFormatAll(archive)
                else {
                    // Nicht alle Formate: Kurze Texte hielte libarchive sonst für eine Dateiliste (mtree)
                    Archive.readSupportFormatTar(archive)
                    Archive.readSupportFormatEmpty(archive)
                    Archive.readSupportFormatRaw(archive)
                }
                Archive.readOpenFd(archive, file.fd, 64 * 1024)
            } catch (e: ArchiveException) {
                throw explain(e)
            }
            val content = Data(archive)
            var index = 0
            while (true) {
                currentCoroutineContext().ensureActive()
                val path = try {
                    if (!next(archive, entry)) break
                    pathOf(entry)
                } catch (e: ArchiveException) {
                    // Auch bloße Warnungen (etwa zum Zeichensatz) kommen als Fehler an; der Eintrag ist dann trotzdem da
                    if (e.code != Archive.ERRNO_WARN) throw explain(e)
                    pathOf(entry)
                }
                val i = index++
                val raw = single != null && Archive.format(archive) and Archive.FORMAT_BASE_MASK == Archive.FORMAT_RAW
                val clean = if (raw) single else tidy(path.orEmpty())
                if (clean.isEmpty()) continue
                val folder = ArchiveEntry.filetype(entry) == ArchiveEntry.AE_IFDIR || path?.endsWith('/') == true
                val item = ArchiveItem(
                    i, clean, if (ArchiveEntry.sizeIsSet(entry)) ArchiveEntry.size(entry) else -1, folder,
                    ArchiveEntry.isEncrypted(entry) || sealed && !folder,
                )
                if (!visit(item, content)) break
            }
        } finally {
            ArchiveEntry.free(entry)
            runCatching { Archive.free(archive) }
        }
    }

    /** Alle Einträge; [Listing.cut], wenn das Archiv mittendrin aufhört (beschädigt oder nur ein Teil von mehreren). */
    class Listing(val items: List<ArchiveItem>, val cut: Boolean)

    suspend fun list(file: ParcelFileDescriptor, single: String? = null, onItem: (Int) -> Unit = {}): Listing {
        val all = ArrayList<ArchiveItem>()
        try {
            walk(file, single) { item, _ -> all += item; if (all.size % 10 == 0) onItem(all.size); true }
        } catch (e: ReadException) {
            if (all.isEmpty()) throw e
            return Listing(all, true)
        }
        return Listing(all, false)
    }

    /**
     * RAR5 mit Passwort, aber lesbaren Namen: libarchive sagt dazu nichts und liefert nur Datenmüll.
     * Deshalb den Kopf der ersten Datei selbst ansehen (Aufbau: rarlab.com/technote.htm).
     */
    internal fun rar5Locked(file: ParcelFileDescriptor): Boolean = runCatching {
        val head = ByteArray(8)
        fun read(into: ByteArray, at: Long) = android.system.Os.pread(file.fileDescriptor, into, 0, into.size, at)
        if (read(head, 0) < 8 || !head.contentEquals(byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00))) return false
        var at = 8L
        repeat(20) {
            val block = ByteArray(4096)
            val got = read(block, at)
            var p = 4
            fun number(): Long {
                var value = 0L
                var shift = 0
                while (p < got) {
                    val b = block[p++].toInt()
                    value = value or ((b and 0x7F).toLong() shl shift)
                    if (b and 0x80 == 0) break
                    shift += 7
                }
                return value
            }
            val size = number()
            val start = p
            val type = number()
            val flags = number()
            val extra = if (flags and 1L != 0L) number() else 0
            val data = if (flags and 2L != 0L) number() else 0
            if (type == 5L || size == 0L) return false
            if (type == 2L) {
                val end = start + size.toInt()
                p = end - extra.toInt()
                while (p < minOf(end, got)) {
                    val length = number()
                    val next = p + length.toInt()
                    if (number() == 1L) return true
                    if (length <= 0) return false
                    p = next
                }
                return false
            }
            at += start + size + data
        }
        false
    }.getOrDefault(false)

    private fun next(archive: Long, entry: Long): Boolean = Archive.readNextHeader2(archive, entry) != 0L

    private fun pathOf(entry: Long): String? =
        ArchiveEntry.pathnameUtf8(entry) ?: ArchiveEntry.pathname(entry)?.let(::decodeName)

    /** Alte ZIP-Dateien ohne UTF-8-Kennzeichen: UTF-8, wenn es passt, sonst die DOS-Zeichentabelle. */
    internal fun decodeName(bytes: ByteArray): String = utf8OrNull(bytes) ?: String(bytes, dos)

    internal fun tidy(path: String) = path.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." && it != ".." }.joinToString("/")

    private fun explain(e: ArchiveException): Exception {
        val m = e.message.orEmpty()
        return if (listOf("encrypt", "passphrase", "password").any { m.contains(it, true) }) ReadException(ReadException.Reason.LOCKED, e)
        else ReadException(ReadException.Reason.UNREADABLE, e)
    }
}

internal val dos: Charset get() = runCatching { Charset.forName("IBM437") }.getOrDefault(Charsets.ISO_8859_1)

internal fun utf8OrNull(bytes: ByteArray, cut: Boolean = false): String? {
    val decoder = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
    // Bei abgeschnittenem Text darf das letzte Zeichen unvollständig sein
    val out = CharBuffer.allocate(bytes.size + 1)
    val result = decoder.decode(ByteBuffer.wrap(bytes), out, !cut)
    if (result.isError) return null
    out.flip()
    return out.toString()
}

/** Text lesen: Kennzeichen am Anfang, sonst UTF-8, sonst die übliche alte Zeichentabelle. */
internal fun decodeText(bytes: ByteArray, extension: String, cut: Boolean = false): String {
    fun starts(vararg b: Int) = bytes.size >= b.size && b.indices.all { bytes[it] == b[it].toByte() }
    return when {
        starts(0xEF, 0xBB, 0xBF) -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        starts(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        starts(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        else -> utf8OrNull(bytes, cut)
            ?: String(bytes, if (extension == "nfo" || extension == "diz") dos else runCatching { Charset.forName("windows-1252") }.getOrDefault(Charsets.ISO_8859_1))
    }.replace("\r\n", "\n").replace('\r', '\n')
}
