package io.github.consti75.fichierm3.transfer

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import io.github.consti75.fichierm3.AppSettings
import io.github.consti75.fichierm3.RemoteFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID

/** Startet, pausiert und verwaltet Downloads und Uploads (über WorkManager). */
class TransferManager private constructor(private val context: Context) {
    val store = TransferStore.get(context)
    private val settings = AppSettings.get(context)
    private val work = WorkManager.getInstance(context)

    fun download(files: List<RemoteFile>) {
        val transfers = files
            .filterNot { file ->
                store.items.value.any {
                    it.kind == TransferKind.DOWNLOAD && it.fileUrl == file.url && !it.status.finished
                }
            }
            .map { file ->
                Transfer(
                    id = UUID.randomUUID().toString(),
                    kind = TransferKind.DOWNLOAD,
                    name = file.name,
                    total = file.size,
                    fileUrl = file.url,
                    contentType = file.contentType,
                )
            }
        store.add(transfers)
        transfers.forEach { schedule(it.id) }
    }

    /**
     * Lädt die gewählten Dateien hoch. Für Dateien, auf die die App nur vorübergehend
     * zugreifen darf (z. B. aus dem Teilen-Menü), wird vorher eine Kopie im Cache angelegt.
     */
    fun upload(uris: List<Uri>, folderId: Long, folderName: String) {
        val resolver = context.contentResolver
        val transfers = uris.map { uri ->
            val (name, size) = describe(resolver, uri)
            Transfer(
                id = UUID.randomUUID().toString(),
                kind = TransferKind.UPLOAD,
                name = name,
                total = size,
                localUri = uri.toString(),
                folderId = folderId,
                folderName = folderName,
            )
        }
        store.add(transfers)
        transfers.forEach { schedule(it.id) }
    }

    /** Macht eine Kopie im App-Cache (für Quellen ohne dauerhafte Leseberechtigung). */
    fun cacheCopy(uri: Uri): Uri {
        val resolver = context.contentResolver
        val (name, _) = describe(resolver, uri)
        val dir = File(context.cacheDir, "uploads/${UUID.randomUUID()}").apply { mkdirs() }
        val target = File(dir, name.replace('/', '_'))
        resolver.openInputStream(uri)!!.use { input -> target.outputStream().use { input.copyTo(it) } }
        return Uri.fromFile(target)
    }

    fun pause(id: String) {
        val t = store[id] ?: return
        if (t.status.finished) return
        store.update(id) { it.copy(status = TransferStatus.PAUSED, speed = 0) }
        work.cancelUniqueWork(workName(id))
    }

    fun resume(id: String) {
        val t = store[id] ?: return
        if (t.status == TransferStatus.DONE) return
        store.update(id) { it.copy(status = TransferStatus.QUEUED, error = null) }
        schedule(id)
    }

    fun cancel(id: String) {
        val t = store[id] ?: return
        store.update(id) { it.copy(status = TransferStatus.CANCELED, speed = 0) }
        work.cancelUniqueWork(workName(id))
        cleanup(t)
    }

    /** Entfernt den Eintrag aus der Liste (die heruntergeladene Datei bleibt erhalten). */
    fun remove(id: String) {
        val t = store[id] ?: return
        if (!t.status.finished) cancel(id)
        store.remove(listOf(id))
    }

    fun clearFinished(kind: TransferKind) {
        store.remove(store.items.value.filter { it.kind == kind && it.status.finished }.map { it.id })
    }

    fun pauseAll(kind: TransferKind) =
        store.items.value.filter { it.kind == kind && !it.status.finished && it.status != TransferStatus.PAUSED }
            .forEach { pause(it.id) }

    fun resumeAll(kind: TransferKind) =
        store.items.value.filter { it.kind == kind && (it.status == TransferStatus.PAUSED || it.status == TransferStatus.FAILED) }
            .forEach { resume(it.id) }

