package io.github.consti75.fichierm3.reader

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.consti75.fichierm3.RemoteFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Etwas, das gerade gelesen wird. [siblings]: die Comics bzw. Bücher daneben (für „Weiter mit …“),
 * [images]: Bilder aus einem Archiv, [start]: Seite, mit der es losgeht.
 */
class ReaderState(
    val kind: ReadKind,
    val source: ReadSource,
    val siblings: List<RemoteFile> = emptyList(),
    val images: List<ArchiveItem>? = null,
    val start: Int? = null,
) {
    val title: String get() = if (images != null) images.firstOrNull()?.parent?.substringAfterLast('/')?.ifEmpty { null } ?: source.name else source.name

    // Archiv: bleibt erhalten, während man daraus etwas ansieht
    internal var listing by mutableStateOf<Archives.Listing?>(null)
    var path by mutableStateOf("")
    /** So viele Einträge sind beim Hineinschauen schon gefunden (bei großen Archiven dauert das). */
    var found by mutableIntStateOf(0)

    fun next(): RemoteFile? {
        val here = (source as? ReadSource.Remote)?.file ?: return null
        val i = siblings.indexOfFirst { it.url == here.url }
        return if (i < 0) null else siblings.getOrNull(i + 1)
    }

    companion object {
        fun of(file: RemoteFile, around: List<RemoteFile>): ReaderState? {
            val kind = file.readKind ?: return null
            return ReaderState(kind, ReadSource.Remote(file), around.filter { it.readKind == kind })
        }

        fun of(name: String, size: Long, uri: Uri): ReaderState? = ReadKind.of(name)?.let { ReaderState(it, ReadSource.Local(name, size, uri)) }
    }
}

internal val ReadSource.single: String? get() = if (ReadKind.packedSingle(name)) name.substringBeforeLast('.') else null

/** Einen Eintrag aus dem Archiv in den Cache auspacken. */
internal suspend fun unpack(context: Context, source: ReadSource, item: ArchiveItem, onProgress: (Float) -> Unit): ReadSource.Unpacked = withContext(Dispatchers.IO) {
    if (item.locked) throw ReadException(ReadException.Reason.LOCKED)
    val key = "${source.key}|${source.size}|${item.index}|${item.path}"
    val target = ReadSource.scratch(context, key, item.name.substringAfterLast('.', ""))
    if (!target.exists()) {
        source.descriptor(context).use { fd ->
            Archives.walk(fd, source.single) { i, content ->
                if (i.index == item.index) ReadSource.store(target) { out ->
                    var done = 0L
                    content.copyTo(out) { n -> done += n; if (item.size > 0) onProgress((done.toFloat() / item.size).coerceAtMost(1f)) }
                }
                i.index < item.index
            }
        }
        if (!target.exists()) throw ReadException(ReadException.Reason.UNREADABLE)
    }
    ReadSource.Unpacked(item.name, key, target)
}

/** Einträge [items] nach „Downloads“ auspacken, mit ihren Ordnern unter [folder]. Liefert die Zahl der Dateien. */
internal suspend fun unpackToDownloads(context: Context, source: ReadSource, items: List<ArchiveItem>, folder: String?, onDone: (Int) -> Unit): Int = withContext(Dispatchers.IO) {
    val wanted = items.filter { !it.folder && !it.locked }.associateBy { it.index }
    if (wanted.isEmpty()) throw ReadException(if (items.any { it.locked }) ReadException.Reason.LOCKED else ReadException.Reason.EMPTY)
    val last = wanted.keys.max()
    var done = 0
    source.descriptor(context).use { fd ->
        Archives.walk(fd, source.single) { i, content ->
            wanted[i.index]?.let { item ->
                saveToDownloads(context, item.name, if (folder == null) "" else "$folder/${item.parent}") { out -> content.copyTo(out) }
                onDone(++done)
            }
            i.index < last
        }
    }
    done
}
