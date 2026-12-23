package io.github.consti75.fichierm3

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.consti75.fichierm3.player.PlayerHub
import io.github.consti75.fichierm3.reader.ReaderState
import io.github.consti75.fichierm3.reader.readKind
import io.github.consti75.fichierm3.transfer.FolderSync
import io.github.consti75.fichierm3.player.VideoActivity
import io.github.consti75.fichierm3.player.tracksOf
import io.github.consti75.fichierm3.ui.sortedNaturally
import io.github.consti75.fichierm3.stats.StatsFile
import io.github.consti75.fichierm3.transfer.TransferKind
import io.github.consti75.fichierm3.transfer.Transfer
import io.github.consti75.fichierm3.transfer.TransferManager
import io.github.consti75.fichierm3.transfer.remoteFile
import io.github.consti75.fichierm3.transfer.DownloadItem
import kotlinx.coroutines.CancellationException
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
    /** Suche im ganzen Konto statt nur in diesem Ordner. */
    val everywhere: Boolean = false,
    /** Statt eines Ordners die Favoriten und farbig markierten Einträge zeigen. */
    val marked: Boolean = false,
) {
    val current get() = path.last()
    val inForeignShare get() = current.owner != null
}

/** Längere Aufgabe (Ordner einlesen, Dateien vorbereiten), die andere Aktionen nicht blockiert. */
data class TaskState(val label: String, val count: Int = 0)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val session = Session.get(app)
    val settings = AppSettings.get(app)
    val transfers = TransferManager.get(app)

    private val listings = ListingStore.get(app)
    val index = AccountIndex.get(app)
    val marks = Marks.get(app)
    private var loadJob: Job? = null

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    val apiState = session.api
    val loggedIn get() = session.api.value != null
    var loginBusy by mutableStateOf(false)
        private set
    var loginError by mutableStateOf<String?>(null)
        private set

    var browser by mutableStateOf(startState())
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

    /** Laufende längere Aufgabe (Fortschritt mit Abbrechen-Knopf). */
    var task by mutableStateOf<TaskState?>(null)
        private set
    private var taskJob: Job? = null

    init {
        if (loggedIn) load()
        if (loggedIn && StorageWidget.wantsUpdate(app)) loadAccount()
        // Änderungen am offenen Ordner (eigene Aktionen, fertige Uploads) sofort anzeigen.
        viewModelScope.launch {
            listings.changes.collect { key ->
                val ref = browser.current
                if (key != listings.key(ref.id, ref.owner)) return@collect
                val entry = listings.peek(ref.id, ref.owner) ?: return@collect
                browser = browser.copy(listing = entry.listing)
                if (entry.fetchedAt == 0L) load()
            }
        }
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
                listings.put(root, null)
                browser = BrowserState(listing = root)
                transfers.onAppVisible()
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
        cancelTask()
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
        cancelTask()
        account = null
        remoteUploads = null
        browser = BrowserState()
        if (loggedIn) load() // z. B. nach Ende des Demo-Modus wieder das eigene Konto
    }

    // ---------- Navigation ----------

    /** Eigener Startordner bzw. Favoriten, wenn so eingestellt. */
    private fun startState(): BrowserState {
        if (session.demo.value) return BrowserState()
        val s = settings.current
        return BrowserState(path = startPath(s.startFolder), marked = s.startPage == StartPage.FAVORITES)
    }

    private fun startPath(json: String): List<FolderRef> {
        val root = listOf(FolderRef(0, ""))
        if (json.isEmpty()) return root
        return runCatching {
            val a = org.json.JSONArray(json)
            root + (0 until a.length()).map { a.getJSONObject(it) }
                .map { FolderRef(it.getLong("id"), it.getString("name"), it.optString("owner").ifEmpty { null }) }
        }.getOrDefault(root)
    }

    val startFolder get() = startPath(settings.current.startFolder).last().takeIf { it.id != 0L }

    /** [folder] beim Öffnen der App zeigen; null = wieder „Meine Dateien“. */
    fun setStartFolder(folder: RemoteFolder?) {
        val json = if (folder == null) "" else {
            val path = (if (browser.marked) emptyList() else browser.path.drop(1)) +
                FolderRef(folder.id, folder.name, folder.owner ?: browser.current.owner)
            org.json.JSONArray().also { a -> path.forEach { a.put(org.json.JSONObject().put("id", it.id).put("name", it.name).put("owner", it.owner)) } }.toString()
        }
        settings.update { it.copy(startFolder = json, startPage = if (folder != null) StartPage.FILES else it.startPage) }
        viewModelScope.launch { _messages.send(if (folder == null) tr(R.string.start_folder_off) else tr(R.string.start_folder_on, folder.name)) }
    }

    // ---------- Favoriten und Farben ----------

    fun showMarked(on: Boolean) {
        browser = browser.copy(marked = on, everywhere = false, query = "", selection = emptySet())
    }

    /** Eintrag so merken, dass er auch ohne seinen Ordner geöffnet werden kann. */
    private fun markable(entry: Entry) =
        if (entry is Entry.Folder && !browser.marked) Entry.Folder(entry.folder.copy(owner = entry.folder.owner ?: browser.current.owner)) else entry

    private val markOwner get() = if (browser.marked) null else browser.current.owner
    fun toggleFavorite(entry: Entry) = marks.toggleFavorite(markable(entry), markOwner)
    fun setColor(entry: Entry, color: Int) = marks.setColor(markable(entry), color, markOwner)

    /** Suche von außen geöffnet (Widget, Schnellzugriff). */
    var searchWanted by mutableStateOf(false)

    fun open(folder: RemoteFolder) {
        if (browser.marked) {
            browser = BrowserState(path = listOf(FolderRef(0, ""), FolderRef(folder.id, folder.name, folder.owner)))
            return load()
        }
        val owner = folder.owner ?: browser.current.owner
        browser = browser.copy(path = browser.path + FolderRef(folder.id, folder.name, owner), query = "", selection = emptySet(), everywhere = false, marked = false)
        load()
    }

    fun back(): Boolean {
        if (browser.selection.isNotEmpty()) {
            clearSelection()
            return true
        }
        if (browser.marked) {
            showMarked(false)
            return true
        }
        if (browser.path.size <= 1) return false
        browser = browser.copy(path = browser.path.dropLast(1), query = "", selection = emptySet(), everywhere = false, marked = false)
        load()
        return true
    }

    /** Zurück ins Startverzeichnis (nochmal auf „Dateien“ getippt). */
    fun goHome() {
        homeTick++
        val atRoot = !browser.marked && browser.path.size == 1 && browser.query.isEmpty() && browser.selection.isEmpty()
        browser = browser.copy(path = browser.path.take(1), query = "", selection = emptySet(), everywhere = false, marked = false)
        if (!atRoot) load()
    }

    fun goTo(index: Int) {
        if (index >= browser.path.lastIndex) return
        browser = browser.copy(path = browser.path.take(index + 1), query = "", selection = emptySet(), everywhere = false, marked = false)
        load()
    }

    fun refresh() = load(force = true)

    fun setQuery(q: String) {
        browser = browser.copy(query = q)
    }

    private fun load(force: Boolean = false) {
        val api = session.api.value ?: return
        val ref = browser.current
        loadJob?.cancel()
        val known = listings.peek(ref.id, ref.owner)
        if (known != null && !force && known.age < FRESH_MS) {
            browser = browser.copy(listing = known.listing, loading = false, error = null)
            return
        }
        browser = browser.copy(listing = known?.listing, loading = force || known == null, error = null)
        loadJob = viewModelScope.launch {
            try {
                // Letzter Stand vom Gerät: sofort zeigen, dann im Hintergrund auffrischen.
                if (known == null) {
                    listings.get(ref.id, ref.owner)?.let {
                        if (browser.current == ref) browser = browser.copy(listing = it.listing, loading = force)
                    }
                }
                val listing = api.list(ref.id, ref.owner)
                ensureActive()
                listings.put(listing, ref.owner)
                if (browser.current == ref) browser = browser.copy(listing = listing, loading = false)
            } catch (e: Exception) {
                ensureActive()
                if (browser.current == ref) browser = browser.copy(loading = false, error = friendly(e))
            }
        }
    }

    /** Ordnerinhalt für die Zielauswahl beim Verschieben/Kopieren (nutzt den Speicher). */
    suspend fun foldersOf(id: Long): Listing = listingOf(session.requireApi(), id, null)

    /** Ordnerinhalt; was in den letzten Minuten geladen wurde, wird nicht noch einmal abgefragt. */
    private suspend fun listingOf(api: FichierApi, id: Long, owner: String?): Listing {
        listings.peek(id, owner)?.takeIf { it.age < WALK_FRESH_MS }?.let { return it.listing }
        return api.list(id, owner).also { listings.put(it, owner) }
    }

    /** Ordner samt Unterordnern der Reihe nach durchgehen. [visit] liefert false, um aufzuhören. */
    private suspend fun walk(
        api: FichierApi,
        id: Long,
        owner: String?,
        path: String = "",
        depth: Int = 0,
        visit: suspend (Listing, String) -> Boolean,
    ): Boolean {
        if (depth > 20) return true
        val listing = listingOf(api, id, owner)
        if (!visit(listing, path)) return false
        for (f in listing.folders) {
            val sub = if (path.isEmpty()) f.name.replace('/', '_') else path + "/" + f.name.replace('/', '_')
            if (!walk(api, f.id, f.owner ?: owner, sub, depth + 1, visit)) return false
        }
        return true
    }

    /** Längere Aufgabe starten; eine laufende wird ersetzt. Blockiert andere Aktionen nicht. */
    private fun startTask(label: String, block: suspend (FichierApi) -> Unit) {
        val api = session.api.value ?: return
        taskJob?.cancel()
        task = TaskState(label)
        taskJob = viewModelScope.launch {
            val me = coroutineContext[Job]
            try {
                block(api)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.send(friendly(e))
            } finally {
                if (taskJob === me) task = null
            }
        }
    }

    private fun progress(count: Int) {
        task = task?.copy(count = count)
    }

    fun cancelTask() {
        taskJob?.cancel()
        taskJob = null
        task = null
    }

    // ---------- Suche im ganzen Konto ----------

    fun closeSearch() {
        browser = browser.copy(query = "", selection = emptySet(), everywhere = false)
    }

    fun setEverywhere(on: Boolean) {
        browser = browser.copy(everywhere = on, selection = emptySet())
        if (on) refreshIndex()
    }

    fun refreshIndex(force: Boolean = false) {
        viewModelScope.launch { index.ensure(force) }
    }

    /** Ordner einer gefundenen Datei öffnen. */
    fun openFolderOf(file: RemoteFile, onOpened: () -> Unit = {}) = read { api ->
        val info = api.fileInfo(file.url)
        val id = info.folderId ?: return@read _messages.send(tr(R.string.msg_folder_unknown))
        val name = info.path.trim('/').substringAfterLast('/')
        val root = FolderRef(0, "")
        browser = browser.copy(
            path = if (id == 0L) listOf(root) else listOf(root, FolderRef(id, name.ifEmpty { "…" })),
            query = "", selection = emptySet(), everywhere = false, marked = false,
        )
        load()
        onOpened()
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
        val sel = browser.selection
        if (sel.isEmpty()) return emptyList()
        if (browser.everywhere) return index.state.value.files.orEmpty().map { Entry.File(it) }.filter { it.key in sel }
        if (browser.marked) return marks.state.value.filterKeys { it in sel }.values.map { it.entry }
        val l = browser.listing ?: return emptyList()
        return l.folders.map { Entry.Folder(it) }.filter { it.key in sel } +
            l.files.map { Entry.File(it) }.filter { it.key in sel }
    }

    // ---------- Aktionen ----------
    // Nach einer Änderung wird die gemerkte Liste angepasst statt der Ordner neu geladen.

    fun createFolder(name: String) {
        val parent = browser.current.id
        action(tr(R.string.msg_folder_created, name.trim())) { api ->
            val id = api.createFolder(parent, name.trim())
            if (id == null) {
                listings.markStale(parent)
            } else {
                val now = java.time.LocalDateTime.now(java.time.ZoneId.of("Europe/Paris")).toString().take(19).replace('T', ' ')
                listings.patch(parent) { it.copy(folders = it.folders + RemoteFolder(id, name.trim(), created = now)) }
            }
        }
    }

    fun rename(entry: Entry, newName: String) {
        val parent = browser.current.id
        val name = newName.trim()
        action(tr(R.string.msg_renamed, name)) { api ->
            when (entry) {
                is Entry.Folder -> {
                    api.renameFolder(entry.folder.id, parent, name)
                    listings.changeFolder(entry.folder.id) { it.copy(name = name) }
                    marks.update(entry.key) { Entry.Folder((it as Entry.Folder).folder.copy(name = name)) }
                }
                is Entry.File -> {
                    api.renameFile(entry.file.url, name)
                    changeFiles(setOf(entry.file.url)) { it.copy(name = name) }
                }
            }
        }
    }

    private fun changeFiles(urls: Set<String>, change: (RemoteFile) -> RemoteFile) {
        listings.changeFiles(urls, change)
        index.changeFiles(urls, change)
        urls.forEach { marks.update("f:$it") { e -> if (e is Entry.File) Entry.File(change(e.file)) else e } }
    }

    fun delete(entries: List<Entry>, onDone: () -> Unit = {}) = action(if (entries.size == 1) tr(R.string.msg_deleted_one, entries[0].name) else tr(R.string.msg_deleted_many, entries.size)) { api ->
        // Höchstens 100 Dateien pro Anfrage
        entries.filterIsInstance<Entry.File>().map { it.file.url }.chunked(100).forEach { urls ->
            api.deleteFiles(urls)
            listings.removeFiles(urls.toSet())
            index.remove(urls.toSet())
            marks.remove(urls.map { "f:$it" })
        }
        entries.filterIsInstance<Entry.Folder>().forEach {
            api.deleteFolder(it.folder.id)
            listings.removeFolder(it.folder.id)
            marks.remove(listOf(it.key))
        }
        onDone()
    }

    fun move(entries: List<Entry>, target: FolderRef) = action(tr(R.string.msg_moved, target.name.ifEmpty { tr(R.string.my_files) })) { api ->
        val files = entries.filterIsInstance<Entry.File>().map { it.file }
        files.chunked(100).forEach { part ->
            api.moveFiles(part.map { it.url }, target.id)
            val urls = part.mapTo(HashSet()) { it.url }
            listings.removeFiles(urls)
            listings.patch(target.id) { it.copy(files = it.files.filterNot { f -> f.url in urls } + part) }
        }
        entries.filterIsInstance<Entry.Folder>().forEach { e ->
            api.moveFolder(e.folder.id, target.id)
            val kept = listings.peek(e.folder.id, null)?.listing
            listings.removeFolder(e.folder.id)
            if (kept != null) listings.put(kept, null)
            listings.patch(target.id) { it.copy(folders = it.folders.filterNot { f -> f.id == e.folder.id } + e.folder) }
        }
    }

    fun copy(entries: List<Entry>, target: FolderRef) = action(tr(R.string.msg_copied, target.name.ifEmpty { tr(R.string.my_files) })) { api ->
        entries.filterIsInstance<Entry.File>().map { it.file.url }.chunked(100).forEach { api.copyFiles(it, target.id) }
        // Kopien haben neue Links, die nur 1fichier kennt.
        listings.markStale(target.id)
    }

    fun shareFolder(folder: RemoteFolder, onLink: (String) -> Unit) = action(null) {
        val link = it.shareFolder(folder.id)
        listings.changeFolder(folder.id) { f -> f.copy(shared = true) }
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
        if (public || users.isNotEmpty()) {
            listings.changeFolder(folder.id) { f -> f.copy(shared = true, hasPassword = public && !password.isNullOrEmpty()) }
        } else {
            // Nutzer-Freigaben können weiter bestehen: Server fragen.
            listings.markStale(browser.current.id, browser.current.owner)
        }
        when {
            public && link.isNotBlank() -> onLink(link)
            public || users.isNotEmpty() -> _messages.send(tr(R.string.msg_share_saved))
            else -> _messages.send(tr(R.string.msg_share_removed))
        }
    }

    // ---------- Zugriff, Virenprüfung, Abgleich ----------

    fun setAccess(files: List<RemoteFile>, rules: AccessRules) =
        action(tr(if (rules.isEmpty) R.string.msg_access_removed else R.string.msg_access_saved)) {
            it.setAccess(files.map { f -> f.url }, rules)
        }

    /** Virenprüfung bei 1fichier. Bei einem Treffer löscht 1fichier die Datei selbst. */
    fun scan(file: RemoteFile) = startTask(tr(R.string.scan_running)) { api ->
        try {
            api.scan(file.url)
            _messages.send(tr(R.string.scan_clean, file.name))
        } catch (e: ApiException) {
            _messages.send(friendly(e))
            // Vielleicht wurde die Datei gelöscht: Ordner neu lesen.
            val ref = browser.current
            listings.markStale(ref.id, ref.owner)
        }
    }

    fun startSync(folder: RemoteFolder, existing: Boolean) = startTask(tr(R.string.task_reading_folders)) { api ->
        FolderSync.get(getApplication()).add(api, folder.copy(owner = folder.owner ?: browser.current.owner), existing)
        _messages.send(tr(R.string.msg_sync_on, folder.name))
    }

    fun stopSync(id: Long) {
        viewModelScope.launch { FolderSync.get(getApplication()).remove(id) }
    }

    // ---------- Fremde Links ----------

    /** Text der Link-Seite; null = geschlossen. */
    var linksText by mutableStateOf<String?>(null)
        private set
    var linkItems by mutableStateOf<List<LinkItem>>(emptyList())
        private set

    fun openLinks(text: String = "") {
        linkItems = emptyList()
        linksText = text
    }

    fun closeLinks() {
        if (task != null) cancelTask()
        linksText = null
        linkItems = emptyList()
    }

    /** Links nacheinander prüfen; öffentliche Ordner werden durch ihre Dateien ersetzt. */
    fun checkLinks(links: List<LinkRef>, password: String?) {
        linkItems = links.filter { it.folderId == null }.map { LinkItem(it.url) }
        startTask(tr(R.string.links_checking)) { api ->
            for (l in links.filter { it.folderId != null }) {
                val files = try {
                    api.publicFolder(l.folderId!!, password).map { LinkItem(it.url, it.name, it.size, ok = true) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    listOf(LinkItem(l.url, ok = false, error = friendly(e)))
                }
                linkItems = (linkItems + files).distinctBy { it.url }
            }
            for ((i, l) in linkItems.withIndex()) {
                if (l.ok != null) continue
                val checked = try {
                    val info = api.fileInfo(l.url, password)
                    l.copy(name = info.name, size = info.size, checksum = info.checksum, ok = true, error = null)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Bei einer Sperre sofort aufhören, sonst dauert sie länger.
                    if (e.message.orEmpty().contains("flood", true)) throw e
                    l.copy(ok = false, error = friendly(e))
                }
                linkItems = linkItems.map { if (it.url == l.url) checked else it }
                progress(i + 1)
            }
        }
    }

    fun downloadLinks(items: List<LinkItem>, password: String) {
        val n = transfers.downloadItems(items.map { DownloadItem(it.file) }, password)
        viewModelScope.launch { _messages.send(if (n == 0) tr(R.string.msg_already_queued) else tr(R.string.msg_downloads_started, n)) }
    }

    fun copyLinks(items: List<LinkItem>, password: String, target: FolderRef) =
        action(tr(R.string.msg_copied, target.name.ifEmpty { tr(R.string.my_files) })) { api ->
            api.copyFiles(items.map { it.url }, target.id, password)
            listings.markStale(target.id, target.owner)
        }

    /** Passwort für Dateien setzen; leer = entfernen. */
    fun setPassword(files: List<RemoteFile>, password: String) =
        action(tr(if (password.isEmpty()) R.string.msg_password_removed else R.string.msg_password_set)) {
            it.setPassword(files.map { f -> f.url }, password)
            changeFiles(files.mapTo(HashSet()) { f -> f.url }) { f -> f.copy(hasPassword = password.isNotEmpty()) }
        }

    fun setDescription(file: RemoteFile, description: String) =
        action(tr(R.string.msg_description_saved)) {
            it.setDescription(listOf(file.url), description)
        }

    fun fileInfo(file: RemoteFile, onResult: (FileInfo) -> Unit) = read {
        onResult(it.fileInfo(file.url))
    }

    /** Dateien und ganze Ordner (mit ihrer Unterordner-Struktur) herunterladen. */
    fun download(entries: List<Entry>) {
        clearSelection()
        val files = entries.filterIsInstance<Entry.File>().map { DownloadItem(it.file) }
        val folders = entries.filterIsInstance<Entry.Folder>().map { it.folder }
        if (folders.isEmpty()) return startDownloads(files)
        val owner = browser.current.owner
        startTask(tr(R.string.task_reading_folders)) { api ->
            val items = files.toMutableList()
            folders.forEach { folder ->
                walk(api, folder.id, folder.owner ?: owner, folder.name.replace('/', '_')) { listing, path ->
                    listing.files.mapTo(items) { DownloadItem(it, path) }
                    progress(items.size)
                    items.size < MAX_FILES
                }
            }
            startDownloads(items.take(MAX_FILES))
        }
    }

    fun downloadFiles(files: List<RemoteFile>) = download(files.map { Entry.File(it) })

    private fun startDownloads(items: List<DownloadItem>) {
        val n = transfers.downloadItems(items)
        viewModelScope.launch {
            _messages.send(
                when {
                    items.isEmpty() -> tr(R.string.msg_jd_no_files)
                    n == 0 -> tr(R.string.msg_already_queued)
                    n == 1 -> tr(R.string.msg_download_started, items[0].file.name)
                    else -> tr(R.string.msg_downloads_started, n)
                },
            )
        }
    }

    /**
     * Download-Links für JDownloader sammeln: Dateien direkt, Ordner samt Unterordnern
     * (nacheinander abgefragt, höchstens [MAX_FILES] Links).
     */
    fun collectLinks(entries: List<Entry>, onLinks: (List<String>) -> Unit) = collectFiles(entries) { files -> onLinks(files.map { it.url }) }

    /** Alle Dateien der Einträge, Ordner samt Unterordnern (nacheinander abgefragt). */
    fun collectFiles(entries: List<Entry>, onFiles: (List<RemoteFile>) -> Unit) {
        val owner = browser.current.owner
        val direct = entries.filterIsInstance<Entry.File>().map { it.file }
        val folders = entries.filterIsInstance<Entry.Folder>().map { it.folder }
        clearSelection()
        if (folders.isEmpty()) return onFiles(direct)
        startTask(tr(R.string.task_reading_folders)) { api ->
            val files = LinkedHashMap<String, RemoteFile>()
            direct.forEach { files[it.url] = it }
            folders.forEach { folder ->
                walk(api, folder.id, folder.owner ?: owner) { listing, _ ->
                    listing.files.forEach { if (files.size < MAX_FILES) files[it.url] = it }
                    progress(files.size)
                    files.size < MAX_FILES
                }
            }
            if (files.isEmpty()) _messages.send(tr(R.string.msg_jd_no_files)) else onFiles(files.values.toList())
        }
    }

    /** Alle Dateien eines Ordners samt Unterordnern, mit ihrer Ordner-Nummer (für die Statistik). */
    fun collectStatsFiles(folder: RemoteFolder, onFiles: (List<StatsFile>) -> Unit) = startTask(tr(R.string.task_reading_folders)) { api ->
        val files = ArrayList<StatsFile>()
        walk(api, folder.id, folder.owner) { listing, _ ->
            listing.files.forEach { if (files.size < MAX_FILES) files += StatsFile(it.url, listing.id, it.name) }
            progress(files.size)
            files.size < MAX_FILES
        }
        if (files.isEmpty()) _messages.send(tr(R.string.msg_jd_no_files)) else onFiles(files)
    }

    /** Eine einzelne Datei für die Statistik; bei Treffern der Konto-Suche fehlt ihr Ordner noch. */
    fun statsFile(file: RemoteFile, onFile: (StatsFile) -> Unit) {
        if (!browser.everywhere && !browser.marked) return onFile(StatsFile(file.url, browser.current.id, file.name))
        read { onFile(StatsFile(file.url, it.fileInfo(file.url).folderId ?: 0, file.name)) }
    }

    /** Bilder im Betrachter (Liste und Startbild). */
    class ViewerState(val images: List<RemoteFile>, val start: Int)

    var viewer by mutableStateOf<ViewerState?>(null)

    /** Zählt hoch, wenn die Musik-Ansicht aufgehen soll. */
    var openPlayerTick by mutableIntStateOf(0)
        private set

    /** Kann die App diese Datei selbst öffnen? */
    fun canOpen(file: RemoteFile) = file.isVideo || file.isAudio || file.isImage || file.readKind != null

    /** Was gerade gelesen wird; oben liegt, was zuletzt aufging (z. B. ein Text aus einem Archiv). */
    val readers = mutableStateListOf<ReaderState>()
    fun closeReader(state: ReaderState) { readers.remove(state) }

    /**
     * Datei direkt vom Server öffnen: Musik, Videos, Bilder, Comics, Bücher, PDFs, Texte und Archive in der App,
     * alles andere in einer passenden App. Die liest über [FichierDocumentsProvider] nur, was sie braucht.
     */
    fun openFile(file: RemoteFile, around: List<RemoteFile>, onIntent: (Intent) -> Unit) {
        if (canOpen(file)) return openHere(file, around)
        if (session.demo.value) return
        onIntent(FichierDocumentsProvider.viewIntent(getApplication(), file))
    }

    /** Hochgeladene Datei vom Server öffnen; [uploads]: die übrige Liste, für Wiedergabe und Blättern. */
    fun openUpload(t: Transfer, uploads: List<Transfer>, onIntent: (Intent) -> Unit) {
        val file = t.remoteFile() ?: return
        openFile(file, uploads.mapNotNull { it.remoteFile() }, onIntent)
    }

    /**
     * Datei in der App öffnen. [around]: die gerade sichtbaren Dateien in ihrer Reihenfolge –
     * gleichartige werden zur Wiedergabeliste bzw. zum Blättern.
     */
    fun openHere(file: RemoteFile, around: List<RemoteFile>) {
        when {
            file.isImage -> around.filter { it.isImage }.ifEmpty { listOf(file) }.let { viewer = ViewerState(it, it.indexOf(file).coerceAtLeast(0)) }
            file.isVideo -> {
                val list = around.filter { it.isVideo }.ifEmpty { listOf(file) }
                playTracks(list, list.indexOf(file).coerceAtLeast(0), video = true)
            }
            file.isAudio -> {
                val list = around.filter { it.isAudio }.ifEmpty { listOf(file) }
                playTracks(list, list.indexOf(file).coerceAtLeast(0), video = false)
            }
            else -> ReaderState.of(file, around)?.let(readers::add)
        }
    }

    private fun playTracks(list: List<RemoteFile>, start: Int, video: Boolean, shuffle: Boolean = false) {
        PlayerHub.get(getApplication()).play(tracksOf(list, browser.listing?.files.orEmpty()), start, video, shuffle)
        if (video) {
            val app = getApplication<Application>()
            app.startActivity(Intent(app, VideoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else openPlayerTick++
    }

    /** Musik eines Ordners (ohne Unterordner) abspielen, gibt es keine, dann die Videos. */
    fun playFolder(folder: RemoteFolder, shuffle: Boolean) = read { api ->
        val files = listingOf(api, folder.id, folder.owner).files.sortedNaturally { it.name }
        val audio = files.filter { it.isAudio }
        val list = audio.ifEmpty { files.filter { it.isVideo } }
        if (list.isEmpty()) return@read _messages.send(tr(R.string.msg_no_media))
        PlayerHub.get(getApplication()).let {
            if (audio.isNotEmpty()) { it.play(tracksOf(list, files), 0, video = false, shuffle = shuffle); openPlayerTick++ }
            else playTracks(list, 0, video = true, shuffle = shuffle)
        }
    }

    fun enqueue(files: List<RemoteFile>) {
        val audio = files.filter { it.isAudio }
        if (audio.isEmpty()) return
        PlayerHub.get(getApplication()).enqueue(tracksOf(audio, browser.listing?.files.orEmpty()))
        viewModelScope.launch { _messages.send(tr(R.string.msg_queued_music, audio.size)) }
    }

    /** Video/Audio direkt in einem externen Player abspielen (Streaming-Link mit inline). */
    fun play(file: RemoteFile, onIntent: (Intent) -> Unit) = read {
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
        val name = target.name.ifEmpty { tr(R.string.my_files) }
        val done = if (uris.size == 1) tr(R.string.msg_upload_started) else tr(R.string.msg_uploads_started, uris.size)
        if (persistable) {
            viewModelScope.launch {
                withContext(Dispatchers.IO) { transfers.upload(uris, target.id, name) }
                _messages.send(done)
            }
            return
        }
        // Ohne dauerhafte Leseberechtigung: erst kopieren, jede Datei startet, sobald ihre Kopie fertig ist.
        startTask(tr(R.string.task_preparing)) {
            uris.forEachIndexed { i, uri ->
                withContext(Dispatchers.IO) { transfers.upload(listOf(transfers.cacheCopy(uri)), target.id, name) }
                progress(i + 1)
            }
            _messages.send(done)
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

    fun remoteUpload(urls: List<String>) = action(tr(R.string.msg_remote_requested, urls.size)) {
        it.remoteUpload(urls, browser.current.id)
        remoteUploads = runCatching { it.remoteUploads() }.getOrNull() ?: remoteUploads
    }

    fun loadRemoteUploads() = action(null) {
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
                if (!session.demo.value) StorageWidget.update(getApplication(), account)
                accountError = null
            } catch (e: Exception) {
                accountError = friendly(e)
            }
        }
    }

    fun voucher(code: String, apply: Boolean, onResult: (String) -> Unit) = action(null) {
        val msg = if (apply) it.useVoucher(code.trim(), account?.email) else it.checkVoucher(code.trim())
        onResult(msg.ifBlank { if (apply) tr(R.string.msg_voucher_used) else tr(R.string.msg_voucher_valid) })
        if (apply) loadAccount(force = true)
    }

    /** CDN-Guthaben für eigene Downloads nutzen (Konto-Einstellung bei 1fichier). */
    fun setUseCdn(enabled: Boolean) = action(null) {
        it.setUseCdn(enabled)
        account = account?.copy(useCdn = enabled)
    }

    // ---------- Hilfen ----------

    /** Nur lesen (Details, Abspielen): läuft neben anderen Aktionen. */
    private fun read(block: suspend (FichierApi) -> Unit) {
        val api = session.api.value ?: return
        viewModelScope.launch {
            try {
                block(api)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.send(friendly(e))
            }
        }
    }

    private fun action(success: String?, block: suspend (FichierApi) -> Unit) {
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

private const val MAX_FILES = 5000

/** Solange gilt ein geladener Ordner beim Öffnen als aktuell (1fichier: 1 Abfrage pro Ordner und 30 s). */
private const val FRESH_MS = 45_000L

/** Beim Durchgehen vieler Ordner darf der gemerkte Stand älter sein. */
private const val WALK_FRESH_MS = 10 * 60_000L
