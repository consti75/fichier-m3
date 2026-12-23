package io.github.consti75.fichierm3.transfer

import io.github.consti75.fichierm3.tr
import io.github.consti75.fichierm3.R
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import io.github.consti75.fichierm3.ApiException
import io.github.consti75.fichierm3.AppSettings
import io.github.consti75.fichierm3.Session
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import android.webkit.MimeTypeMap
import io.github.consti75.fichierm3.AccountIndex
import io.github.consti75.fichierm3.ListingStore
import io.github.consti75.fichierm3.RemoteFile
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/** Führt genau eine Übertragung (Download oder Upload) aus. */
internal class TransferRunner(private val applicationContext: Context, private val manager: TransferManager) {
    private val store = manager.store
    private val notifications = TransferNotifications(applicationContext)

    suspend fun run(id: String) {
        store.update(id) { if (it.status == TransferStatus.QUEUED) it.copy(status = TransferStatus.RUNNING, error = null) else it }
        val start = store[id]?.takeIf { it.status == TransferStatus.RUNNING } ?: return
        try {
            when (start.kind) {
                TransferKind.DOWNLOAD -> download(id)
                TransferKind.UPLOAD -> upload(id)
            }
            store.update(id) { it.copy(status = TransferStatus.DONE, done = it.total.coerceAtLeast(it.done), speed = 0) }
            val done = store[id] ?: return
            if (done.kind == TransferKind.UPLOAD) uploaded(done)
            if (!done.auto) notifications.finished(done, success = true)
            if (done.kind == TransferKind.DOWNLOAD) verify(done)
        } catch (e: CancellationException) {
            interrupted(id)
            throw e
        } catch (e: Exception) {
            // Pausieren schließt die Verbindung: Der Lesefehler ist dann kein echter Fehler.
            if (!currentCoroutineContext().isActive || store[id]?.status != TransferStatus.RUNNING) {
                interrupted(id)
                return
            }
            // Netz weg: warten statt aufgeben. Android startet uns wieder, sobald eine Verbindung da ist.
            if (e is IOException && e !is ApiException && !manager.online()) {
                store.update(id) { it.copy(status = TransferStatus.QUEUED, speed = 0) }
                return
            }
            val message = errorText(e)
            store.update(id) { it.copy(status = TransferStatus.FAILED, error = message, speed = 0) }
            store[id]?.let { notifications.finished(it, success = false) }
            // Nicht automatisch wiederholen: 1fichier sperrt sonst die IP.
        } finally {
            manager.onDisconnected(id)
        }
    }

