package io.github.consti75.fichierm3

import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.ProxyFileDescriptorCallback
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.system.ErrnoException
import android.system.OsConstants
import android.webkit.MimeTypeMap
import kotlinx.coroutines.runBlocking
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Zeigt die 1fichier-Dateien im Android-Dateiauswahl-Dialog („Datei auswählen“ in anderen Apps).
 * Nur lesen. Dateien werden nicht vorab heruntergeladen: Gelesen wird über eine Proxy-Dateinummer
 * direkt vom Download-Server, mit Range-Anfragen, sodass auch Springen (z. B. in Videos) geht.
 *
 * Dokument-IDs: `d:<ordnerId>:<besitzer>` für Ordner (Besitzer leer = eigener), `f:<link>` für Dateien.
 */
class FichierDocumentsProvider : DocumentsProvider() {

    override fun onCreate(): Boolean = true

    private val ctx: Context get() = context!!

    private fun api(): FichierApi? = Session.get(ctx).api.value

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val c = MatrixCursor(projection ?: ROOT_COLUMNS)
        if (api() == null) return c // abgemeldet: kein Eintrag
        if (AppLock.active(ctx)) return c // App-Sperre: Dateien auch hier nicht ohne Entsperren zeigen
        c.newRow().apply {
            add(Root.COLUMN_ROOT_ID, ROOT_ID)
            add(Root.COLUMN_DOCUMENT_ID, folderId(0, null))
            add(Root.COLUMN_TITLE, ctx.getString(R.string.app_name))
            add(Root.COLUMN_SUMMARY, ctx.getString(R.string.docs_root_summary))
            add(Root.COLUMN_ICON, R.mipmap.ic_launcher)
            add(Root.COLUMN_FLAGS, Root.FLAG_SUPPORTS_IS_CHILD)
            add(Root.COLUMN_MIME_TYPES, "*/*")
        }
        return c
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val c = MatrixCursor(projection ?: DOC_COLUMNS)
        when {
            documentId.startsWith("d:") -> {
                val (id, owner) = parseFolder(documentId)
                val name = if (id == 0L) ctx.getString(R.string.app_name)
                else folderNames[documentId] ?: runCatching { load(id, owner).name }.getOrNull() ?: "?"
                addFolder(c, documentId, name)
            }
            documentId.startsWith("f:") -> addFile(c, fileFor(documentId))
            else -> throw FileNotFoundException(documentId)
        }
        return c
    }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor {
        val c = MatrixCursor(projection ?: DOC_COLUMNS)
        val (id, owner) = parseFolder(parentDocumentId)
        val listing = load(id, owner)
        for (f in listing.folders) {
            val docId = folderId(f.id, f.owner)
            folderNames[docId] = f.name
            addFolder(c, docId, f.name)
        }
        for (f in listing.files) addFile(c, f)
        return c
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean =
        parentDocumentId == folderId(0, null) || parents[documentId]?.let { p ->
            // Kette nach oben ablaufen, soweit bekannt
            var cur: String? = p
            var guard = 0
            while (cur != null && guard++ < 64) {
                if (cur == parentDocumentId) return true
                cur = parents[cur]
            }
            false
        } ?: false

    override fun getDocumentType(documentId: String): String =
        if (documentId.startsWith("d:")) Document.MIME_TYPE_DIR else mimeOf(fileFor(documentId))

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        if (mode != "r") throw UnsupportedOperationException("read only")
        if (!documentId.startsWith("f:")) throw FileNotFoundException(documentId)
        val api = api() ?: throw FileNotFoundException("not logged in")
        return RemoteReader.open(ctx, api, fileFor(documentId))
    }

    // ---------- Hilfen ----------

    private fun load(id: Long, owner: String?): Listing {
        val api = api() ?: throw FileNotFoundException("not logged in")
        val listing = try {
            runBlocking { api.list(id, owner) }
        } catch (e: IOException) {
            throw FileNotFoundException(e.message)
        }
        val parent = folderId(id, owner)
        for (f in listing.files) { files[f.url] = f; parents["f:" + f.url] = parent }
        for (f in listing.folders) parents[folderId(f.id, f.owner)] = parent
        return listing
    }

    private fun fileFor(documentId: String): RemoteFile {
        val url = documentId.removePrefix("f:")
        files[url]?.let { return it }
        val api = api() ?: throw FileNotFoundException("not logged in")
        val info = try { runBlocking { api.fileInfo(url) } } catch (e: IOException) { throw FileNotFoundException(e.message) }
        return RemoteFile(info.name, info.size, url, info.date, info.contentType, info.hasPassword, info.checksum)
            .also { files[url] = it }
    }

    private fun addFolder(c: MatrixCursor, docId: String, name: String) {
        c.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, docId)
            add(Document.COLUMN_DISPLAY_NAME, name)
            add(Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR)
            add(Document.COLUMN_FLAGS, 0)
            add(Document.COLUMN_SIZE, null)
            add(Document.COLUMN_LAST_MODIFIED, null)
        }
    }

    private fun addFile(c: MatrixCursor, f: RemoteFile) {
        c.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, "f:" + f.url)
            add(Document.COLUMN_DISPLAY_NAME, f.name)
            add(Document.COLUMN_MIME_TYPE, mimeOf(f))
            add(Document.COLUMN_FLAGS, 0)
            add(Document.COLUMN_SIZE, f.size)
            add(Document.COLUMN_LAST_MODIFIED, parseDate(f.date))
        }
    }

    private fun parseDate(raw: String): Long? = runCatching {
        java.time.LocalDateTime.parse(raw.trim().replace(' ', 'T'))
            .atZone(java.time.ZoneId.of("Europe/Paris")).toInstant().toEpochMilli()
    }.getOrNull()

    companion object {
        const val ROOT_ID = "fichier"
        fun authority(context: Context) = context.packageName + ".documents"

        /** Nach An-/Abmelden: Dateiauswahl soll den Eintrag ein-/ausblenden. */
        fun notifyRootsChanged(context: Context) {
            runCatching {
                context.contentResolver.notifyChange(DocumentsContract.buildRootsUri(authority(context)), null)
            }
        }

        /** [file] in einer anderen App ansehen (nur diese eine Datei wird freigegeben, nur lesen). */
        fun viewIntent(context: Context, file: RemoteFile): Intent {
            files[file.url] = file
            return Intent(Intent.ACTION_VIEW)
                .setDataAndType(DocumentsContract.buildDocumentUri(authority(context), "f:" + file.url), mimeOf(file))
                .putExtra(Intent.EXTRA_TITLE, file.name)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        private fun mimeOf(f: RemoteFile): String =
            f.contentType.takeIf { it.contains('/') && it != "application/octet-stream" }
                ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension)
                ?: "application/octet-stream"

        private val files = ConcurrentHashMap<String, RemoteFile>()
        private val folderNames = ConcurrentHashMap<String, String>()
        private val parents = ConcurrentHashMap<String, String>()

        private fun folderId(id: Long, owner: String?) = "d:$id:${owner.orEmpty()}"
        private fun parseFolder(docId: String): Pair<Long, String?> {
            val parts = docId.removePrefix("d:").split(':', limit = 2)
            val id = parts[0].toLongOrNull() ?: throw FileNotFoundException(docId)
            return id to parts.getOrNull(1)?.takeIf { it.isNotEmpty() }
        }

        private val ROOT_COLUMNS = arrayOf(
            Root.COLUMN_ROOT_ID, Root.COLUMN_DOCUMENT_ID, Root.COLUMN_TITLE, Root.COLUMN_SUMMARY,
            Root.COLUMN_ICON, Root.COLUMN_FLAGS, Root.COLUMN_MIME_TYPES,
        )
        private val DOC_COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_FLAGS, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED,
        )
    }
}

