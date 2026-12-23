package io.github.consti75.fichierm3.ui

import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ColumnScope
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.FilterChip
import io.github.consti75.fichierm3.AccessRules
import io.github.consti75.fichierm3.AccountIndex
import io.github.consti75.fichierm3.transfer.FolderSync
import io.github.consti75.fichierm3.TaskState
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import io.github.consti75.fichierm3.Entry
import io.github.consti75.fichierm3.FileInfo
import io.github.consti75.fichierm3.MainViewModel
import io.github.consti75.fichierm3.Mark
import io.github.consti75.fichierm3.Marks
import io.github.consti75.fichierm3.MenuAction
import io.github.consti75.fichierm3.SwipeAction
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.RemoteFile
import io.github.consti75.fichierm3.stats.StatsFile
import io.github.consti75.fichierm3.RemoteFolder
import io.github.consti75.fichierm3.SortOrder
import io.github.consti75.fichierm3.tr
import kotlinx.coroutines.launch

/** 1fichier prüft nur Dateien unter 5 GB. */
private const val SCAN_LIMIT = 5_000_000_000L

private sealed interface BrowserDialog {
    data object NewFolder : BrowserDialog
    data object RemoteUpload : BrowserDialog
    data object NewMenu : BrowserDialog
    data class Rename(val entry: Entry) : BrowserDialog
    data class Delete(val entries: List<Entry>) : BrowserDialog
    data class Move(val entries: List<Entry>) : BrowserDialog
    data class Copy(val entries: List<Entry>) : BrowserDialog
    data class FileActions(val file: RemoteFile) : BrowserDialog
    data class FolderActions(val folder: RemoteFolder) : BrowserDialog
    data class Details(val info: FileInfo) : BrowserDialog
    data class Password(val files: List<RemoteFile>) : BrowserDialog
    data class Description(val file: RemoteFile, val text: String) : BrowserDialog
    data class ShareFolder(val folder: RemoteFolder) : BrowserDialog
    data class Access(val files: List<RemoteFile>, val rules: AccessRules?) : BrowserDialog
    data class Scan(val file: RemoteFile) : BrowserDialog
    data class Sync(val folder: RemoteFolder) : BrowserDialog
    data class Stats(val title: String, val files: List<StatsFile>) : BrowserDialog
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BrowserScreen(model: MainViewModel, snackbar: SnackbarHostState) {
    val state = model.browser
    val settings by model.settings.state.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var dialog by remember { mutableStateOf<BrowserDialog?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    val selecting = state.selection.isNotEmpty()
    val screenHaze = rememberGlassHaze()

    // Erneutes Tippen auf „Dateien“ in der Leiste schließt auch eine offene Suche.
    LaunchedEffect(model.homeTick) {
        if (model.homeTick > 0) searching = false
    }

    LaunchedEffect(model.searchWanted) {
        if (model.searchWanted) {
            model.searchWanted = false
            searching = true
            model.showMarked(false)
            model.setEverywhere(true)
        }
    }
    val marks by model.marks.state.collectAsState()
    var markColor by rememberSaveable { mutableStateOf(0) }
    val marked = state.marked

    BackHandler(enabled = selecting || searching || marked || state.path.size > 1) {
        when {
            selecting -> model.clearSelection()
            searching -> { searching = false; model.closeSearch() }
            else -> model.back()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        // Android merkt sich höchstens 512 Berechtigungen je App (auch die Ordner fürs Sichern):
        // bei sehr vielen Dateien lieber eine Kopie hochladen.
        val room = context.contentResolver.persistedUriPermissions.size + uris.size <= 400
        val persisted = room && uris.all { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.isSuccess
        }
        model.upload(uris, persistable = persisted)
    }

    fun copyLink(text: String) {
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(tr(R.string.link), text)))
            snackbar.showSnackbar(tr(R.string.link_copied))
        }
    }

