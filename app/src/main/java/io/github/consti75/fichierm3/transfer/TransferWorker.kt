package io.github.consti75.fichierm3.transfer

import android.content.ContentValues
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import io.github.consti75.fichierm3.ApiException
import io.github.consti75.fichierm3.Session
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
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
class TransferWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val manager = TransferManager.get(context)
    private val store = manager.store
    private val notifications = TransferNotifications(context)
    private val id = params.inputData.getString(KEY_ID).orEmpty()

    override suspend fun doWork(): Result {
        val start = store[id] ?: return Result.success()
        if (start.status.finished || start.status == TransferStatus.PAUSED) return Result.success()

        manager.acquireSlot(start.kind)
        try {
            val current = store[id] ?: return Result.success()
            if (current.status.finished || current.status == TransferStatus.PAUSED) return Result.success()
            store.update(id) { it.copy(status = TransferStatus.RUNNING, error = null) }
            runCatching { setForeground(foregroundInfo(current)) }

            when (current.kind) {
                TransferKind.DOWNLOAD -> download()
                TransferKind.UPLOAD -> upload()
            }
            val done = store[id]!!
            store.update(id) { it.copy(status = TransferStatus.DONE, done = it.total.coerceAtLeast(it.done), speed = 0) }
            notifications.finished(done, success = true)
            return Result.success()
        } catch (e: CancellationException) {
            // Vom Nutzer pausiert/abgebrochen (Status schon gesetzt) oder vom System gestoppt
            // (z. B. WLAN weg): dann wartet die Übertragung, WorkManager startet sie neu.
            store.update(id) {
                if (it.status == TransferStatus.RUNNING) it.copy(status = TransferStatus.QUEUED, speed = 0) else it
            }
            throw e
        } catch (e: Exception) {
            if (isStopped) {
                store.update(id) {
                    if (it.status == TransferStatus.RUNNING) it.copy(status = TransferStatus.QUEUED, speed = 0) else it
                }
                return Result.retry()
            }
            val message = errorText(e)
            store.update(id) { it.copy(status = TransferStatus.FAILED, error = message, speed = 0) }
            store[id]?.let { notifications.finished(it, success = false) }
            // Nicht automatisch wiederholen: 1fichier sperrt sonst die IP.
            return Result.failure()
        } finally {
            manager.releaseSlot(start.kind)
            notifications.cancelProgress(id)
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        foregroundInfo(store[id] ?: Transfer(id, TransferKind.DOWNLOAD, "", -1))

    private fun foregroundInfo(t: Transfer): ForegroundInfo {
        val notification = notifications.progress(t)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notifications.idFor(id), notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notifications.idFor(id), notification)
        }
    }

    // ---------- Download ----------

    private suspend fun download() = withContext(Dispatchers.IO) {
        val t = store[id]!!
        val api = Session.get(applicationContext).requireApi()
        val token = api.downloadToken(t.fileUrl!!)

        val target = t.localUri?.let(Uri::parse) ?: createTarget(t).also { uri ->
            store.update(id) { it.copy(localUri = uri.toString()) }
        }
        var offset = existingSize(target).let { if (t.total in 1 until it) 0 else it }

        val connection = URL(token.url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 30_000
            connection.readTimeout = 60_000
            if (offset > 0) connection.setRequestProperty("Range", "bytes=$offset-")
            val code = connection.responseCode
            if (code == 416 && offset > 0 && (t.total <= 0 || offset >= t.total)) {
                finishTarget(target)
                return@withContext
            }
            if (code !in 200..299) throw IOException("Download-Server antwortet mit HTTP $code")
            if (code == 200) offset = 0 // Server unterstützt hier kein Fortsetzen: von vorn.
            val length = connection.getHeaderField("Content-Length")?.toLongOrNull() ?: -1
            val total = if (length >= 0) offset + length else t.total
            if (token.contentType.isNotBlank() && t.contentType.isBlank()) {
                store.update(id) { it.copy(contentType = token.contentType) }
            }
            store.update(id) { it.copy(done = offset, total = total) }

            openTarget(target, append = offset > 0).use { out ->
                connection.inputStream.use { input -> copy(input, out, offset) }
            }
        } finally {
            connection.disconnect()
        }
        finishTarget(target)
    }

    private fun createTarget(t: Transfer): Uri {
        val resolver = applicationContext.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, t.name)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER")
                put(MediaStore.Downloads.IS_PENDING, 1)
                if (t.contentType.isNotBlank()) put(MediaStore.Downloads.MIME_TYPE, t.contentType)
            }
            return resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Datei im Download-Ordner konnte nicht angelegt werden")
        }
        val dir = File(applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), FOLDER).apply { mkdirs() }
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
            ?: throw IOException("Ziel-Datei kann nicht geöffnet werden")

    private fun finishTarget(uri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme != "file") {
            val values = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            applicationContext.contentResolver.update(uri, values, null, null)
        }
    }

    // ---------- Upload ----------

    private suspend fun upload() = withContext(Dispatchers.IO) {
        val t = store[id]!!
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
            else resolver.openInputStream(source) ?: throw IOException("Datei kann nicht gelesen werden")
            connection.outputStream.use { out ->
                out.write(head)
                input.use { copy(it, out, 0) }
                out.write(tail)
            }
            val code = connection.responseCode
            if (code !in 200..399) {
                val text = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IOException(
                    if (code == 403) "Upload verweigert (Speicherplatz voll?)" else "Upload-Server antwortet mit HTTP $code ${text.take(120)}",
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
                val link = json.optJSONArray("links")?.optJSONObject(0)?.optString("download")
                if (!link.isNullOrBlank()) store.update(id) { it.copy(fileUrl = link) }
            } finally {
                end.disconnect()
            }
        }

        // Kopie im Cache aufräumen.
        if (source.scheme == "file" && source.path?.startsWith(applicationContext.cacheDir.path) == true) {
            File(source.path!!).parentFile?.deleteRecursively()
        }
    }

    // ---------- Gemeinsam ----------

    private suspend fun copy(input: InputStream, out: OutputStream, startAt: Long) {
        val buffer = ByteArray(64 * 1024)
        var done = startAt
        var lastUpdate = 0L
        var lastNotify = 0L
        var windowStart = System.currentTimeMillis()
        var windowBytes = 0L
        var speed = 0L
        while (true) {
            if (isStopped) throw CancellationException("gestoppt")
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
            if (now - lastUpdate >= 400) {
                lastUpdate = now
                val d = done
                val s = speed
                store.update(id, persist = false) { it.copy(done = d, speed = s) }
                if (now - lastNotify >= 1000) {
                    lastNotify = now
                    store[id]?.let { notifications.showProgress(it) }
                }
            }
        }
        out.flush()
        val d = done
        store.update(id) { it.copy(done = d) }
    }

    private fun errorText(e: Exception): String = when (e) {
        is ApiException -> e.message ?: "Fehler vom Server"
        is java.net.UnknownHostException -> "Keine Internetverbindung"
        is java.net.SocketTimeoutException -> "Zeitüberschreitung"
        is SecurityException -> "Kein Zugriff mehr auf die Datei (bitte erneut auswählen)"
        else -> e.message ?: e.javaClass.simpleName
    }

    companion object {
        const val KEY_ID = "id"
        const val FOLDER = "Fichier M3"
    }
}
