package io.github.consti75.fichierm3.reader

import android.os.ParcelFileDescriptor
import android.system.Os
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/**
 * ZIP über das Verzeichnis am Dateiende lesen: eine Anfrage für die Liste, eine je geöffneter Datei. libarchive springt
 * dagegen zu jedem einzelnen Eintrag, bei großen Archiven auf dem Server also hunderte Male.
 * [open] liefert null, wenn etwas Ungewöhnliches darin steckt; dann übernimmt libarchive.
 */
internal class ZipDirectory private constructor(private val file: ParcelFileDescriptor, private val entries: List<Entry>, private val shift: Long) {
    private class Entry(val item: ArchiveItem, val offset: Long, val method: Int, val packed: Long, val crc: Long)

    suspend fun walk(visit: suspend (ArchiveItem, Archives.Content) -> Boolean) {
        for (e in entries) {
            currentCoroutineContext().ensureActive()
            if (!visit(e.item, Data(e))) return
        }
    }

    private inner class Data(private val e: Entry) : Archives.Content {
        override suspend fun copyTo(out: OutputStream, limit: Long, onBytes: (Int) -> Unit): Long {
            if (e.item.locked) throw ReadException(ReadException.Reason.LOCKED)
            val head = read(file, e.offset + shift, 30)
            if (head.int(0) != 0x04034b50L) throw bad()
            var at = e.offset + shift + 30 + head.short(26) + head.short(28)
            var left = e.packed
            val input = ByteArray(64 * 1024)
            val output = ByteArray(64 * 1024)
            val crc = CRC32()
            var sum = 0L
            suspend fun emit(bytes: ByteArray, n: Int) {
                currentCoroutineContext().ensureActive()
                crc.update(bytes, 0, n)
                out.write(bytes, 0, n)
                sum += n
                onBytes(n)
            }
            fun fill(): Int {
                if (left <= 0) return 0
                val n = Os.pread(file.fileDescriptor, input, 0, minOf(left, input.size.toLong()).toInt(), at)
                if (n <= 0) throw bad()
                at += n
                left -= n
                return n
            }
            if (e.method == 0) while (sum < limit) {
                val n = fill()
                if (n == 0) break
                emit(input, n)
            } else {
                val inflater = Inflater(true)
                try {
                    while (sum < limit && !inflater.finished()) {
                        val n = inflater.inflate(output)
                        if (n > 0) emit(output, n)
                        else if (inflater.needsInput()) fill().let { if (it == 0) throw bad() else inflater.setInput(input, 0, it) }
                        else if (!inflater.finished()) throw bad()
                    }
                } catch (x: DataFormatException) {
                    throw bad(x)
                } finally {
                    inflater.end()
                }
            }
            if (sum < limit && crc.value != e.crc) throw bad()
            return sum
        }
    }

    companion object {
        private fun bad(cause: Throwable? = null) = ReadException(ReadException.Reason.UNREADABLE, cause)
        private fun ByteArray.short(at: Int) = (this[at].toInt() and 255) or ((this[at + 1].toInt() and 255) shl 8)
        private fun ByteArray.int(at: Int) = short(at).toLong() or (short(at + 2).toLong() shl 16)
        private fun ByteArray.long(at: Int) = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN).getLong(at)

        private fun read(file: ParcelFileDescriptor, at: Long, size: Int): ByteArray {
            val out = ByteArray(size)
            var n = 0
            while (n < size) {
                val r = Os.pread(file.fileDescriptor, out, n, size - n, at + n)
                if (r <= 0) throw bad()
                n += r
            }
            return out
        }

        fun open(file: ParcelFileDescriptor): ZipDirectory? = runCatching {
            if (read(file, 0, 4).let { it[0] != 'P'.code.toByte() || it[1] != 'K'.code.toByte() }) return null
            val total = file.statSize
            // Schlusssatz suchen; dahinter kann ein Kommentar stehen
            val tail = minOf(total, 65_557L).toInt()
            val end = read(file, total - tail, tail)
            val p = (tail - 22 downTo 0).firstOrNull { end.int(it) == 0x06054b50L && it + 22 + end.short(it + 20) <= tail } ?: return null
            val endAt = total - tail + p
            var count = end.short(p + 10).toLong()
            var size = end.int(p + 12)
            var start = end.int(p + 16)
            var last = endAt
            if (p >= 20 && end.int(p - 20) == 0x07064b50L) {
                // ZIP64: sehr große Archive
                last = end.long(p - 20 + 8)
                val big = read(file, last, 56)
                if (big.int(0) != 0x06064b50L) return null
                count = big.long(32)
                size = big.long(40)
                start = big.long(48)
            }
            if (size > 64_000_000 || count > 500_000 || end.short(p + 4) != 0 && end.short(p + 4) != 0xFFFF) return null
            // Manchmal steht etwas vor dem Archiv (selbstentpackend), dann stimmen alle Angaben um dieses Stück nicht
            val shift = last - size - start
            if (shift < 0) return null
            val d = read(file, start + shift, size.toInt())
            val out = ArrayList<Entry>()
            var at = 0
            for (i in 0 until count.toInt()) {
                if (d.int(at) != 0x02014b50L) return null
                val flags = d.short(at + 8)
                val method = d.short(at + 10)
                var packed = d.int(at + 20)
                var full = d.int(at + 24)
                val nameSize = d.short(at + 28)
                val extraSize = d.short(at + 30)
                var offset = d.int(at + 42)
                val raw = d.copyOfRange(at + 46, at + 46 + nameSize)
                var x = at + 46 + nameSize
                val extraEnd = x + extraSize
                while (x + 4 <= extraEnd) {
                    val length = d.short(x + 2)
                    if (d.short(x) == 1) {
                        var q = x + 4
                        if (full == 0xFFFFFFFFL) { full = d.long(q); q += 8 }
                        if (packed == 0xFFFFFFFFL) { packed = d.long(q); q += 8 }
                        if (offset == 0xFFFFFFFFL) offset = d.long(q)
                    }
                    x += 4 + length
                }
                val name = if (flags and 0x800 != 0) raw.decodeToString() else Archives.decodeName(raw)
                val locked = flags and 1 != 0
                if (!locked && method != 0 && method != 8) return null
                val path = Archives.tidy(name)
                if (path.isNotEmpty()) out += Entry(ArchiveItem(i, path, full, name.endsWith('/') || name.endsWith('\\'), locked), offset, method, packed, d.int(at + 16))
                at = extraEnd + d.short(at + 32)
            }
            ZipDirectory(file, out, shift)
        }.getOrNull()
    }
}