    fun startIntent(intent: Intent) {
        try {
            context.startActivity(Intent.createChooser(intent, tr(R.string.open_with)))
        } catch (_: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar(tr(R.string.no_app)) }
        }
    }

    val syncs by remember { FolderSync.get(context) }.folders.collectAsState()

    // Sortieren und Suchen
    val listing = state.listing
    val indexState by model.index.state.collectAsState()
    val everywhere = searching && state.everywhere
    val entries: List<Entry> = remember(listing, if (everywhere) indexState.files else null, everywhere, if (marked) marks else null, markColor, settings.sort, settings.sortDescending, state.query) {
        val q = state.query.trim().lowercase()
        if (everywhere && q.isEmpty() || !everywhere && !marked && listing == null) return@remember emptyList()
        val shown = if (marked) marks.values.filter { if (markColor == 0) it.favorite else it.color == markColor }.map { it.entry } else emptyList()
        val allFolders = if (marked) shown.filterIsInstance<Entry.Folder>().map { it.folder } else listing?.folders.orEmpty()
        val allFiles = if (marked) shown.filterIsInstance<Entry.File>().map { it.file } else listing?.files.orEmpty()
        val folders = if (everywhere) emptyList() else allFolders.filter { q.isEmpty() || q in it.name.lowercase() }
            .let { list ->
                val sorted = when (settings.sort) {
                    SortOrder.DATE -> list.sortedBy { it.created }
                    else -> list.sortedNaturally { it.name }
                }
                if (settings.sortDescending && settings.sort in setOf(SortOrder.NAME, SortOrder.DATE)) sorted.reversed() else sorted
            }
        val files = (if (everywhere) indexState.files.orEmpty() else allFiles).filter { q.isEmpty() || q in it.name.lowercase() }
            .let { list ->
                val sorted = when (settings.sort) {
                    SortOrder.NAME -> list.sortedNaturally { it.name }
                    SortOrder.DATE -> list.sortedBy { it.date }
                    SortOrder.SIZE -> list.sortedBy { it.size }
                    SortOrder.TYPE -> list.sortedNaturally { it.name }.sortedBy { it.extension }
                }
                if (settings.sortDescending) sorted.reversed() else sorted
            }
        folders.map { Entry.Folder(it) } + files.map { Entry.File(it) }
    }

    fun readOnly(e: Entry) = (e as? Entry.Folder)?.folder?.owner != null || if (marked) marks[e.key]?.owner != null else state.inForeignShare

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column(Modifier.fillMaxWidth().glassTopBar(screenHaze)) {
                if (selecting) {
                    SelectionBar(
                        count = state.selection.size,
                        allowCopy = model.selectedEntries().all { it is Entry.File },
                        readOnly = model.selectedEntries().any(::readOnly),
                        onClose = model::clearSelection,
                        onSelectAll = { model.selectAll(entries) },
                        onDownload = { model.download(model.selectedEntries()) },
                        onMove = { dialog = BrowserDialog.Move(model.selectedEntries()) },
                        onCopy = { dialog = BrowserDialog.Copy(model.selectedEntries()) },
                        onDelete = { dialog = BrowserDialog.Delete(model.selectedEntries()) },
                        onPassword = { dialog = BrowserDialog.Password(model.selectedEntries().filterIsInstance<Entry.File>().map { it.file }) },
                        onJd = { model.collectLinks(model.selectedEntries()) { sendToJDownloader(context, it) } },
                    )
                } else {
                    TopAppBar(
                        scrollBehavior = scrollBehavior,
                        colors = glassTopBarColors(),
                        navigationIcon = {
                            if (searching) {
                                IconButton(onClick = { searching = false; model.closeSearch() }) {
                                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.search_close))
                                }
                            } else if (marked || state.path.size > 1) {
                                IconButton(onClick = { model.back() }) {
                                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.back))
                                }
                            }
                        },
                        title = {
                            if (searching) {
                                val focus = remember { FocusRequester() }
                                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                                TextField(
                                    value = state.query,
                                    onValueChange = model::setQuery,
                                    placeholder = { Text(tr(if (everywhere) R.string.search_hint_all else R.string.search_hint), maxLines = 1) },
                                    singleLine = true,
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                    ),
                                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                                )
                            } else {
                                Column {
                                    Text(
                                        if (marked) tr(R.string.favorites) else state.current.name.ifEmpty { tr(R.string.my_files) },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (listing != null || marked) {
                                        val folders = if (marked) entries.count { it is Entry.Folder } else listing!!.folders.size
                                        val files = if (marked) entries.size - folders else listing!!.files.size
                                        Text(
                                            tr(R.string.folder_counts, folders, files),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        },
                        actions = {
                            if (searching) {
                                if (state.query.isNotEmpty()) {
                                    IconButton(onClick = { model.setQuery("") }) { Icon(Icons.Outlined.Close, tr(R.string.clear)) }
                                }
                            } else {
                                IconButton(onClick = { model.showMarked(!marked) }) {
                                    Icon(if (marked) Icons.Filled.Star else Icons.Outlined.StarOutline, tr(R.string.favorites))
                                }
                                IconButton(onClick = { searching = true }) { Icon(Icons.Outlined.Search, tr(R.string.search)) }
                                SortMenu(
                                    sort = settings.sort,
                                    descending = settings.sortDescending,
                                    onSort = { s -> model.settings.update { it.copy(sort = s) } },
                                    onDescending = { d -> model.settings.update { it.copy(sortDescending = d) } },
                                )
                                IconButton(onClick = { model.settings.update { it.copy(grid = !it.grid) } }) {
                                    Icon(
                                        if (settings.grid) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                                        if (settings.grid) tr(R.string.list_view) else tr(R.string.grid_view),
                                    )
                                }
                            }
                        },
                    )
                }
                if (state.path.size > 1 && !searching && !marked) Breadcrumbs(state.path.map { it.name }, onClick = model::goTo)
                if (marked) MarkFilter(marks.values.mapTo(HashSet()) { it.color }, markColor) { markColor = it }
                if (searching && !marked) SearchScope(everywhere, indexState, onChange = model::setEverywhere, onRefresh = { model.refreshIndex(force = true) })
                if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                model.task?.let { TaskBar(it, onCancel = model::cancelTask) }
            }
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = !selecting && !marked && !state.inForeignShare && model.pendingShare.isEmpty(),
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                GlassFab(
                    icon = Icons.Outlined.Add,
                    text = tr(R.string.new_item),
                    haze = screenHaze,
                    onClick = { dialog = BrowserDialog.NewMenu },
                )
            }
        },
        bottomBar = {
            if (model.pendingShare.isNotEmpty()) {
                PendingShareBar(
                    count = model.pendingShare.size,
                    folder = state.current.name.ifEmpty { tr(R.string.my_files) },
                    enabled = !state.inForeignShare,
                    haze = screenHaze,
                    onUpload = model::uploadPendingShareHere,
                    onCancel = { model.shareIntoApp(emptyList()) },
                )
            } else {
                val barSpace = LocalBottomBarSpace.current
                if (barSpace > 0.dp) Spacer(Modifier.navigationBarsPadding().height(barSpace))
            }
        },
    ) { padding ->
        val topPad = padding.calculateTopPadding()
        val bottomPad = padding.calculateBottomPadding() + 96.dp
        val pullState = rememberPullToRefreshState()

        PullToRefreshBox(
            isRefreshing = if (everywhere) indexState.loading else state.loading,
            onRefresh = { if (everywhere) model.refreshIndex(force = true) else model.refresh() },
            state = pullState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = if (everywhere) indexState.loading else state.loading,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = topPad),
                )
            },
            modifier = Modifier.fillMaxSize().glassSource(screenHaze),
        ) {
            val onClick: (Entry) -> Unit = { e ->
                if (selecting) model.toggle(e)
                else when (e) {
                    is Entry.Folder -> model.open(e.folder)
                    is Entry.File ->
                        if (settings.tapOpens && model.canOpen(e.file)) model.openHere(e.file, entries.mapNotNull { (it as? Entry.File)?.file })
                        else dialog = BrowserDialog.FileActions(e.file)
                }
            }
            val onLongClick: (Entry) -> Unit = { e -> model.toggle(e) }
            val onMore: (Entry) -> Unit = { e ->
                dialog = when (e) {
                    is Entry.Folder -> BrowserDialog.FolderActions(e.folder)
                    is Entry.File -> BrowserDialog.FileActions(e.file)
                }
            }
            val onSwipe: (Entry, SwipeAction) -> Unit = { e, a ->
                when (a) {
                    SwipeAction.NONE -> Unit
                    SwipeAction.FAVORITE -> model.toggleFavorite(e)
                    SwipeAction.DOWNLOAD -> model.download(listOf(e))
                    SwipeAction.SELECT -> model.toggle(e)
                    SwipeAction.DELETE -> if (!readOnly(e)) dialog = BrowserDialog.Delete(listOf(e))
                    SwipeAction.SHARE -> when (e) {
                        is Entry.File -> shareText(context, e.file.name, e.file.url)
                        // Einen Ordner nie nebenbei öffentlich machen: erst die Einstellungen zeigen.
                        is Entry.Folder -> if (!readOnly(e)) dialog = BrowserDialog.ShareFolder(e.folder)
                    }
                }
            }
            val header: @Composable () -> Unit = header@{
                if (everywhere) {
                    indexState.error?.let { ErrorCard(it, onRetry = { model.refreshIndex(force = true) }) }
                    if (indexState.files != null && entries.isEmpty()) {
                        EmptyState(tr(if (state.query.isBlank()) R.string.search_all_start else R.string.nothing_found))
                    }
                    return@header
                }
                state.error?.let { ErrorCard(it, onRetry = model::refresh) }
                if (marked) {
                    if (entries.isEmpty()) EmptyState(tr(if (state.query.isBlank()) R.string.favorites_empty else R.string.nothing_found))
                    return@header
                }
                if (state.inForeignShare) {
                    InfoCard(Icons.Outlined.FolderShared, tr(R.string.foreign_share_info, state.current.owner ?: ""))
                }
                if (listing != null && entries.isEmpty()) {
                    EmptyState(if (state.query.isNotBlank()) tr(R.string.nothing_found) else tr(R.string.folder_empty))
                }
            }

            if (settings.grid) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(140.dp),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = topPad + 8.dp, bottom = bottomPad),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) { Column { header() } }
                    items(entries, key = { it.key }, contentType = { if (it is Entry.Folder) 0 else 1 }) { e ->
                        GridTile(e, marks[e.key], e.key in state.selection, selecting, { onClick(e) }, { onLongClick(e) }, { onMore(e) })
                    }
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = topPad + 4.dp, bottom = bottomPad),
                ) {
                    item { header() }
                    items(entries, key = { it.key }, contentType = { if (it is Entry.Folder) 0 else 1 }) { e ->
                        SwipeRow(
                            right = if (selecting) SwipeAction.NONE else settings.swipeRight,
                            left = if (selecting) SwipeAction.NONE else settings.swipeLeft,
                            onAction = { onSwipe(e, it) },
                        ) {
                        EntryRow(
                            entry = e,
                            mark = marks[e.key],
                            selected = e.key in state.selection,
                            selecting = selecting,
                            onClick = { onClick(e) },
                            onLongClick = { onLongClick(e) },
                            onMore = { onMore(e) },
                        )
                        }
                    }
                }
            }
        }
    }

    // ---------- Dialoge ----------
    when (val d = dialog) {
        null -> Unit
        BrowserDialog.NewMenu -> NewSheet(
            onDismiss = { dialog = null },
            onUpload = { dialog = null; picker.launch(arrayOf("*/*")) },
            onFolder = { dialog = BrowserDialog.NewFolder },
            onRemote = { dialog = BrowserDialog.RemoteUpload },
            onLinks = { dialog = null; model.openLinks() },
        )
        BrowserDialog.NewFolder -> TextInputDialog(
            title = tr(R.string.new_folder),
            label = tr(R.string.name),
            confirm = tr(R.string.create),
            onDismiss = { dialog = null },
            onConfirm = { dialog = null; model.createFolder(it) },
        )
        BrowserDialog.RemoteUpload -> RemoteUploadDialog(
            folderName = state.current.name.ifEmpty { tr(R.string.my_files) },
            onDismiss = { dialog = null },
            onConfirm = { dialog = null; model.remoteUpload(it) },
        )
        is BrowserDialog.Rename -> TextInputDialog(
            title = tr(R.string.rename),
            label = tr(R.string.new_name),
            initial = d.entry.name,
            confirm = tr(R.string.rename),
            selectWithoutExtension = d.entry is Entry.File,
            onDismiss = { dialog = null },
            onConfirm = { dialog = null; model.rename(d.entry, it) },
        )
        is BrowserDialog.Delete -> {
            val folders = d.entries.count { it is Entry.Folder }
            ConfirmDialog(
                title = if (d.entries.size == 1) tr(R.string.delete_one_q, d.entries[0].name) else tr(R.string.delete_many_q, d.entries.size),
                text = tr(R.string.delete_text) +
                    if (folders > 0) " " + tr(R.string.delete_text_folders) else "",
                confirm = tr(R.string.delete),
                destructive = true,
                onDismiss = { dialog = null },
                onConfirm = { dialog = null; model.delete(d.entries) },
            )
        }
        is BrowserDialog.Move -> FolderPickerDialog(
            title = tr(R.string.move_to),
            confirm = tr(R.string.move_here),
            excluded = d.entries.filterIsInstance<Entry.Folder>().map { it.folder.id }.toSet(),
            load = model::foldersOf,
            onDismiss = { dialog = null },
            onPick = { dialog = null; model.move(d.entries, it) },
        )
        is BrowserDialog.Copy -> FolderPickerDialog(
            title = tr(R.string.copy_to),
            confirm = tr(R.string.copy_here),
            excluded = emptySet(),
            load = model::foldersOf,
            onDismiss = { dialog = null },
            onPick = { dialog = null; model.copy(d.entries, it) },
        )
        is BrowserDialog.FileActions -> FileSheet(
            file = d.file,
            readOnly = readOnly(Entry.File(d.file)),
            hidden = settings.hiddenActions,
            mark = marks["f:${d.file.url}"],
            onFavorite = { model.toggleFavorite(Entry.File(d.file)) },
            onColor = { model.setColor(Entry.File(d.file), it) },
            onDismiss = { dialog = null },
            onDownload = { dialog = null; model.downloadFiles(listOf(d.file)) },
            onShowFolder = if (everywhere || marked) ({ dialog = null; model.openFolderOf(d.file) { searching = false } }) else null,
            onJd = { dialog = null; sendToJDownloader(context, listOf(d.file.url)) },
            onStats = { dialog = null; model.statsFile(d.file) { dialog = BrowserDialog.Stats(d.file.name, listOf(it)) } },
            onOpenHere = { dialog = null; model.openHere(d.file, entries.mapNotNull { (it as? Entry.File)?.file }) },
            onEnqueue = { dialog = null; model.enqueue(listOf(d.file)) },
            onPlay = { dialog = null; model.play(d.file, ::startIntent) },
            onShare = { dialog = null; shareText(context, d.file.name, d.file.url) },
            onCopyLink = { dialog = null; copyLink(d.file.url) },
            onDetails = { dialog = null; model.fileInfo(d.file) { dialog = BrowserDialog.Details(it) } },
            onRename = { dialog = BrowserDialog.Rename(Entry.File(d.file)) },
            onMove = { dialog = BrowserDialog.Move(listOf(Entry.File(d.file))) },
            onCopy = { dialog = BrowserDialog.Copy(listOf(Entry.File(d.file))) },
            onDelete = { dialog = BrowserDialog.Delete(listOf(Entry.File(d.file))) },
            onPassword = { dialog = BrowserDialog.Password(listOf(d.file)) },
            onAccess = { dialog = null; model.fileInfo(d.file) { info -> dialog = BrowserDialog.Access(listOf(d.file), info.access) } },
            onScan = { dialog = BrowserDialog.Scan(d.file) },
            onDescription = { model.fileInfo(d.file) { info -> dialog = BrowserDialog.Description(d.file, info.description) } },
        )
        is BrowserDialog.FolderActions -> FolderSheet(
            folder = d.folder,
            readOnly = readOnly(Entry.Folder(d.folder)),
            canRename = !marked,
            hidden = settings.hiddenActions,
            mark = marks["d:${d.folder.id}"],
            onFavorite = { model.toggleFavorite(Entry.Folder(d.folder)) },
            onColor = { model.setColor(Entry.Folder(d.folder), it) },
            isStart = model.startFolder?.id == d.folder.id,
            onStart = { dialog = null; model.setStartFolder(if (model.startFolder?.id == d.folder.id) null else d.folder) },
            onDismiss = { dialog = null },
            onOpen = { dialog = null; model.open(d.folder) },
            onPlay = { shuffle -> dialog = null; model.playFolder(d.folder, shuffle) },
            onDownload = { dialog = null; model.download(listOf(Entry.Folder(d.folder))) },
            onJd = { dialog = null; model.collectLinks(listOf(Entry.Folder(d.folder))) { sendToJDownloader(context, it) } },
            onStats = { dialog = null; model.collectStatsFiles(d.folder) { dialog = BrowserDialog.Stats(d.folder.name, it) } },
            onShare = {
                dialog = null
                model.shareFolder(d.folder) { link -> shareText(context, d.folder.name, link) }
            },
            synced = syncs.any { it.id == d.folder.id },
            onSync = { if (syncs.any { it.id == d.folder.id }) { dialog = null; model.stopSync(d.folder.id) } else dialog = BrowserDialog.Sync(d.folder) },
            onShareSettings = { dialog = BrowserDialog.ShareFolder(d.folder) },
            onRename = { dialog = BrowserDialog.Rename(Entry.Folder(d.folder)) },
            onMove = { dialog = BrowserDialog.Move(listOf(Entry.Folder(d.folder))) },
            onDelete = { dialog = BrowserDialog.Delete(listOf(Entry.Folder(d.folder))) },
        )
        is BrowserDialog.Stats -> StatsDialog(d.title, d.files, onDismiss = { dialog = null })
        is BrowserDialog.Details -> DetailsDialog(d.info, onDismiss = { dialog = null }, onCopy = { copyLink(it) })
        is BrowserDialog.Password -> PasswordDialog(
            name = if (d.files.size == 1) d.files[0].name else tr(R.string.n_files, d.files.size),
            hasPassword = d.files.any { it.hasPassword },
            onDismiss = { dialog = null },
            onConfirm = { dialog = null; model.setPassword(d.files, it) },
        )
        is BrowserDialog.Description -> DescriptionDialog(
            initial = d.text,
            onDismiss = { dialog = null },
            onConfirm = { dialog = null; model.setDescription(d.file, it) },
        )
        is BrowserDialog.Access -> AccessDialog(
            initial = d.rules ?: AccessRules(),
            onDismiss = { dialog = null },
            onConfirm = { dialog = null; model.setAccess(d.files, it) },
        )
        is BrowserDialog.Scan -> ConfirmDialog(
            title = tr(R.string.scan),
            text = tr(R.string.scan_warning, d.file.name),
            confirm = tr(R.string.scan_start),
            destructive = true,
            onDismiss = { dialog = null },
            onConfirm = { dialog = null; model.scan(d.file) },
        )
        is BrowserDialog.Sync -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(tr(R.string.sync)) },
            text = { Text(tr(R.string.sync_text, d.folder.name)) },
            confirmButton = { TextButton(onClick = { dialog = null; model.startSync(d.folder, existing = true) }) { Text(tr(R.string.sync_all)) } },
            dismissButton = { TextButton(onClick = { dialog = null; model.startSync(d.folder, existing = false) }) { Text(tr(R.string.sync_new)) } },
        )
        is BrowserDialog.ShareFolder -> ShareFolderDialog(
            folder = d.folder,
            onDismiss = { dialog = null },
            onConfirm = { public, pass, users ->
                dialog = null
                model.shareFolderAdvanced(d.folder, public, pass, users) { link -> shareText(context, d.folder.name, link) }
            },
        )
    }
}