/**
 * Liest eine 1fichier-Datei stückweise vom Download-Server. Liest die andere App der Reihe nach,
 * bleibt eine Verbindung offen; bei einem Sprung wird mit „Range“ neu angesetzt.
 */
internal class RemoteReader(
    private val newLink: suspend () -> String,
    private val size: Long,
    private val onClosed: () -> Unit,
) : ProxyFileDescriptorCallback() {
    private var token: String? = null
    private var connection: HttpURLConnection? = null
    private var stream: InputStream? = null
    private var position = -1L

    override fun onGetSize(): Long = size

    override fun onRead(offset: Long, size: Int, data: ByteArray): Int {
        if (offset >= this.size) return 0
        try {
            // Kleine Lücke nach vorn: weiterlesen statt neu verbinden
            if (stream != null && offset > position && offset - position <= SMALL_GAP) {
                while (position < offset) {
                    val n = stream!!.skip(offset - position)
                    if (n <= 0) break
                    position += n
                }
            }
            if (stream == null || position != offset) open(offset)
            var read = 0
            while (read < size) {
                val n = stream!!.read(data, read, size - read)
                if (n < 0) break
                read += n
            }
            position = offset + read
            return read
        } catch (e: IOException) {
            close()
            throw ErrnoException("onRead", OsConstants.EIO)
        }
    }

    private fun open(offset: Long) {
        close()
        // Download-Link einmal holen; läuft er ab (Fehler 4xx), einmal neu anfordern.
        for (attempt in 0..1) {
            val link = token ?: runBlocking { newLink() }.also { token = it }
            val c = URL(link).openConnection() as HttpURLConnection
            c.connectTimeout = 20_000
            c.readTimeout = 60_000
            if (offset > 0) c.setRequestProperty("Range", "bytes=$offset-")
            val code = c.responseCode
            if (code == 206 || (code == 200 && offset == 0L)) {
                connection = c
                stream = c.inputStream.buffered(256 * 1024)
                position = offset
                return
            }
            c.disconnect()
            if (code == 200) {
                // Server ohne Range-Unterstützung: bis zur Stelle vorspulen
                val s = (URL(link).openConnection() as HttpURLConnection).also { connection = it }
                val input = s.inputStream.buffered(256 * 1024)
                var skipped = 0L
                while (skipped < offset) {
                    val n = input.skip(offset - skipped)
                    if (n <= 0) throw IOException("skip")
                    skipped += n
                }
                stream = input
                position = offset
                return
            }
            token = null
        }
        throw IOException("download failed")
    }

    private fun close() {
        runCatching { stream?.close() }
        runCatching { connection?.disconnect() }
        stream = null
        connection = null
        position = -1
    }

    override fun onRelease() {
        close()
        onClosed()
    }

    companion object {
        private const val SMALL_GAP = 256 * 1024L

        /** Datei auf dem Server als Dateinummer, in der man auch springen kann. Geladen wird nur, was gelesen wird. */
        fun open(context: Context, api: FichierApi, file: RemoteFile): ParcelFileDescriptor {
            val thread = HandlerThread("fichier-read").apply { start() }
            return context.getSystemService(StorageManager::class.java).openProxyFileDescriptor(
                ParcelFileDescriptor.MODE_READ_ONLY,
                RemoteReader({ api.downloadToken(file.url).url }, file.size) { thread.quitSafely() },
                Handler(thread.looper),
            )
        }
    }
}