    /** Nach einem Neustart: Warteschlange wieder anstoßen (WorkManager kennt sie meist noch). */
    fun restoreQueue() {
        store.items.value.filter { it.status == TransferStatus.QUEUED }.forEach { schedule(it.id, keep = true) }
    }

    /** Neue Netz-Einstellung (nur WLAN) auf die wartenden Übertragungen anwenden. */
    fun reschedulePending() {
        store.items.value.filter { it.status == TransferStatus.QUEUED || it.status == TransferStatus.RUNNING }
            .forEach { schedule(it.id) }
    }

    fun openIntent(t: Transfer): Intent? {
        val uri = t.localUri?.let(Uri::parse) ?: return null
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
        val type = context.contentResolver.getType(uri) ?: t.contentType.ifBlank { "*/*" }
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, type)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun schedule(id: String, keep: Boolean = false) {
        val network = if (settings.current.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
        val request = OneTimeWorkRequestBuilder<TransferWorker>()
            .setInputData(workDataOf(TransferWorker.KEY_ID to id))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
            .addTag(TAG)
            .build()
        work.enqueueUniqueWork(
            workName(id),
            if (keep) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    private fun cleanup(t: Transfer) {
        val uri = t.localUri?.let(Uri::parse) ?: return
        runCatching {
            when (t.kind) {
                // Abgebrochener Download: halbfertige Datei löschen.
                TransferKind.DOWNLOAD -> if (t.status != TransferStatus.DONE) deleteLocal(uri)
                // Upload-Kopie im Cache wegräumen.
                TransferKind.UPLOAD -> if (uri.scheme == "file" && uri.path?.startsWith(context.cacheDir.path) == true) {
                    File(uri.path!!).parentFile?.deleteRecursively()
                }
            }
        }
    }

    private fun deleteLocal(uri: Uri) {
        if (uri.scheme == "file") File(uri.path!!).delete()
        else context.contentResolver.delete(uri, null, null)
    }

    // ---------- Gleichzeitige Übertragungen begrenzen ----------

    private val slotLock = Mutex()
    private val active = MutableStateFlow(mapOf<TransferKind, Int>())

    suspend fun acquireSlot(kind: TransferKind) {
        while (true) {
            active.first { (it[kind] ?: 0) < limit(kind) }
            slotLock.withLock {
                if ((active.value[kind] ?: 0) < limit(kind)) {
                    active.update { it + (kind to (it[kind] ?: 0) + 1) }
                    return
                }
            }
        }
    }

    fun releaseSlot(kind: TransferKind) {
        active.update { it + (kind to ((it[kind] ?: 1) - 1).coerceAtLeast(0)) }
    }

    private fun limit(kind: TransferKind) = when (kind) {
        TransferKind.DOWNLOAD -> settings.current.parallelDownloads
        TransferKind.UPLOAD -> settings.current.parallelUploads
    }

    companion object {
        const val TAG = "transfer"
        fun workName(id: String) = "transfer-$id"

        @Volatile private var instance: TransferManager? = null
        fun get(context: Context): TransferManager =
            instance ?: synchronized(this) {
                instance ?: TransferManager(context.applicationContext).also { instance = it }
            }

        /** Dateiname und Größe (-1 = unbekannt) einer content://- oder file://-Adresse. */
        fun describe(resolver: ContentResolver, uri: Uri): Pair<String, Long> {
            if (uri.scheme == "file") {
                val f = File(uri.path!!)
                return f.name to f.length()
            }
            var name: String? = null
            var size = -1L
            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                    ?.use { c ->
                        if (c.moveToFirst()) {
                            val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val s = c.getColumnIndex(OpenableColumns.SIZE)
                            if (n >= 0 && !c.isNull(n)) name = c.getString(n)
                            if (s >= 0 && !c.isNull(s)) size = c.getLong(s)
                        }
                    }
            }
            if (name == null) {
                name = runCatching {
                    resolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull()
            }
            return (name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "datei") to size
        }
    }
}