// ---------- Bausteine ----------

/** Auswahl in den Favoriten: Sterne oder eine der benutzten Farben. */
@Composable
private fun MarkFilter(used: Set<Int>, current: Int, onChange: (Int) -> Unit) {
    // Letzten Eintrag einer Farbe entfernt: zurück zu den Sternen.
    LaunchedEffect(used, current) { if (current != 0 && current !in used) onChange(0) }
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(selected = current == 0, onClick = { onChange(0) }, label = { Icon(Icons.Filled.Star, tr(R.string.favorites), Modifier.size(18.dp)) })
        Marks.COLORS.forEachIndexed { i, c ->
            if (i + 1 in used) {
                FilterChip(
                    selected = current == i + 1, onClick = { onChange(i + 1) },
                    label = { Box(Modifier.size(18.dp).background(Color(c), CircleShape)) },
                )
            }
        }
    }
}

/** Stern und Farben oben in jedem Menü. */
@Composable
private fun MarkRow(mark: Mark?, onFavorite: () -> Unit, onColor: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        val fav = mark?.favorite == true
        IconButton(onClick = onFavorite) {
            Icon(
                if (fav) Icons.Filled.Star else Icons.Outlined.StarOutline, tr(R.string.favorite),
                tint = if (fav) STAR else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Marks.COLORS.forEachIndexed { i, c ->
            val on = mark?.color == i + 1
            IconButton(onClick = { onColor(i + 1) }, Modifier.weight(1f)) {
                Box(Modifier.size(if (on) 30.dp else 22.dp).background(Color(c), CircleShape), contentAlignment = Alignment.Center) {
                    if (on) Icon(Icons.Outlined.CheckCircle, tr(R.string.mark_color, i + 1), Modifier.size(20.dp), tint = Color.White)
                }
            }
        }
    }
}

/** Kleiner Stern und Farbpunkt vor den Angaben einer Zeile. */
@Composable
private fun MarkDots(mark: Mark?) {
    if (mark == null) return
    if (mark.favorite) Icon(Icons.Filled.Star, tr(R.string.favorite), Modifier.size(16.dp).padding(end = 2.dp), tint = STAR)
    if (mark.color in 1..Marks.COLORS.size) Box(Modifier.padding(end = 5.dp).size(10.dp).background(Color(Marks.COLORS[mark.color - 1]), CircleShape))
}

private val STAR = Color(0xFFF2B01E)

/** Umschalter „Dieser Ordner / Ganzes Konto“ unter dem Suchfeld. */
@Composable
private fun SearchScope(everywhere: Boolean, index: AccountIndex.State, onChange: (Boolean) -> Unit, onRefresh: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !everywhere, onClick = { onChange(false) }, label = { Text(tr(R.string.scope_folder)) })
            FilterChip(selected = everywhere, onClick = { onChange(true) }, label = { Text(tr(R.string.scope_account)) })
        }
        if (everywhere) IndexStatus(index, onRefresh)
    }
}

