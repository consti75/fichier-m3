package io.github.consti75.fichierm3

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Eine neue Version auf GitHub. [news]: Version → Neuigkeiten, neueste zuerst. */
data class UpdateInfo(
    val version: String,
    val apkUrl: String,
    val size: Long,
    /** SHA-256 der APK laut GitHub, leer = nicht angegeben. */
    val sha256: String = "",
    val news: List<Pair<String, List<String>>> = emptyList(),
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object CheckFailed : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    /** Geladen und geprüft; [needsPermission]: Android muss das Installieren erst erlauben. */
    data class Ready(val info: UpdateInfo, val file: File, val needsPermission: Boolean = false) : UpdateState
    data class DownloadFailed(val info: UpdateInfo) : UpdateState
}

/**
 * Updates direkt in der App: fragt die Releases auf GitHub ab, lädt die APK und startet die
 * Installation von Android. Es gibt keinen eigenen Server. In der Ausgabe für F-Droid ist das
 * abgeschaltet ([BuildConfig.UPDATER]), dort kommen Updates von F-Droid.
 *
 * Funktioniert nur, solange das Repo öffentlich ist: Ein Zugangsschlüssel gehört nicht in die App.
 */
class Updater private constructor(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = context.getSharedPreferences("updater", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    private var job: Job? = null

    /** Beim Öffnen der App, höchstens einmal am Tag; meldet sich nur, wenn es etwas Neues gibt. */
    fun checkOnStart() {
        if (!BuildConfig.UPDATER || !AppSettings.get(context).current.updateCheck || _state.value != UpdateState.Idle) return
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("checked", 0) in 0 until DAY) return
        job = scope.launch {
            val found = runCatching { fetch() }.onFailure { if (it is CancellationException) throw it }.getOrElse { return@launch }
            prefs.edit().putLong("checked", now).apply()
            if (found != null && found.version != prefs.getString("skipped", null) && _state.value == UpdateState.Idle) {
                _state.value = UpdateState.Available(found)
            }
        }
    }

    /** „Nach Updates suchen“ in den Einstellungen: zeigt immer ein Ergebnis. */
    fun checkNow() {
        if (_state.value is UpdateState.Downloading) return
        job?.cancel()
        _state.value = UpdateState.Checking
        job = scope.launch {
            _state.value = try {
                fetch()?.let { UpdateState.Available(it) } ?: UpdateState.UpToDate
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                UpdateState.CheckFailed
            }
        }
    }

    fun download(info: UpdateInfo) {
        job?.cancel()
        _state.value = UpdateState.Downloading(info, 0f)
        job = scope.launch {
            try {
                val file = withContext(Dispatchers.IO) { load(info) }
                _state.value = UpdateState.Ready(info, file)
                install()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.value = UpdateState.DownloadFailed(info)
            }
        }
    }

    /** Installation von Android starten; fehlt die Erlaubnis dafür, zuerst deren Einstellung öffnen. */
    fun install() {
        val s = _state.value as? UpdateState.Ready ?: return
        if (!context.packageManager.canRequestPackageInstalls()) {
            _state.value = s.copy(needsPermission = true)
            start(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            return
        }
        _state.value = s.copy(needsPermission = false)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", s.file)
        start(Intent(Intent.ACTION_VIEW).setDataAndType(uri, APK_TYPE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    /** App wieder im Vordergrund: Wurde die Erlaubnis gerade erteilt, gleich weitermachen. */
    fun onResume() {
        if ((_state.value as? UpdateState.Ready)?.needsPermission == true && context.packageManager.canRequestPackageInstalls()) install()
    }

    fun skip(info: UpdateInfo) {
        prefs.edit().putString("skipped", info.version).apply()
        close()
    }

    fun close() {
        job?.cancel()
        _state.value = UpdateState.Idle
    }

    private fun start(intent: Intent) {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "Fichier-M3")
    }

    private suspend fun fetch(): UpdateInfo? = withContext(Dispatchers.IO) {
        val c = open(RELEASES)
        try {
            c.setRequestProperty("Accept", "application/vnd.github+json")
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val text = c.inputStream.bufferedReader().use { it.readText() }
            findUpdate(text, BuildConfig.VERSION_NAME, german = L.ctx.resources.configuration.locales[0].language == "de")
        } finally {
            c.disconnect()
        }
    }

    private suspend fun load(info: UpdateInfo): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val part = File(dir, "update.part")
        val c = open(info.apkUrl)
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: info.size
            if (total > MAX_SIZE) throw IOException("too large")
            val hash = MessageDigest.getInstance("SHA-256")
            var done = 0L
            var shown = -1
            c.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        done += n
                        if (done > MAX_SIZE) throw IOException("too large")
                        out.write(buf, 0, n)
                        hash.update(buf, 0, n)
                        val percent = if (total > 0) (done * 100 / total).toInt() else 0
                        if (percent != shown) {
                            shown = percent
                            withContext(Dispatchers.Main) {
                                if (_state.value is UpdateState.Downloading) _state.value = UpdateState.Downloading(info, percent / 100f)
                            }
                        }
                    }
                }
            }
            if (info.size > 0 && done != info.size) throw IOException("incomplete")
            if (info.sha256.isNotEmpty() && hash.digest().joinToString("") { "%02x".format(it) } != info.sha256) throw IOException("checksum")
            val file = File(dir, "fichier-m3-${info.version}.apk")
            if (!part.renameTo(file)) throw IOException("rename")
            // Nur diese App installieren (ob der Signaturschlüssel stimmt, prüft Android selbst)
            if (context.packageManager.getPackageArchiveInfo(file.path, 0)?.packageName != context.packageName) {
                file.delete()
                throw IOException("wrong package")
            }
            return file
        } finally {
            part.delete()
            c.disconnect()
        }
    }

    companion object {
        private const val RELEASES = "https://api.github.com/repos/consti75/fichier-m3/releases?per_page=30"
        const val PAGE = "https://github.com/consti75/fichier-m3/releases/latest"
        private const val DOWNLOADS = "https://github.com/consti75/fichier-m3/releases/download/"
        private const val APK_TYPE = "application/vnd.android.package-archive"
        private const val DAY = 86_400_000L
        private const val MAX_SIZE = 200L * 1024 * 1024

        @Volatile private var instance: Updater? = null
        fun get(context: Context): Updater = instance ?: synchronized(this) {
            instance ?: Updater(context.applicationContext).also { instance = it }
        }

        /** „1.10.0“ → [1, 10, 0]; null, wenn es keine Versionsnummer ist. */
        private fun parts(version: String): List<Int>? =
            version.removePrefix("v").split('.').map { it.toIntOrNull() ?: return null }.takeIf { it.isNotEmpty() }

        fun isNewer(a: String, b: String): Boolean {
            val x = parts(a) ?: return false
            val y = parts(b) ?: return false
            for (i in 0 until maxOf(x.size, y.size)) {
                val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
                if (d != 0) return d > 0
            }
            return false
        }

        /** Neueste Version aus der Antwort von GitHub, falls neuer als [installed]. */
        internal fun findUpdate(json: String, installed: String, german: Boolean): UpdateInfo? {
            val a = JSONArray(json)
            val newer = (0 until a.length()).map { a.getJSONObject(it) }
                .filter { !it.optBoolean("draft") && !it.optBoolean("prerelease") && isNewer(it.optString("tag_name"), installed) }
                .sortedWith { x, y -> if (isNewer(x.optString("tag_name"), y.optString("tag_name"))) -1 else 1 }
            val (release, apk) = newer.firstNotNullOfOrNull { r -> apkOf(r)?.let { r to it } } ?: return null
            val news = LinkedHashMap<String, List<String>>()
            newer.forEach { r -> newsOf(r.optString("body"), german).forEach { (v, lines) -> if (isNewer(v, installed)) news.putIfAbsent(v, lines) } }
            return UpdateInfo(
                version = release.optString("tag_name").removePrefix("v"),
                apkUrl = apk.getString("browser_download_url"),
                size = apk.optLong("size"),
                sha256 = apk.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase().orEmpty(),
                news = news.toList(),
            )
        }

        private fun apkOf(release: JSONObject): JSONObject? {
            val assets = release.optJSONArray("assets") ?: return null
            return (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull {
                it.optString("name").endsWith(".apk") && it.optString("browser_download_url").startsWith(DOWNLOADS)
            }
        }

        /** Abschnitte „### What's new in X / Neu in X“ mit Zeilen „- Englisch · Deutsch“ (siehe release_notes.py). */
        private fun newsOf(body: String, german: Boolean): List<Pair<String, List<String>>> {
            val out = ArrayList<Pair<String, MutableList<String>>>()
            var current: MutableList<String>? = null
            for (raw in body.lines()) {
                val line = raw.trim()
                if (line.startsWith("#")) {
                    val version = Regex("""What's new in (\d+(?:\.\d+)*)""").find(line)?.groupValues?.get(1)
                    current = version?.let { v -> mutableListOf<String>().also { out += v to it } }
                } else if (line.startsWith("- ")) {
                    val text = line.drop(2)
                    val both = text.split(" · ", limit = 2)
                    current?.add((if (german && both.size == 2) both[1] else both[0]).replace("**", "").replace("*", ""))
                }
            }
            return out
        }
    }
}
