package io.github.consti75.fichierm3

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.consti75.fichierm3.stats.StatsFile
import io.github.consti75.fichierm3.transfer.TransferKind
import io.github.consti75.fichierm3.transfer.TransferManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ein Ordner im Pfad oben (Brotkrümel). [owner] ist gesetzt bei Freigaben anderer Nutzer. */
data class FolderRef(val id: Long, val name: String, val owner: String? = null)

/** Etwas, das in der Liste ausgewählt werden kann. */
sealed interface Entry {
    val key: String
    val name: String

    data class Folder(val folder: RemoteFolder) : Entry {
        override val key get() = "d:${folder.id}"
        override val name get() = folder.name
    }

    data class File(val file: RemoteFile) : Entry {
        override val key get() = "f:${file.url}"
        override val name get() = file.name
    }
}

data class BrowserState(
    val path: List<FolderRef> = listOf(FolderRef(0, "")),
    val listing: Listing? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val query: String = "",
    val selection: Set<String> = emptySet(),
) {
    val current get() = path.last()
    val inForeignShare get() = current.owner != null
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val session = Session.get(app)
    val settings = AppSettings.get(app)
    val transfers = TransferManager.get(app)

    private val cache = mutableMapOf<Pair<Long, String?>, Listing>()
    private var loadJob: Job? = null

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    val apiState = session.api
    val loggedIn get() = session.api.value != null
    var loginBusy by mutableStateOf(false)
        private set
    var loginError by mutableStateOf<String?>(null)
        private set

    var browser by mutableStateOf(BrowserState())
        private set

    /** Zählt hoch, wenn „Dateien“ nochmal angetippt wird (Suche schließen usw.). */
    var homeTick by mutableIntStateOf(0)
        private set
    var busy by mutableStateOf(false)
        private set

    var account by mutableStateOf<AccountInfo?>(null)
        private set
    var accountError by mutableStateOf<String?>(null)
        private set
    private var accountLoadedAt = 0L

    var remoteUploads by mutableStateOf<List<RemoteUploadRequest>?>(null)
        private set

    /** Vom Teilen-Menü übergebene Dateien, die noch auf ein Ziel warten. */
    var pendingShare by mutableStateOf<List<Uri>>(emptyList())
        private set

    init {
        if (loggedIn) load()
    }

    // ---------- Anmeldung ----------

    fun loginWithKey(key: String) = login { session.loginWithKey(key) }

    fun loginWithQr(token: String) = login { session.loginWithQr(token) }

    private fun login(block: suspend () -> Listing) {
        if (loginBusy) return
        loginBusy = true
        loginError = null
        viewModelScope.launch {
            try {
                val root = block()
                cache.clear()
                cache[0L to null] = root
                browser = BrowserState(listing = root)
                transfers.restoreQueue()
            } catch (e: Exception) {
                loginError = friendly(e)
            } finally {
                loginBusy = false
            }
        }
    }

    /** Demo-Modus (Beispieldaten für Screenshots) an/aus. */
    val demo = session.demo
    var developer by mutableStateOf(session.developer)
        private set

    fun enableDeveloper() {
        session.developer = true
        developer = true
    }

    fun setDemo(on: Boolean) {
        loadJob?.cancel()
        session.setDemo(on)
        cache.clear()
        account = null
        accountError = null
        accountLoadedAt = 0
        remoteUploads = null
        browser = BrowserState()
        if (loggedIn) {
            load()
            loadAccount(force = true)
        }
    }

    fun logout() {
        loadJob?.cancel()
        if (!session.demo.value) TransferKind.entries.forEach { transfers.pauseAll(it) }
        session.logout()
        cache.clear()
        account = null
        remoteUploads = null
        browser = BrowserState()
        if (loggedIn) load() // z. B. nach Ende des Demo-Modus wieder das eigene Konto
    }

    // ---------- Navigation ----------

    fun open(folder: RemoteFolder) {
        val owner = folder.owner ?: browser.current.owner
        browser = browser.copy(path = browser.path + FolderRef(folder.id, folder.name, owner), query = "", selection = emptySet())
        load()
    }

    fun back(): Boolean {
        if (browser.selection.isNotEmpty()) {
            clearSelection()
            return true
        }
        if (browser.path.size <= 1) return false
        browser = browser.copy(path = browser.path.dropLast(1), query = "", selection = emptySet())
        load()
        return true
    }

    /** Zurück ins Startverzeichnis (nochmal auf „Dateien“ getippt). */
    fun goHome() {
        homeTick++
        val atRoot = browser.path.size == 1 && browser.query.isEmpty() && browser.selection.isEmpty()
        browser = browser.copy(path = browser.path.take(1), query = "", selection = emptySet())
        if (!atRoot) load()
    }

    fun goTo(index: Int) {
        if (index >= browser.path.lastIndex) return
        browser = browser.copy(path = browser.path.take(index + 1), query = "", selection = emptySet())
        load()
    }

    fun refresh() = load(force = true)

    fun setQuery(q: String) {
        browser = browser.copy(query = q)
    }

    private fun load(force: Boolean = false) {
        val api = session.api.value ?: return
        val ref = browser.current
        val key = ref.id to ref.owner
        loadJob?.cancel()
        val cached = cache[key]
        if (cached != null && !force) {
            browser = browser.copy(listing = cached, loading = false, error = null)
            return
        }
        browser = browser.copy(listing = cached, loading = true, error = null)
        loadJob = viewModelScope.launch {
            try {
                val listing = api.list(ref.id, ref.owner)
                ensureActive()
                cache[key] = listing
                if (browser.current == ref) browser = browser.copy(listing = listing, loading = false)
            } catch (e: Exception) {
                ensureActive()
                if (browser.current == ref) browser = browser.copy(loading = false, error = friendly(e))
            }
        }
    }

    /** Ordnerinhalt für die Zielauswahl beim Verschieben/Kopieren (nutzt den Cache). */
    suspend fun foldersOf(id: Long): Listing {
        cache[id to null]?.let { return it }
        val listing = session.requireApi().list(id)
        cache[id to null] = listing
        return listing
    }

    // ---------- Auswahl ----------

    fun toggle(entry: Entry) {
        val s = browser.selection
        browser = browser.copy(selection = if (entry.key in s) s - entry.key else s + entry.key)
    }

    fun selectAll(entries: List<Entry>) {
        browser = browser.copy(selection = entries.map { it.key }.toSet())
    }

    fun clearSelection() {
        browser = browser.copy(selection = emptySet())
    }

    fun selectedEntries(): List<Entry> {
        val l = browser.listing ?: return emptyList()
        val sel = browser.selection
        return l.folders.map { Entry.Folder(it) }.filter { it.key in sel } +
            l.files.map { Entry.File(it) }.filter { it.key in sel }
    }

    // ---------- Aktionen ----------

    fun createFolder(name: String) = action(tr(R.string.msg_folder_created, name)) {
        it.createFolder(browser.current.id, name.trim())
        invalidate(browser.current.id)
    }

    fun rename(entry: Entry, newName: String) = action(tr(R.string.msg_renamed, newName)) { api ->
        when (entry) {
            is Entry.Folder -> api.renameFolder(entry.folder.id, browser.current.id, newName.trim())
            is Entry.File -> api.renameFile(entry.file.url, newName.trim())
        }
        invalidate(browser.current.id)
    }

    fun delete(entries: List<Entry>) = action(if (entries.size == 1) tr(R.string.msg_deleted_one, entries[0].name) else tr(R.string.msg_deleted_many, entries.size)) { api ->
        val files = entries.filterIsInstance<Entry.File>().map { it.file.url }
        if (files.isNotEmpty()) api.deleteFiles(files)
        entries.filterIsInstance<Entry.Folder>().forEach {
            api.deleteFolder(it.folder.id)
            cache.keys.removeAll { k -> k.first == it.folder.id }
        }
        invalidate(browser.current.id)
    }

    fun move(entries: List<Entry>, target: FolderRef) = action(tr(R.string.msg_moved, target.name.ifEmpty { tr(R.string.my_files) })) { api ->
        val files = entries.filterIsInstance<Entry.File>().map { it.file.url }
        if (files.isNotEmpty()) api.moveFiles(files, target.id)
        entries.filterIsInstance<Entry.Folder>().forEach { api.moveFolder(it.folder.id, target.id) }
        invalidate(browser.current.id)
        invalidate(target.id)
    }

    fun copy(entries: List<Entry>, target: FolderRef) = action(tr(R.string.msg_copied, target.name.ifEmpty { tr(R.string.my_files) })) { api ->
        val files = entries.filterIsInstance<Entry.File>().map { it.file.url }
        if (files.isNotEmpty()) api.copyFiles(files, target.id)
        invalidate(target.id)
        if (target.id == browser.current.id) invalidate(target.id)
    }

    fun shareFolder(folder: RemoteFolder, onLink: (String) -> Unit) = action(null, reload = false) {
        val link = it.shareFolder(folder.id)
        invalidate(browser.current.id)
        if (link.isBlank()) _messages.send(tr(R.string.msg_folder_shared)) else onLink(link)
    }

    /** Ordner freigeben mit Optionen (öffentlicher Link mit Passwort, Nutzer-Freigaben). */
    fun shareFolderAdvanced(
        folder: RemoteFolder,
        public: Boolean,
        password: String?,
        users: List<UserShare>,
        onLink: (String) -> Unit,
    ) = action(null) {
        val link = it.shareFolder(folder.id, public, password, users)
        invalidate(browser.current.id)
        when {
            public && link.isNotBlank() -> onLink(link)
            public || users.isNotEmpty() -> _messages.send(tr(R.string.msg_share_saved))
            else -> _messages.send(tr(R.string.msg_share_removed))
        }
    }

    /** Passwort für Dateien setzen; leer = entfernen. */
    fun setPassword(files: List<RemoteFile>, password: String) =
        action(tr(if (password.isEmpty()) R.string.msg_password_removed else R.string.msg_password_set)) {
            it.setPassword(files.map { f -> f.url }, password)
            invalidate(browser.current.id)
        }

    fun setDescription(file: RemoteFile, description: String) =
        action(tr(R.string.msg_description_saved), reload = false) {
            it.setDescription(listOf(file.url), description)
        }

    fun fileInfo(file: RemoteFile, onResult: (FileInfo) -> Unit) = action(null, reload = false) {
        onResult(it.fileInfo(file.url))
    }

    fun download(files: List<RemoteFile>) {
        transfers.download(files)
        clearSelection()
        viewModelScope.launch {
            _messages.send(if (files.size == 1) tr(R.string.msg_download_started, files[0].name) else tr(R.string.msg_downloads_started, files.size))
        }
    }

    /**
     * Download-Links für JDownloader sammeln: Dateien direkt, Ordner samt Unterordnern
     * (nacheinander abgefragt, höchstens [JD_MAX_LINKS] Links).
     */
    fun collectLinks(entries: List<Entry>, onLinks: (List<String>) -> Unit) = collectFiles(entries) { files -> onLinks(files.map { it.url }) }

    /** Alle Dateien der Einträge, Ordner samt Unterordnern (nacheinander abgefragt). */
    fun collectFiles(entries: List<Entry>, onFiles: (List<RemoteFile>) -> Unit) = action(null, reload = false) { api ->
        val files = LinkedHashMap<String, RemoteFile>()
        entries.filterIsInstance<Entry.File>().forEach { files[it.file.url] = it.file }
        suspend fun walk(id: Long, owner: String?, depth: Int) {
            if (files.size >= JD_MAX_LINKS || depth > 20) return
            val listing = api.list(id, owner)
            listing.files.forEach { if (files.size < JD_MAX_LINKS) files[it.url] = it }
            listing.folders.forEach { walk(it.id, it.owner ?: owner, depth + 1) }
        }
        entries.filterIsInstance<Entry.Folder>().forEach { walk(it.folder.id, it.folder.owner, 0) }
        if (files.isEmpty()) _messages.send(tr(R.string.msg_jd_no_files)) else onFiles(files.values.toList())
    }

    /** Alle Dateien eines Ordners samt Unterordnern, mit ihrer Ordner-Nummer (für die Statistik). */
    fun collectStatsFiles(folder: RemoteFolder, onFiles: (List<StatsFile>) -> Unit) = action(null, reload = false) { api ->
        val files = ArrayList<StatsFile>()
        suspend fun walk(id: Long, owner: String?, depth: Int) {
            if (files.size >= JD_MAX_LINKS || depth > 20) return
            val listing = api.list(id, owner)
            listing.files.forEach { if (files.size < JD_MAX_LINKS) files += StatsFile(it.url, id, it.name) }
            listing.folders.forEach { walk(it.id, it.owner ?: owner, depth + 1) }
        }
        walk(folder.id, folder.owner, 0)
        if (files.isEmpty()) _messages.send(tr(R.string.msg_jd_no_files)) else onFiles(files)
    }

    /** Video/Audio direkt in einem externen Player abspielen (Streaming-Link mit inline). */
    fun play(file: RemoteFile, onIntent: (Intent) -> Unit) = action(null, reload = false) {
        val token = it.downloadToken(file.url, inline = true)
        val type = when {
            file.isVideo -> file.contentType.takeIf { t -> t.startsWith("video/") } ?: "video/*"
            file.isAudio -> file.contentType.takeIf { t -> t.startsWith("audio/") } ?: "audio/*"
            else -> file.contentType.ifBlank { "*/*" }
        }
        onIntent(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(Uri.parse(token.url), type)
                .putExtra(Intent.EXTRA_TITLE, file.name)
                .putExtra("title", file.name),
        )
    }

    fun upload(uris: List<Uri>, persistable: Boolean, target: FolderRef = browser.current) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            busy = !persistable
            try {
                val prepared = if (persistable) uris else withContext(Dispatchers.IO) { uris.map { transfers.cacheCopy(it) } }
                transfers.upload(prepared, target.id, target.name.ifEmpty { tr(R.string.my_files) })
                _messages.send(if (uris.size == 1) tr(R.string.msg_upload_started) else tr(R.string.msg_uploads_started, uris.size))
                invalidate(target.id)
            } catch (e: Exception) {
                _messages.send(tr(R.string.msg_upload_failed, friendly(e)))
            } finally {
                busy = false
            }
        }
    }

    fun shareIntoApp(uris: List<Uri>) {
        pendingShare = uris
    }

    fun uploadPendingShareHere() {
        val uris = pendingShare
        pendingShare = emptyList()
        upload(uris, persistable = false)
    }

    fun remoteUpload(urls: List<String>) = action(tr(R.string.msg_remote_requested, urls.size), reload = false) {
        it.remoteUpload(urls, browser.current.id)
        remoteUploads = runCatching { it.remoteUploads() }.getOrNull() ?: remoteUploads
    }

    fun loadRemoteUploads() = action(null, reload = false) {
        remoteUploads = it.remoteUploads()
    }

    // ---------- Konto ----------

    /** user/info.cgi ist bei 1fichier streng begrenzt: höchstens alle 5 Minuten abfragen. */
    fun loadAccount(force: Boolean = false) {
        val api = session.api.value ?: return
        if (!force && account != null && System.currentTimeMillis() - accountLoadedAt < 5 * 60_000) return
        if (!force && accountError != null && System.currentTimeMillis() - accountLoadedAt < 60_000) return
        accountLoadedAt = System.currentTimeMillis()
        viewModelScope.launch {
            try {
                account = api.accountInfo()
                accountError = null
            } catch (e: Exception) {
                accountError = friendly(e)
            }
        }
    }

    fun voucher(code: String, apply: Boolean, onResult: (String) -> Unit) = action(null, reload = false) {
        val msg = if (apply) it.useVoucher(code.trim(), account?.email) else it.checkVoucher(code.trim())
        onResult(msg.ifBlank { if (apply) tr(R.string.msg_voucher_used) else tr(R.string.msg_voucher_valid) })
        if (apply) loadAccount(force = true)
    }

    /** CDN-Guthaben für eigene Downloads nutzen (Konto-Einstellung bei 1fichier). */
    fun setUseCdn(enabled: Boolean) = action(null, reload = false) {
        it.setUseCdn(enabled)
        account = account?.copy(useCdn = enabled)
    }

    // ---------- Hilfen ----------

    private fun invalidate(id: Long) {
        cache.keys.removeAll { it.first == id }
    }

    private fun action(success: String?, reload: Boolean = true, block: suspend (FichierApi) -> Unit) {
        val api = session.api.value ?: return
        if (busy) {
            viewModelScope.launch { _messages.send(tr(R.string.msg_wait)) }
            return
        }
        busy = true
        viewModelScope.launch {
            try {
                block(api)
                clearSelection()
                if (success != null) _messages.send(success)
            } catch (e: Exception) {
                _messages.send(friendly(e))
            } finally {
                busy = false
                if (reload) load(force = true)
            }
        }
    }

    private fun friendly(e: Exception): String {
        val msg = e.message.orEmpty()
        return when {
            e is ApiException && msg.contains("flood", true) ->
                tr(R.string.err_flood)
            e is ApiException && e.code == 401 -> tr(R.string.err_unauthorized)
            e is ApiException && e.code == 403 && msg.isBlank() -> tr(R.string.err_forbidden)
            e is java.net.UnknownHostException -> tr(R.string.err_offline)
            e is java.net.SocketTimeoutException -> tr(R.string.err_timeout)
            msg.isNotBlank() -> msg
            else -> e.javaClass.simpleName
        }
    }
}

private const val JD_MAX_LINKS = 5000