/** Stand der Konto-Liste; 1fichier gibt sie höchstens einmal pro Stunde heraus. */
@Composable
fun IndexStatus(index: AccountIndex.State, onRefresh: () -> Unit) {
    val files = index.files
    val context = LocalContext.current
    val now = System.currentTimeMillis()
    val next = AccountIndex.get(context).nextRefreshAt
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            when {
                index.loading -> tr(R.string.index_loading)
                files == null -> tr(R.string.index_none)
                else -> tr(R.string.index_state, files.size, formatTime(index.updatedAt))
            },
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!index.loading && now >= next) {
            IconButton(onClick = onRefresh) { Icon(Icons.Outlined.Refresh, tr(R.string.refresh)) }
        }
    }
}

/** Fortschritt einer längeren Aufgabe mit Abbrechen-Knopf. */
@Composable
private fun TaskBar(task: TaskState, onCancel: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (task.count > 0) "${task.label} (${tr(R.string.n_files, task.count)})" else task.label,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onCancel) { Text(tr(R.string.cancel)) }
        }
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionBar(
    count: Int,
    allowCopy: Boolean,
    readOnly: Boolean,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onDownload: () -> Unit,
    onMove: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onPassword: () -> Unit,
    onJd: () -> Unit,
) {
    TopAppBar(
        colors = glassTopBarColors(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)),
        navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, tr(R.string.selection_end)) } },
        title = { Text(tr(R.string.n_selected, count)) },
        actions = {
            IconButton(onClick = onSelectAll) { Icon(Icons.Outlined.SelectAll, tr(R.string.select_all)) }
            IconButton(onClick = onDownload) { Icon(Icons.Outlined.Download, tr(R.string.download)) }
            IconButton(onClick = onJd) { Icon(Icons.AutoMirrored.Outlined.Send, tr(R.string.send_to_jd)) }
            if (!readOnly) {
                IconButton(onClick = onMove) { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, tr(R.string.move)) }
                if (allowCopy) IconButton(onClick = onCopy) { Icon(Icons.Outlined.ContentCopy, tr(R.string.copy)) }
                if (allowCopy) IconButton(onClick = onPassword) { Icon(Icons.Outlined.Lock, tr(R.string.password)) }
                IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, tr(R.string.delete)) }
            }
        },
    )
}

