package io.github.consti75.fichierm3.reader

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.core.content.edit
import io.github.consti75.fichierm3.FichierDocumentsProvider
import io.github.consti75.fichierm3.RemoteFile
import io.github.consti75.fichierm3.RemoteReader
import io.github.consti75.fichierm3.Session
import io.github.consti75.fichierm3.player.ImageCache
import io.github.consti75.fichierm3.transfer.TransferRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream

/** Woher der Leser seine Datei bekommt. */
sealed class ReadSource(val name: String, val size: Long, /** Merkt sich die Stelle, an der man war. */ val key: String) {
    val extension get() = name.substringAfterLast('.', "").lowercase()

    /** Ganze Datei auf dem Gerät; [onProgress] beim Laden. */
    abstract suspend fun file(context: Context, onProgress: (Float) -> Unit = {}): File

    /** Zum Hineinschauen: liest bei großen Dateien nur, was gebraucht wird. */
    abstract suspend fun descriptor(context: Context): ParcelFileDescriptor

    /** Muss beim Lesen gespart werden, weil jedes Byte aus dem Netz kommt? */
    open fun remote(context: Context) = false

    /** In einer anderen App öffnen. */
    abstract fun viewIntent(context: Context): Intent?

    class Remote(val file: RemoteFile) : ReadSource(file.name, file.size, file.url) {
        override suspend fun file(context: Context, onProgress: (Float) -> Unit): File {
            if (file.size > MAX) throw ReadException(ReadException.Reason.TOO_BIG)
            return ImageCache.get(context).file(file, onProgress)
        }

        override suspend fun descriptor(context: Context): ParcelFileDescriptor = withContext(Dispatchers.IO) {
            if (remote(context)) RemoteReader.open(context, Session.get(context).requireApi(), file) else open(file(context))
        }

        override fun remote(context: Context) = file.size > SMALL && ImageCache.get(context).cached(file) == null
        override fun viewIntent(context: Context): Intent = FichierDocumentsProvider.viewIntent(context, file)
    }

    /** Heruntergeladene Datei (`content://…`). */
    class Local(name: String, size: Long, private val uri: Uri) : ReadSource(name, size, uri.toString()) {
        override suspend fun file(context: Context, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
            if (uri.scheme == "file") return@withContext File(uri.path!!)
            val target = scratch(context, "$key|$size", extension)
            if (!target.exists()) store(target) { out -> context.contentResolver.openInputStream(uri)?.use { it.copyTo(out) } ?: throw IOException("open") }
            target
        }

        override suspend fun descriptor(context: Context): ParcelFileDescriptor = withContext(Dispatchers.IO) {
            context.contentResolver.openFileDescriptor(uri, "r") ?: throw IOException("open")
        }

