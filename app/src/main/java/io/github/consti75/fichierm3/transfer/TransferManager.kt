package io.github.consti75.fichierm3.transfer

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.annotation.RequiresApi
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import io.github.consti75.fichierm3.AppSettings
import io.github.consti75.fichierm3.RemoteFile
import io.github.consti75.fichierm3.Session
import io.github.consti75.fichierm3.backup.Backup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Eine Datei, die mit Unterordner heruntergeladen wird. */
data class DownloadItem(val file: RemoteFile, val subPath: String = "")

/**
 * Startet, pausiert und verwaltet Downloads und Uploads.
 *
 * Es gibt **eine** Warteschlange ([drain]), die von einem der beiden Träger abgearbeitet wird:
 * - Android 14+, App sichtbar: [TransferJobService] („vom Nutzer gestartete Datenübertragung“),
 *   ohne die 6-Stunden-Grenze normaler Vordergrunddienste.
 * - sonst: [TransferWorker] (WorkManager), z. B. für das automatische Sichern im Hintergrund.
 */
class TransferManager private constructor(private val context: Context) {
    val store = TransferStore.get(context)
    private val settings = AppSettings.get(context)
    private val work by lazy { WorkManager.getInstance(context) }
    private val runner by lazy { TransferRunner(context, this) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // ---------- Einreihen ----------

    fun download(files: List<RemoteFile>) = downloadItems(files.map { DownloadItem(it) })

    /** Reiht Downloads ein und liefert ihre Anzahl (was schon in der Warteschlange steht, wird übersprungen). */
    fun downloadItems(items: List<DownloadItem>, password: String? = null, auto: Boolean = false): Int {
        val busy = store.items.value
            .filter { it.kind == TransferKind.DOWNLOAD && !it.status.finished }
            .mapNotNullTo(HashSet()) { it.fileUrl }
        val sealed = password?.takeIf { it.isNotEmpty() }?.let { Session.get(context).vault.seal(it) }
        val transfers = items.filterNot { it.file.url in busy }.map { (file, path) ->
            Transfer(
                id = UUID.randomUUID().toString(),
                kind = TransferKind.DOWNLOAD,
                name = file.name,
                total = file.size,
                fileUrl = file.url,
                contentType = file.contentType,
                subPath = path,
                auto = auto,
                sealedPassword = sealed,
                checksum = file.checksum,
            )
        }
        store.add(transfers)
        kick()
        return transfers.size
    }

    /** Dieselbe Datei noch einmal von vorn laden (z. B. nach falscher Prüfsumme). */
    fun downloadAgain(t: Transfer) {
        store.add(
            listOf(
                t.copy(
                    id = UUID.randomUUID().toString(), done = 0, status = TransferStatus.QUEUED, error = null, localUri = null,
                    created = System.currentTimeMillis(), speed = 0, stops = 0, check = CheckResult.NONE, auto = false,
                ),
            ),
        )
        kick()
    }

    /**
     * Lädt die gewählten Dateien hoch. Für Dateien, auf die die App nur vorübergehend
     * zugreifen darf (z. B. aus dem Teilen-Menü), wird vorher eine Kopie im Cache angelegt.
     */
    fun upload(uris: List<Uri>, folderId: Long, folderName: String, auto: Boolean = false) {
        val resolver = context.contentResolver
        store.add(
            uris.map { uri ->
                val (name, size) = describe(resolver, uri)
                Transfer(
                    id = UUID.randomUUID().toString(),
                    kind = TransferKind.UPLOAD,
                    name = name,
                    total = size,
                    localUri = uri.toString(),
                    folderId = folderId,
                    folderName = folderName,
                    auto = auto,
                )
            },
        )
        kick()
    }

    /** Macht eine Kopie im App-Cache (für Quellen ohne dauerhafte Leseberechtigung). */
    fun cacheCopy(uri: Uri): Uri {
        val resolver = context.contentResolver
        val (name, _) = describe(resolver, uri)
        val dir = File(context.cacheDir, "uploads/${UUID.randomUUID()}").apply { mkdirs() }
        val target = File(dir, name.replace('/', '_'))
        try {
            resolver.openInputStream(uri)!!.use { input -> target.outputStream().use { input.copyTo(it, 256 * 1024) } }
        } catch (e: Exception) {
            dir.deleteRecursively()
            throw e
        }
        return Uri.fromFile(target)
    }

    // ---------- Steuern ----------

    fun pause(id: String) = pause(setOf(id))

    private fun pause(ids: Set<String>) {
        store.updateAll(ids) { if (it.status.finished) it else it.copy(status = TransferStatus.PAUSED, speed = 0) }
        ids.forEach { stopRunning(it) }
    }

    fun resume(id: String) = resume(setOf(id))

    private fun resume(ids: Set<String>) {
        store.updateAll(ids) {
            if (it.status == TransferStatus.DONE) it else it.copy(status = TransferStatus.QUEUED, error = null, stops = 0)
        }
        kick()
    }

    fun cancel(id: String) = discard(listOf(id), remove = false)

    /** Entfernt den Eintrag aus der Liste (die heruntergeladene Datei bleibt erhalten). */
    fun remove(id: String) = discard(listOf(id), remove = true)

    private fun discard(ids: List<String>, remove: Boolean) {
        val open = ids.mapNotNull { store[it] }
        store.updateAll(ids.toSet()) { if (it.status.finished) it else it.copy(status = TransferStatus.CANCELED, speed = 0) }
        if (remove) store.remove(ids)
        scope.launch {
            open.forEach { t ->
                stopRunning(t.id)
                running[t.id]?.join()
                cleanup(t)
            }
        }
    }

    fun clearFinished(kind: TransferKind) = discard(
        store.items.value.filter { it.kind == kind && it.status.finished }.map { it.id },
        remove = true,
    )

    fun pauseAll(kind: TransferKind) = pause(
        store.items.value.filter { it.kind == kind && !it.status.finished && it.status != TransferStatus.PAUSED }.mapTo(HashSet()) { it.id },
    )

    fun resumeAll(kind: TransferKind) = resume(
        store.items.value.filter { it.kind == kind && (it.status == TransferStatus.PAUSED || it.status == TransferStatus.FAILED) }
            .mapTo(HashSet()) { it.id },
    )

    /** App wird sichtbar: wartende Übertragungen anstoßen (jetzt ist der Weg ohne Zeitgrenze erlaubt). */
    fun onAppVisible() {
        TransferNotifications(context).cancelStuck()
        if (store.items.value.any { it.status == TransferStatus.QUEUED }) kick()
    }

    /** Neue Netz-Einstellung (nur WLAN) auf die wartenden Übertragungen anwenden. */
    fun reschedulePending() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            synchronized(hosts) { hosts -= Host.JOB }
            context.getSystemService(JobScheduler::class.java).cancel(TransferJobService.JOB_ID)
        }
        kick(replace = true)
    }

    fun openIntent(t: Transfer): Intent? {
        val uri = t.localUri?.let(Uri::parse) ?: return null
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
        val type = context.contentResolver.getType(uri) ?: t.contentType.ifBlank { "*/*" }
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, type)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun cleanup(t: Transfer) {
        val uri = t.localUri?.let(Uri::parse) ?: return
        runCatching {
            when (t.kind) {
                // Abgebrochener Download: halbfertige Datei löschen.
                TransferKind.DOWNLOAD -> if (t.status != TransferStatus.DONE) deleteLocal(uri)
                TransferKind.UPLOAD -> releaseSource(t)
            }
        }
    }

    /**
     * Quelle eines Uploads wird nicht mehr gebraucht: Cache-Kopie löschen bzw. die gemerkte
     * Leseberechtigung zurückgeben. Android behält nur 512 davon und verwirft sonst still die
     * ältesten, darunter irgendwann die Ordner für das automatische Sichern.
     */
    internal fun releaseSource(t: Transfer) {
        val uri = t.localUri?.let(Uri::parse) ?: return
        if (uri.scheme == "file") {
            if (uri.path?.startsWith(context.cacheDir.path) == true) File(uri.path!!).parentFile?.deleteRecursively()
            return
        }
        val stillNeeded = store.items.value.any { it.id != t.id && it.localUri == t.localUri && needsSource(it) }
        if (!stillNeeded) {
            runCatching { context.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
    }

    private fun needsSource(t: Transfer) =
        t.kind == TransferKind.UPLOAD && t.status != TransferStatus.DONE && t.status != TransferStatus.CANCELED

    /** Beim App-Start: Berechtigungen und Cache-Kopien früherer Uploads aufräumen. */
    fun tidyUp() {
        scope.launch {
            // Bis 1.5 gab es einen Hintergrund-Auftrag pro Datei.
            runCatching { work.cancelAllWorkByTag("transfer") }
            val needed = store.items.value.filter(::needsSource).mapNotNullTo(HashSet()) { it.localUri }
            val resolver = context.contentResolver
            resolver.persistedUriPermissions
                .filter { !DocumentsContract.isTreeUri(it.uri) && it.uri.toString() !in needed }
                .forEach { p -> runCatching { resolver.releasePersistableUriPermission(p.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
            // Nur alte Kopien: eine gerade entstehende steht noch nicht in der Liste.
            val limit = System.currentTimeMillis() - 24 * 60 * 60_000L
            File(context.cacheDir, "uploads").listFiles()?.forEach { dir ->
                if (dir.lastModified() < limit && needed.none { dir.name in it }) dir.deleteRecursively()
            }
        }
    }

    private fun deleteLocal(uri: Uri) {
        if (uri.scheme == "file") File(uri.path!!).delete()
        else context.contentResolver.delete(uri, null, null)
    }

    // ---------- Warteschlange ----------

    internal enum class Host { JOB, WORKER }

    private val running = ConcurrentHashMap<String, Job>()

    /** Offene Verbindungen, damit Pausieren sofort wirkt und nicht erst nach der Zeitgrenze. */
    private val connections = ConcurrentHashMap<String, () -> Unit>()

    /** Zählt bei jeder Änderung hoch, die eine wartende Übertragung starten lassen könnte. */
    private val wake = MutableStateFlow(0)
    private val hosts = HashSet<Host>()
    private val claimLock = Any()

    internal fun onConnected(id: String, close: () -> Unit) { connections[id] = close }
    internal fun onDisconnected(id: String) { connections.remove(id) }

    private fun stopRunning(id: String) {
        val job = running[id] ?: return
        job.cancel()
        // Netzwerk-Aufruf, also nicht im Haupt-Thread
        connections[id]?.let { close -> scope.launch { runCatching(close) } }
    }

    /**
     * Arbeitet die Warteschlange ab, bis nichts mehr zu tun ist.
     * [longRunning] = false: Das System gibt uns nur wenige Minuten. Uploads, die daran schon zweimal
     * gescheitert sind (1fichier kann Uploads nicht fortsetzen), warten dann, bis die App offen ist.
     */
    internal suspend fun drain(longRunning: Boolean) = coroutineScope {
        while (true) {
            val seen = wake.value
            var started = true
            while (started) {
                started = synchronized(claimLock) {
                    val next = nextClaimable(longRunning) ?: return@synchronized false
                    val job = launch(Dispatchers.IO, start = CoroutineStart.LAZY) { runner.run(next.id) }
                    running[next.id] = job
                    // Nicht per try/finally: Ein vor dem Start abgebrochener Job führt seinen Inhalt nie aus.
                    job.invokeOnCompletion {
                        running.remove(next.id)
                        wake.update { n -> n + 1 }
                    }
                    job.start()
                    true
                }
            }
            val waiting = synchronized(claimLock) {
                running.isNotEmpty()
            }
            if (!waiting) break
            wake.first { it != seen }
        }
    }

    internal fun online(): Boolean = context.getSystemService(ConnectivityManager::class.java).activeNetwork != null

    private fun nextClaimable(longRunning: Boolean): Transfer? {
        if (!online()) return null
        val items = store.items.value
        val active = items.filter { running.containsKey(it.id) }.groupingBy { it.kind }.eachCount()
        val metered by lazy { isMetered() }
        val backupWifi = Backup.get(context).config.value.wifiOnly
        return items.filter { t ->
            t.status == TransferStatus.QUEUED && !running.containsKey(t.id) &&
                (active[t.kind] ?: 0) < limit(t.kind) &&
                (longRunning || t.kind != TransferKind.UPLOAD || t.stops < 2) &&
                !((settings.current.wifiOnly || t.auto && backupWifi) && metered)
        }
            // Zuerst, was der Nutzer selbst angetippt hat; beim Sichern kleine Dateien zuerst.
            .minWithOrNull(compareBy<Transfer> { it.auto }.thenBy { if (it.auto) it.total else 0L }.thenBy { it.created })
    }

    /** Warten Uploads nur noch darauf, dass die App geöffnet wird? */
    internal fun stuckInBackground(): Int =
        store.items.value.count { it.status == TransferStatus.QUEUED && it.kind == TransferKind.UPLOAD && it.stops >= 2 }

    private fun isMetered(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        return cm.isActiveNetworkMetered
    }

    private fun limit(kind: TransferKind) = when (kind) {
        TransferKind.DOWNLOAD -> settings.current.parallelDownloads
        TransferKind.UPLOAD -> settings.current.parallelUploads
    }

    // ---------- Träger (Job/Worker) ----------

    internal fun hostStarted(host: Host) = synchronized(hosts) { hosts += host }

    /** true = der Träger darf sich beenden; false = inzwischen kam etwas dazu, weiter abarbeiten. */
    internal fun hostMayStop(host: Host, longRunning: Boolean): Boolean = synchronized(hosts) {
        val more = synchronized(claimLock) { nextClaimable(longRunning) != null }
        if (!more) hosts -= host
        !more
    }

    /** Was noch auf Netz oder WLAN wartet, übernimmt ein Worker mit genau dieser Bedingung. */
    internal fun scheduleLeftovers() {
        val left = store.items.value.filter { it.status == TransferStatus.QUEUED && it.stops < 2 }
        if (left.isNotEmpty()) {
            scheduleWorker(ExistingWorkPolicy.APPEND_OR_REPLACE, unmetered = settings.current.wifiOnly || left.all(::waitsForWifi))
        }
    }

    internal fun hostStopped(host: Host) = synchronized(hosts) { hosts -= host }

    internal fun hasQueued() = store.items.value.any { it.status == TransferStatus.QUEUED || it.status == TransferStatus.RUNNING }

    /** Es gibt etwas zu tun: laufenden Träger aufwecken oder einen starten. */
    fun kick(replace: Boolean = false) {
        wake.update { it + 1 }
        if (!hasQueued()) return
        synchronized(hosts) {
            if (!replace && hosts.isNotEmpty()) {
                // Ein laufender Hintergrund-Worker wird durch den Job ohne Zeitgrenze ergänzt, sobald das geht.
                if (Host.JOB in hosts || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && scheduleUserJob()) return
            if (Host.WORKER !in hosts || replace) {
                val queued = store.items.value.filter { it.status == TransferStatus.QUEUED }
                scheduleWorker(ExistingWorkPolicy.REPLACE, unmetered = settings.current.wifiOnly || queued.all(::waitsForWifi))
            }
        }
    }

    /** Geht nur, solange die App sichtbar ist; sonst false. */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun scheduleUserJob(): Boolean = runCatching {
        if (store.items.value.filter { it.status == TransferStatus.QUEUED }.all(::waitsForWifi) && isMetered()) return false
        val network = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            .apply { if (settings.current.wifiOnly) addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) }
            .build()
        val open = store.items.value.filter { !it.status.finished && it.status != TransferStatus.PAUSED }
        fun bytes(kind: TransferKind) = open.filter { it.kind == kind }.sumOf { (it.total - it.done).coerceAtLeast(0) }
        val job = JobInfo.Builder(TransferJobService.JOB_ID, ComponentName(context, TransferJobService::class.java))
            .setUserInitiated(true)
            .setRequiredNetwork(network)
            .setEstimatedNetworkBytes(bytes(TransferKind.DOWNLOAD), bytes(TransferKind.UPLOAD))
            .build()
        context.getSystemService(JobScheduler::class.java).schedule(job) == JobScheduler.RESULT_SUCCESS
    }.getOrDefault(false)

    private fun waitsForWifi(t: Transfer) = t.auto && Backup.get(context).config.value.wifiOnly

    private fun scheduleWorker(policy: ExistingWorkPolicy, unmetered: Boolean) {
        val request = OneTimeWorkRequestBuilder<TransferWorker>()
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(if (unmetered) NetworkType.UNMETERED else NetworkType.CONNECTED).build(),
            )
            .addTag(TAG)
            .build()
        work.enqueueUniqueWork(TAG, policy, request)
    }

    /** Fortschritt aller laufenden Übertragungen, einmal pro Sekunde (für die Benachrichtigung). */
    internal suspend fun whileRunning(tick: (List<Transfer>) -> Unit) {
        while (true) {
            tick(store.items.value.filter { it.status == TransferStatus.RUNNING })
            delay(1000)
        }
    }

    companion object {
        private const val TAG = "transfer-queue"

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