@Composable
private fun SortMenu(sort: SortOrder, descending: Boolean, onSort: (SortOrder) -> Unit, onDescending: (Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.AutoMirrored.Outlined.Sort, tr(R.string.sort)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(
                SortOrder.NAME to tr(R.string.name),
                SortOrder.DATE to tr(R.string.date),
                SortOrder.SIZE to tr(R.string.size),
                SortOrder.TYPE to tr(R.string.file_type),
            ).forEach { (s, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = { onSort(s); open = false },
                    trailingIcon = { if (s == sort) Icon(Icons.Outlined.CheckCircle, null) },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(tr(R.string.descending)) },
                onClick = { onDescending(!descending); open = false },
                trailingIcon = { Checkbox(checked = descending, onCheckedChange = null) },
            )
        }
    }
}

@Composable
private fun Breadcrumbs(names: List<String>, onClick: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        names.forEachIndexed { i, name ->
            if (i > 0) Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            val last = i == names.lastIndex
            TextButton(onClick = { onClick(i) }, enabled = !last) {
                if (i == 0) Icon(Icons.Outlined.Home, null, Modifier.size(18.dp)) else Text(name, maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryRow(
    entry: Entry,
    mark: Mark?,
    selected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMore: () -> Unit,
) {
    val context = LocalContext.current
    val dark = GlassBarDefaults.isDark()
    ListItem(
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
        colors = ListItemDefaults.colors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (dark) 0.48f else 0.68f)
            } else {
                Color.Transparent
            },
        ),
        leadingContent = { EntryIcon(entry, selected) },
        headlineContent = { Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            val text = when (entry) {
                is Entry.Folder -> listOfNotNull(
                    entry.folder.owner?.let { tr(R.string.from_owner, it) },
                    if (entry.folder.shared) tr(R.string.shared) else null,
                    entry.folder.created.takeIf { it.isNotBlank() }?.let(::shortDate),
                ).joinToString(" · ").ifEmpty { tr(R.string.folder) }
                is Entry.File -> "${context.size(entry.file.size)} · ${shortDate(entry.file.date)}"
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val locked = (entry as? Entry.File)?.file?.hasPassword == true || (entry as? Entry.Folder)?.folder?.hasPassword == true
                MarkDots(mark)
                if (locked) Icon(Icons.Outlined.Lock, tr(R.string.password), Modifier.size(14.dp).padding(end = 2.dp))
                Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        trailingContent = {
            if (selecting) {
                Checkbox(checked = selected, onCheckedChange = { onClick() })
            } else {
                IconButton(onClick = onMore) { Icon(Icons.Outlined.MoreVert, tr(R.string.more)) }
            }
        },
    )
}

@Composable
internal fun EntryIcon(entry: Entry, selected: Boolean, big: Boolean = false) {
    val size = if (big) 56.dp else 44.dp
    if (selected) {
        Box(Modifier.size(size).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.onPrimary)
        }
        return
    }
    val (icon, tint) = when (entry) {
        is Entry.Folder -> (if (entry.folder.owner != null || entry.folder.shared) Icons.Outlined.FolderShared else Icons.Outlined.Folder) to
            MaterialTheme.colorScheme.primary
        is Entry.File -> fileIcon(entry.file) to fileTint(entry.file)
    }
    Box(
        Modifier
            .size(size)
            .background(tint.copy(alpha = 0.16f), MaterialTheme.shapes.medium)
            .border(GlassBarDefaults.EdgeWidth, tint.copy(alpha = 0.28f), MaterialTheme.shapes.medium),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(if (big) 32.dp else 24.dp), tint = tint) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridTile(entry: Entry, mark: Mark?, selected: Boolean, selecting: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, onMore: () -> Unit) {
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .glassPanel(MaterialTheme.shapes.large, selected = selected)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().aspectRatio(1.6f), contentAlignment = Alignment.Center) {
                EntryIcon(entry, selected, big = true)
                Row(Modifier.align(Alignment.TopStart), verticalAlignment = Alignment.CenterVertically) { MarkDots(mark) }
                if (!selecting) {
                    IconButton(onClick = onMore, modifier = Modifier.align(Alignment.TopEnd)) { Icon(Icons.Outlined.MoreVert, tr(R.string.more)) }
                }
            }
            Text(
                entry.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                when (entry) {
                    is Entry.Folder -> tr(R.string.folder)
                    is Entry.File -> context.size(entry.file.size)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .glassPanel(MaterialTheme.shapes.large, tint = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message, Modifier.weight(1f))
            TextButton(onClick = onRetry) { Text(tr(R.string.retry)) }
        }
    }
}

@Composable
fun InfoCard(icon: ImageVector, text: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .glassPanel(MaterialTheme.shapes.large, tint = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null)
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun EmptyState(text: String) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(88.dp).glassPanel(CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Folder, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PendingShareBar(
    count: Int,
    folder: String,
    enabled: Boolean,
    haze: HazeState?,
    onUpload: () -> Unit,
    onCancel: () -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    val dark = GlassBarDefaults.isDark()
    val tint = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (dark) 0.58f else 0.76f)
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(12.dp)
            .glassFill(tint, shape, haze)
            .border(GlassBarDefaults.EdgeWidth, GlassBarDefaults.borderColor(selected = true), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            if (count == 1) tr(R.string.one_file_upload) else tr(R.string.n_files_upload, count),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            if (enabled) tr(R.string.pending_share_hint, folder)
            else tr(R.string.pending_share_foreign),
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onUpload, enabled = enabled) {
                Icon(Icons.Outlined.CloudUpload, null, Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(tr(R.string.upload_here))
            }
            OutlinedButton(onClick = onCancel) { Text(tr(R.string.cancel)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewSheet(onDismiss: () -> Unit, onUpload: () -> Unit, onFolder: () -> Unit, onRemote: () -> Unit, onLinks: () -> Unit) {
    AppSheet(onDismiss) {
            Text(tr(R.string.add), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            SheetAction(Icons.Outlined.UploadFile, tr(R.string.upload_files), tr(R.string.upload_files_sub), onUpload)
            SheetAction(Icons.Outlined.CreateNewFolder, tr(R.string.new_folder), null, onFolder)
            SheetAction(Icons.Outlined.Public, tr(R.string.remote_upload), tr(R.string.remote_upload_sub), onRemote)
            SheetAction(Icons.Outlined.AddLink, tr(R.string.links_title), tr(R.string.links_sub), onLinks)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FileSheet(
    file: RemoteFile,
    readOnly: Boolean,
    hidden: Set<String>,
    mark: Mark?,
    onFavorite: () -> Unit,
    onColor: (Int) -> Unit,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onShowFolder: (() -> Unit)?,
    onJd: () -> Unit,
    onStats: () -> Unit,
    onOpenHere: () -> Unit,
    onEnqueue: () -> Unit,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
    onDetails: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onPassword: () -> Unit,
    onAccess: () -> Unit,
    onScan: () -> Unit,
    onDescription: () -> Unit,
) {
    val context = LocalContext.current
    fun show(a: MenuAction) = a.id(folder = false) !in hidden
    AppSheet(onDismiss) {
            ListItem(
                leadingContent = { EntryIcon(Entry.File(file), false) },
                headlineContent = { Text(file.name, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text("${context.size(file.size)} · ${shortDate(file.date)}") },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
            MarkRow(mark, onFavorite, onColor)
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            when {
                file.isVideo || file.isAudio -> SheetAction(Icons.Outlined.PlayCircle, tr(R.string.play), null, onOpenHere)
                file.isImage -> SheetAction(Icons.Outlined.Image, tr(R.string.image_view), null, onOpenHere)
            }
            if (show(MenuAction.ENQUEUE) && file.isAudio) SheetAction(Icons.AutoMirrored.Outlined.QueueMusic, tr(R.string.player_enqueue), null, onEnqueue)
            if (show(MenuAction.DOWNLOAD)) SheetAction(Icons.Outlined.CloudDownload, tr(R.string.download), tr(R.string.download_sub), onDownload)
            if (onShowFolder != null) SheetAction(Icons.Outlined.Folder, tr(R.string.show_folder), null, onShowFolder)
            if (show(MenuAction.JD)) SheetAction(Icons.AutoMirrored.Outlined.Send, tr(R.string.send_to_jd), tr(R.string.send_to_jd_sub), onJd)
            if (file.isVideo || file.isAudio) {
                if (show(MenuAction.EXTERNAL)) SheetAction(Icons.AutoMirrored.Outlined.OpenInNew, tr(R.string.play_external), tr(R.string.play_sub), onPlay)
            }
            if (show(MenuAction.SHARE)) SheetAction(Icons.Outlined.Share, tr(R.string.share_link), null, onShare)
            if (show(MenuAction.COPY_LINK)) SheetAction(Icons.Outlined.Link, tr(R.string.copy_link), null, onCopyLink)
            if (show(MenuAction.DETAILS)) SheetAction(Icons.Outlined.Info, tr(R.string.details), null, onDetails)
            if (show(MenuAction.STATS)) SheetAction(Icons.Outlined.QueryStats, tr(R.string.download_stats), tr(R.string.download_stats_sub), onStats)
            if (!readOnly) {
                if (show(MenuAction.RENAME)) SheetAction(Icons.Outlined.DriveFileRenameOutline, tr(R.string.rename), null, onRename)
                if (show(MenuAction.MOVE)) SheetAction(Icons.AutoMirrored.Outlined.DriveFileMove, tr(R.string.move), null, onMove)
                if (show(MenuAction.COPY)) SheetAction(Icons.Outlined.ContentCopy, tr(R.string.copy), null, onCopy)
                if (show(MenuAction.PASSWORD)) SheetAction(
                    Icons.Outlined.Lock,
                    if (file.hasPassword) tr(R.string.password_change) else tr(R.string.password_set),
                    tr(R.string.password_sub),
                    onPassword,
                )
                if (show(MenuAction.ACCESS)) SheetAction(Icons.Outlined.Shield, tr(R.string.access), tr(R.string.access_sub), onAccess)
                if (show(MenuAction.SCAN) && file.size < SCAN_LIMIT) SheetAction(Icons.Outlined.BugReport, tr(R.string.scan), tr(R.string.scan_sub), onScan)
                if (show(MenuAction.DESCRIPTION)) SheetAction(Icons.Outlined.EditNote, tr(R.string.description_edit), tr(R.string.description_sub), onDescription)
                SheetAction(Icons.Outlined.Delete, tr(R.string.delete), null, onDelete, destructive = true)
            }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderSheet(
    folder: RemoteFolder,
    readOnly: Boolean,
    canRename: Boolean,
    hidden: Set<String>,
    mark: Mark?,
    onFavorite: () -> Unit,
    onColor: (Int) -> Unit,
    isStart: Boolean,
    onStart: () -> Unit,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onPlay: (shuffle: Boolean) -> Unit,
    onDownload: () -> Unit,
    onJd: () -> Unit,
    onStats: () -> Unit,
    onShare: () -> Unit,
    synced: Boolean,
    onSync: () -> Unit,
    onShareSettings: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    fun show(a: MenuAction) = a.id(folder = true) !in hidden
    AppSheet(onDismiss) {
            ListItem(
                leadingContent = { EntryIcon(Entry.Folder(folder), false) },
                headlineContent = { Text(folder.name, fontWeight = FontWeight.SemiBold) },
                supportingContent = { folder.owner?.let { Text(tr(R.string.shared_by, it)) } },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
            MarkRow(mark, onFavorite, onColor)
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            SheetAction(Icons.Outlined.Folder, tr(R.string.open), null, onOpen)
            if (show(MenuAction.PLAY)) SheetAction(Icons.Outlined.PlayCircle, tr(R.string.play_folder), tr(R.string.play_folder_sub), { onPlay(false) })
            if (show(MenuAction.SHUFFLE)) SheetAction(Icons.Outlined.Shuffle, tr(R.string.play_folder_shuffle), null, { onPlay(true) })
            if (show(MenuAction.DOWNLOAD)) SheetAction(Icons.Outlined.CloudDownload, tr(R.string.download), tr(R.string.download_folder_sub), onDownload)
            if (show(MenuAction.SYNC)) SheetAction(Icons.Outlined.Sync, tr(if (synced) R.string.sync_stop else R.string.sync), tr(if (synced) R.string.sync_stop_sub else R.string.sync_sub), onSync)
            if (show(MenuAction.JD)) SheetAction(Icons.AutoMirrored.Outlined.Send, tr(R.string.send_to_jd), tr(R.string.send_to_jd_folder_sub), onJd)
            if (show(MenuAction.STATS)) SheetAction(Icons.Outlined.QueryStats, tr(R.string.download_stats), tr(R.string.download_stats_sub), onStats)
            if (show(MenuAction.START)) SheetAction(Icons.Outlined.Home, tr(if (isStart) R.string.start_folder_unset else R.string.start_folder_set), null, onStart)
            if (!readOnly) {
                if (show(MenuAction.SHARE)) SheetAction(Icons.Outlined.Share, tr(R.string.share_folder_quick), tr(R.string.share_folder_quick_sub), onShare)
                if (show(MenuAction.SHARE_SETTINGS)) SheetAction(Icons.Outlined.ManageAccounts, tr(R.string.share_settings), tr(R.string.share_settings_sub), onShareSettings)
                if (canRename && show(MenuAction.RENAME)) SheetAction(Icons.Outlined.DriveFileRenameOutline, tr(R.string.rename), null, onRename)
                if (show(MenuAction.MOVE)) SheetAction(Icons.AutoMirrored.Outlined.DriveFileMove, tr(R.string.move), null, onMove)
                SheetAction(Icons.Outlined.Delete, tr(R.string.delete), tr(R.string.delete_folder_sub), onDelete, destructive = true)
            }
    }
}

/**
 * Eigenes Menü von unten statt ModalBottomSheet. Dessen Zieh-Mechanismus und der von der
 * Menüposition abhängige Abstand zur Statusleiste haben auf HyperOS bei bildschirmhohen Menüs alle
 * Tipps verschluckt. Hier: einfacher Dialog, feste Abstände, Inhalt scrollbar, Schließen durch
 * Tippen daneben oder Zurück.
 */
@Composable
internal fun AppSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val glassEnabled = LocalGlassEnabled.current
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // Eigene Abdunklung statt der des Fensters (die würde die Statusleiste nicht einschließen).
        // Ab Android 12 verschwimmt der Hintergrund hinter dem Menü echt, wenn Glas-Unschärfe aktiv ist.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        val crossWindowBlur = glassEnabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true
        SideEffect {
            window?.setDimAmount(0f)
            if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (glassEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.attributes = window.attributes.apply { blurBehindRadius = 40 }
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                }
            }
        }
        val shown = remember { MutableTransitionState(false) }.apply { targetState = true }
        val scrim by animateFloatAsState(if (shown.targetState) 0.28f else 0f, label = "scrim")
        val dark = GlassBarDefaults.isDark()
        val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        val sheetAlpha = if (crossWindowBlur) (if (dark) 0.74f else 0.84f) else (if (dark) 0.94f else 0.96f)
        val shine = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = if (dark) 0.08f else 0.35f), Color.Transparent),
        )
        Box(
            Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = scrim))
                .clickable(interactionSource = null, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter,
        ) {
            AnimatedVisibility(
                visibleState = shown,
                enter = slideInVertically { it } + fadeIn(),
                modifier = Modifier.statusBarsPadding().padding(top = 24.dp),
            ) {
                Surface(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .clip(sheetShape)
                        .border(GlassBarDefaults.EdgeWidth, GlassBarDefaults.borderColor(), sheetShape)
                        // Tipps auf freie Flächen des Menüs schließen es nicht.
                        .clickable(interactionSource = null, indication = null) {},
                    shape = sheetShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = sheetAlpha),
                ) {
                    Column(
                        Modifier
                            .background(shine)
                            .navigationBarsPadding()
                            .verticalScroll(rememberScrollState())
                            .padding(top = 8.dp, bottom = 16.dp),
                    ) {
                        Box(
                            Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp).size(36.dp, 4.dp)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(2.dp)),
                        )
                        content()
                    }
                }
            }
        }
    }
}

@Composable
internal fun SheetAction(icon: ImageVector, title: String, subtitle: String?, onClick: () -> Unit, destructive: Boolean = false) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    ListItem(
        modifier = Modifier.combinedClickableCompat(onClick),
        leadingContent = { Icon(icon, null, tint = if (destructive) color else MaterialTheme.colorScheme.onSurfaceVariant) },
        headlineContent = { Text(title, color = color) },
        supportingContent = subtitle?.let { { Text(it) } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit) = this.combinedClickable(onClick = onClick)

@Composable
private fun DetailsDialog(info: FileInfo, onDismiss: () -> Unit, onCopy: (String) -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.details)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Detail(tr(R.string.name), info.name)
                Detail(tr(R.string.size), "${context.size(info.size)} (${tr(R.string.n_bytes, "%,d".format(info.size))})")
                Detail(tr(R.string.type), info.contentType.ifBlank { tr(R.string.unknown) })
                Detail(tr(R.string.uploaded), shortDate(info.date))
                if (info.path.isNotBlank()) Detail(tr(R.string.folder), info.path)
                if (info.description.isNotBlank()) Detail(tr(R.string.description), info.description)
                Detail(tr(R.string.password_protection), if (info.hasPassword) tr(R.string.yes) else tr(R.string.no))
                if (info.checksum.isNotBlank()) Detail(tr(R.string.checksum), info.checksum)
                Detail(tr(R.string.link), info.url)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.close)) } },
        dismissButton = { TextButton(onClick = { onCopy(info.url) }) { Text(tr(R.string.copy_link)) } },
    )
}

@Composable
private fun Detail(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