    /** Fertigen Download mit der Prüfsumme von 1fichier vergleichen. Die Datei bleibt in jedem Fall erhalten. */
    private suspend fun verify(t: Transfer) {
        if (t.checksum.length != 128 || !AppSettings.get(applicationContext).current.verifyDownloads) return
        val uri = Uri.parse(t.localUri ?: return)
        store.update(t.id) { it.copy(check = CheckResult.RUNNING) }
        var result = CheckResult.NONE
        try {
            result = withContext(Dispatchers.IO) {
                val hash = Whirlpool()
                val buffer = ByteArray(256 * 1024)
                val input = if (uri.scheme == "file") File(uri.path!!).inputStream()
                else applicationContext.contentResolver.openInputStream(uri) ?: return@withContext CheckResult.NONE
                input.use {
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = it.read(buffer)
                        if (n < 0) break
                        hash.update(buffer, 0, n)
                    }
                }
                if (hash.hex().equals(t.checksum, ignoreCase = true)) CheckResult.OK else CheckResult.BAD
            }
            if (result == CheckResult.BAD) notifications.damaged(t)
        } catch (e: IOException) {
            // Datei inzwischen verschoben oder gelöscht: keine Aussage möglich.
        } finally {
            store.update(t.id) { it.copy(check = result) }
        }
    }

    /** Vom Nutzer pausiert (Status schon gesetzt) oder vom System gestoppt: dann wieder einreihen. */
    private fun interrupted(id: String) = store.update(id) {
        if (it.status == TransferStatus.RUNNING) it.copy(status = TransferStatus.QUEUED, speed = 0, stops = it.stops + 1) else it
    }

    /** Fertiger Upload: sofort in der Dateiliste zeigen, Quelle freigeben. */
    private fun uploaded(t: Transfer) {
        manager.releaseSource(t)
        val listings = ListingStore.get(applicationContext)
        val link = t.fileUrl
        if (link.isNullOrBlank()) {
            listings.markStale(t.folderId)
            return
        }
        val now = LocalDateTime.now(ZoneId.of("Europe/Paris")).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
        val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(t.name.substringAfterLast('.', "").lowercase()).orEmpty()
        val file = RemoteFile(name = t.name, size = t.total, url = link, date = now, contentType = type, checksum = t.checksum)
        listings.addFile(t.folderId, file)
        AccountIndex.get(applicationContext).add(file)
    }

    // ---------- Download ----------

    private suspend fun download(id: String) = withContext(Dispatchers.IO) {
        val t = store[id] ?: throw CancellationException("entfernt")
        val api = Session.get(applicationContext).requireApi()
        val token = api.downloadToken(
            t.fileUrl!!,
            password = t.sealedPassword?.let { Session.get(applicationContext).vault.unseal(it) },
        )

        val target = t.localUri?.let(Uri::parse) ?: createTarget(t).also { uri ->
            store.update(id) { it.copy(localUri = uri.toString()) }
        }
        var offset = existingSize(target).let { if (t.total in 1 until it) 0 else it }

        val connection = URL(token.url).openConnection() as HttpURLConnection
        manager.onConnected(id) { connection.disconnect() }
        try {
            connection.connectTimeout = 30_000
            connection.readTimeout = 60_000
            if (offset > 0) connection.setRequestProperty("Range", "bytes=$offset-")
            val code = connection.responseCode
            if (code == 416 && offset > 0 && (t.total <= 0 || offset >= t.total)) {
                finishTarget(target)
                return@withContext
            }
            if (code !in 200..299) throw IOException(tr(R.string.err_download_http, code))
            if (code == 200) offset = 0 // Server unterstützt hier kein Fortsetzen: von vorn.
            val length = connection.getHeaderField("Content-Length")?.toLongOrNull() ?: -1
            val total = if (length >= 0) offset + length else t.total
            if (token.contentType.isNotBlank() && t.contentType.isBlank()) {
                store.update(id) { it.copy(contentType = token.contentType) }
            }
            store.update(id) { it.copy(done = offset, total = total) }

            openTarget(target, append = offset > 0).use { out ->
                connection.inputStream.use { input -> copy(id, input, out, offset) }
            }
        } finally {
            connection.disconnect()
        }
        finishTarget(target)
    }

    private fun relativePath(sub: String): String {
        val clean = cleanSubPath(sub)
        return "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER" + if (clean.isEmpty()) "" else "/$clean"
    }

    private fun createTarget(t: Transfer): Uri {
        val resolver = applicationContext.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, t.name)
                put(MediaStore.Downloads.RELATIVE_PATH, relativePath(t.subPath))
                put(MediaStore.Downloads.IS_PENDING, 1)
                if (t.contentType.isNotBlank()) put(MediaStore.Downloads.MIME_TYPE, t.contentType)
            }
            return resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException(tr(R.string.err_create_file))
        }
        val dir = File(applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "$FOLDER/${cleanSubPath(t.subPath)}").apply { mkdirs() }
        var file = File(dir, t.name)
        var n = 1
        while (file.exists()) {
            file = File(dir, t.name.substringBeforeLast('.') + " ($n)" + t.name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" })
            n++
        }
        return Uri.fromFile(file)
    }

    private fun existingSize(uri: Uri): Long = runCatching {
        if (uri.scheme == "file") File(uri.path!!).length()
        else applicationContext.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L
    }.getOrDefault(0L)

    private fun openTarget(uri: Uri, append: Boolean): OutputStream =
        if (uri.scheme == "file") FileOutputStream(File(uri.path!!), append)
        else applicationContext.contentResolver.openOutputStream(uri, if (append) "wa" else "wt")
            ?: throw IOException(tr(R.string.err_open_target))

    private fun finishTarget(uri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme != "file") {
            val values = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            applicationContext.contentResolver.update(uri, values, null, null)
        }
    }

    // ---------- Upload ----------

    private suspend fun upload(id: String) = withContext(Dispatchers.IO) {
        val t = store[id] ?: throw CancellationException("entfernt")
        val source = Uri.parse(t.localUri!!)
        val resolver = applicationContext.contentResolver
        val size = TransferManager.describe(resolver, source).second.takeIf { it >= 0 } ?: t.total

        val api = Session.get(applicationContext).requireApi()
        val server = api.uploadServer()
        val boundary = "----FichierM3" + UUID.randomUUID().toString().replace("-", "")
        val safeName = t.name.replace("\"", "'").replace("\r", "").replace("\n", "")
        val head = buildString {
            append("--$boundary\r\n")
            append("Content-Disposition: form-data; name=\"did\"\r\n\r\n")
            append(t.folderId).append("\r\n")
            append("--$boundary\r\n")
            append("Content-Disposition: form-data; name=\"file[]\"; filename=\"$safeName\"\r\n")
            append("Content-Type: application/octet-stream\r\n\r\n")
        }.toByteArray()
        val tail = "\r\n--$boundary--\r\n".toByteArray()

        val url = URL("https://${server.host}/upload.cgi?id=${URLEncoder.encode(server.id, "UTF-8")}")
        val connection = url.openConnection() as HttpURLConnection
        manager.onConnected(id) { connection.disconnect() }
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = 30_000
            connection.readTimeout = 10 * 60_000
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            if (size >= 0) connection.setFixedLengthStreamingMode(head.size + size + tail.size)
            else connection.setChunkedStreamingMode(64 * 1024)
            store.update(id) { it.copy(total = size, done = 0) }

            val input = if (source.scheme == "file") File(source.path!!).inputStream()
            else resolver.openInputStream(source) ?: throw IOException(tr(R.string.err_read_file))
            connection.outputStream.use { out ->
                out.write(head)
                input.use { copy(id, it, out, 0) }
                out.write(tail)
            }
            val code = connection.responseCode
            if (code !in 200..399) {
                val text = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IOException(
                    if (code == 403) tr(R.string.err_upload_forbidden) else tr(R.string.err_upload_http, code) + " " + text.take(120),
                )
            }
            runCatching { connection.inputStream.use { it.readBytes() } }
        } finally {
            connection.disconnect()
        }

        // Link der hochgeladenen Datei abholen (nicht nötig, aber praktisch zum Teilen).
        runCatching {
            val end = URL("https://${server.host}/end.pl?xid=${URLEncoder.encode(server.id, "UTF-8")}")
                .openConnection() as HttpURLConnection
            try {
                end.connectTimeout = 30_000
                end.readTimeout = 30_000
                end.setRequestProperty("JSON", "1")
                val json = JSONObject(end.inputStream.bufferedReader().use { it.readText() })
                val entry = json.optJSONArray("links")?.optJSONObject(0)
                val link = entry?.optString("download")
                if (!link.isNullOrBlank()) {
                    store.update(id) { it.copy(fileUrl = link, checksum = entry.optString("whirlpool")) }
                }
            } finally {
                end.disconnect()
            }
        }
    }

    // ---------- Gemeinsam ----------

    private suspend fun copy(id: String, input: InputStream, out: OutputStream, startAt: Long) {
        val buffer = ByteArray(256 * 1024)
        var done = startAt
        var lastUpdate = 0L
        var windowStart = System.currentTimeMillis()
        var windowBytes = 0L
        var speed = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            done += read
            windowBytes += read
            val now = System.currentTimeMillis()
            if (now - windowStart >= 1000) {
                speed = windowBytes * 1000 / (now - windowStart)
                windowStart = now
                windowBytes = 0
            }
            if (now - lastUpdate >= 500) {
                lastUpdate = now
                val d = done
                val s = speed
                store.update(id, persist = false) { it.copy(done = d, speed = s) }
            }
        }
        out.flush()
        val d = done
        store.update(id) { it.copy(done = d) }
    }

    private fun errorText(e: Exception): String = when (e) {
        is ApiException -> e.message ?: tr(R.string.err_server)
        is java.net.UnknownHostException -> tr(R.string.err_offline)
        is java.net.SocketTimeoutException -> tr(R.string.err_timeout)
        is SecurityException -> tr(R.string.err_no_access)
        else -> e.message ?: e.javaClass.simpleName
    }

    companion object {
        const val FOLDER = "Fichier M3"

        /** Unterordner ohne Zeichen, die Android in Ordnernamen ablehnt, und ohne „..“. */
        fun cleanSubPath(path: String): String = path.split('/')
            .map { it.replace(Regex("[\\\\:*?\"<>|\\p{Cntrl}]"), "_").trim().trimEnd('.') }
            .filter { it.isNotEmpty() }
            .joinToString("/")
    }
}