        override fun viewIntent(context: Context): Intent? =
            if (uri.scheme == "file") null
            else Intent(Intent.ACTION_VIEW).setDataAndType(uri, context.contentResolver.getType(uri) ?: mimeOf(name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /** Aus einem Archiv ausgepackt. */
    class Unpacked(name: String, key: String, val file: File) : ReadSource(name, file.length(), key) {
        override suspend fun file(context: Context, onProgress: (Float) -> Unit): File = file
        override suspend fun descriptor(context: Context): ParcelFileDescriptor = open(file)
        override fun viewIntent(context: Context): Intent {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file, name)
            return Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeOf(name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    companion object {
        /** Bis hierhin gleich ganz laden, darüber nur stückweise vom Server lesen. */
        private const val SMALL = 25_000_000L
        private const val MAX = 1_500_000_000L

        private fun open(file: File) = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)

        fun mimeOf(name: String): String =
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

        /** Platz für Ausgepacktes im Cache; [id] bestimmt den Namen. */
        internal fun scratch(context: Context, id: String, extension: String): File {
            val dir = File(context.cacheDir, "unpacked").apply { mkdirs() }
            return File(dir, java.security.MessageDigest.getInstance("SHA-1").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }.take(24) + "." + extension.take(8).filter { it.isLetterOrDigit() })
        }

        /** Erst fertig geschrieben unter dem richtigen Namen ablegen; Ältestes löschen, wenn es zu viel wird. */
        internal suspend fun store(target: File, write: suspend (OutputStream) -> Unit) {
            val part = File(target.path + ".part")
            try {
                part.outputStream().buffered(128 * 1024).use { write(it) }
                if (!part.renameTo(target)) throw IOException("rename")
            } finally {
                part.delete()
            }
            var sum = 0L
            target.parentFile?.listFiles().orEmpty().sortedByDescending { it.lastModified() }.forEach { f ->
                sum += f.length()
                if (sum > 500_000_000L && f != target) f.delete()
            }
        }
    }
}

/** Datei in „Downloads/Fichier M3“ ablegen (vor Android 10 im Ordner der App). */
internal suspend fun saveToDownloads(context: Context, name: String, subPath: String, write: suspend (OutputStream) -> Unit) = withContext(Dispatchers.IO) {
    val sub = TransferRunner.cleanSubPath(subPath)
    val clean = TransferRunner.cleanSubPath(name).ifEmpty { "file" }
    val folder = TransferRunner.FOLDER + if (sub.isEmpty()) "" else "/$sub"
    if (Build.VERSION.SDK_INT >= 29) {
        val resolver = context.contentResolver
        val uri = resolver.insert(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, clean)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$folder")
                put(MediaStore.Downloads.IS_PENDING, 1)
            },
        ) ?: throw IOException("insert")
        try {
            (resolver.openOutputStream(uri) ?: throw IOException("open")).buffered(128 * 1024).use { write(it) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    } else {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), folder).apply { mkdirs() }
        var file = File(dir, clean)
        var n = 1
        while (file.exists()) file = File(dir, clean.substringBeforeLast('.') + " (${n++})" + clean.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" })
        try {
            file.outputStream().buffered(128 * 1024).use { write(it) }
        } catch (e: Throwable) {
            file.delete()
            throw e
        }
    }
}

/** Darstellung von Comics und PDFs. */
enum class PageMode { PAGES, RTL, SCROLL }

/** Gemerkte Lesestellen und Einstellungen des Lesers. */
class ReadMarks private constructor(private val context: Context) {
    private val places = context.getSharedPreferences("read_places", Context.MODE_PRIVATE)
    private val prefs = context.getSharedPreferences("reader", Context.MODE_PRIVATE)

    /** Seite (Comics, PDF) bzw. „Kapitel:Anteil“ (Bücher). */
    fun place(key: String): String? = places.getString(key, null)?.substringAfter('|')

    fun setPlace(key: String, place: String) {
        places.edit { putString(key, "${System.currentTimeMillis()}|$place") }
        val all = places.all
        if (all.size > MAX) places.edit {
            all.entries.sortedBy { (it.value as? String)?.substringBefore('|')?.toLongOrNull() ?: 0 }.take(all.size - MAX * 3 / 4).forEach { remove(it.key) }
        }
    }

    /** Für diese Datei gewählt, sonst null. */
    fun ownMode(key: String): PageMode? = mode("mode:$key")
    fun mode(kind: ReadKind): PageMode = mode("mode:" + kind.name) ?: if (kind == ReadKind.PDF) PageMode.SCROLL else PageMode.PAGES
    private fun mode(id: String) = prefs.getString(id, null)?.let { n -> PageMode.entries.find { it.name == n } }
    fun setMode(key: String, kind: ReadKind, mode: PageMode) = prefs.edit { putString("mode:$key", mode.name); putString("mode:" + kind.name, mode.name) }

    /** Zwei Seiten nebeneinander im Querformat. */
    var twoPages: Boolean
        get() = prefs.getBoolean("two", true)
        set(v) = prefs.edit { putBoolean("two", v) }
    /** Schriftgröße in Prozent. */
    var textSize: Int
        get() = prefs.getInt("text", 100)
        set(v) = prefs.edit { putInt("text", v) }

    fun clear() {
        places.edit { clear() }
        prefs.edit { clear() }
        for (d in listOf("unpacked", "pages")) File(context.cacheDir, d).deleteRecursively()
    }

    companion object {
        private const val MAX = 400

        @SuppressLint("StaticFieldLeak")
        @Volatile private var instance: ReadMarks? = null
        fun get(context: Context): ReadMarks = instance ?: synchronized(this) { instance ?: ReadMarks(context.applicationContext).also { instance = it } }
    }
}
