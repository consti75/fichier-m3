package io.github.consti75.fichierm3.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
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
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import io.github.consti75.fichierm3.Entry
import io.github.consti75.fichierm3.FileInfo
import io.github.consti75.fichierm3.MainViewModel
import io.github.consti75.fichierm3.RemoteFile
import io.github.consti75.fichierm3.RemoteFolder
import io.github.consti75.fichierm3.SortOrder
import kotlinx.coroutines.launch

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

    BackHandler(enabled = selecting || searching || state.path.size > 1) {
        when {
            selecting -> model.clearSelection()
            searching -> { searching = false; model.setQuery("") }
            else -> model.back()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val persisted = uris.all { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.isSuccess
        }
        model.upload(uris, persistable = persisted)
    }

    fun copyLink(text: String) {
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Link", text)))
            snackbar.showSnackbar("Link kopiert")
        }
    }

    fun startIntent(intent: Intent) {
        try {
            context.startActivity(Intent.createChooser(intent, "Öffnen mit"))
        } catch (_: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar("Keine passende App installiert") }
        }
    }

    // Sortieren und Suchen
    val listing = state.listing
    val entries: List<Entry> = remember(listing, settings.sort, settings.sortDescending, state.query) {
        if (listing == null) return@remember emptyList()
        val q = state.query.trim().lowercase()
        val folders = listing.folders.filter { q.isEmpty() || q in it.name.lowercase() }
            .let { list ->
                val sorted = when (settings.sort) {
                    SortOrder.DATE -> list.sortedBy { it.created }
                    else -> list.sortedBy { it.name.lowercase() }
                }
                if (settings.sortDescending && settings.sort in setOf(SortOrder.NAME, SortOrder.DATE)) sorted.reversed() else sorted
            }
        val files = listing.files.filter { q.isEmpty() || q in it.name.lowercase() }
            .let { list ->
                val sorted = when (settings.sort) {
                    SortOrder.NAME -> list.sortedBy { it.name.lowercase() }
                    SortOrder.DATE -> list.sortedBy { it.date }
                    SortOrder.SIZE -> list.sortedBy { it.size }
                    SortOrder.TYPE -> list.sortedWith(compareBy({ it.extension }, { it.name.lowercase() }))
                }
                if (settings.sortDescending) sorted.reversed() else sorted
            }
        folders.map { Entry.Folder(it) } + files.map { Entry.File(it) }
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (selecting) {
                SelectionBar(
                    count = state.selection.size,
                    allowCopy = model.selectedEntries().all { it is Entry.File },
                    readOnly = state.inForeignShare,
                    onClose = model::clearSelection,
                    onSelectAll = { model.selectAll(entries) },
                    onDownload = { model.download(model.selectedEntries().filterIsInstance<Entry.File>().map { it.file }) },
                    onMove = { dialog = BrowserDialog.Move(model.selectedEntries()) },
                    onCopy = { dialog = BrowserDialog.Copy(model.selectedEntries()) },
                    onDelete = { dialog = BrowserDialog.Delete(model.selectedEntries()) },
                )
            } else {
                TopAppBar(
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    navigationIcon = {
                        if (searching) {
                            IconButton(onClick = { searching = false; model.setQuery("") }) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Suche schließen")
                            }
                        } else if (state.path.size > 1) {
                            IconButton(onClick = { model.back() }) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück")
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
                                placeholder = { Text("In diesem Ordner suchen") },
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
                                    state.current.name.ifEmpty { "Meine Dateien" },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (listing != null) {
                                    Text(
                                        "${listing.folders.size} Ordner · ${listing.files.size} Dateien",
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
                                IconButton(onClick = { model.setQuery("") }) { Icon(Icons.Outlined.Close, "Leeren") }
                            }
                        } else {
                            IconButton(onClick = { searching = true }) { Icon(Icons.Outlined.Search, "Suchen") }
                            SortMenu(
                                sort = settings.sort,
                                descending = settings.sortDescending,
                                onSort = { s -> model.settings.update { it.copy(sort = s) } },
                                onDescending = { d -> model.settings.update { it.copy(sortDescending = d) } },
                            )
                            IconButton(onClick = { model.settings.update { it.copy(grid = !it.grid) } }) {
                                Icon(
                                    if (settings.grid) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                                    if (settings.grid) "Liste" else "Raster",
                                )
                            }
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = !selecting && !state.inForeignShare && model.pendingShare.isEmpty(),
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                ExtendedFloatingActionButton(
                    onClick = { dialog = BrowserDialog.NewMenu },
                    icon = { Icon(Icons.Outlined.Add, null) },
                    text = { Text("Neu") },
                )
            }
        },
        bottomBar = {
            if (model.pendingShare.isNotEmpty()) {
                PendingShareBar(
                    count = model.pendingShare.size,
                    folder = state.current.name.ifEmpty { "Meine Dateien" },
                    enabled = !state.inForeignShare,
                    onUpload = model::uploadPendingShareHere,
                    onCancel = { model.shareIntoApp(emptyList()) },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.path.size > 1 && !searching) Breadcrumbs(state.path.map { it.name }, onClick = model::goTo)
            if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth()) else Spacer(Modifier.height(4.dp))

            PullToRefreshBox(
                isRefreshing = state.loading,
                onRefresh = model::refresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                val onClick: (Entry) -> Unit = { e ->
                    if (selecting) model.toggle(e)
                    else when (e) {
                        is Entry.Folder -> model.open(e.folder)
                        is Entry.File -> dialog = BrowserDialog.FileActions(e.file)
                    }
                }
                val onLongClick: (Entry) -> Unit = { e -> model.toggle(e) }
                val onMore: (Entry) -> Unit = { e ->
                    dialog = when (e) {
                        is Entry.Folder -> BrowserDialog.FolderActions(e.folder)
                        is Entry.File -> BrowserDialog.FileActions(e.file)
                    }
                }
                val header: @Composable () -> Unit = {
                    state.error?.let { ErrorCard(it, onRetry = model::refresh) }
                    if (state.inForeignShare) {
                        InfoCard(Icons.Outlined.FolderShared, "Freigabe von ${state.current.owner}. Nur lesen und herunterladen.")
                    }
                    if (listing != null && entries.isEmpty()) {
                        EmptyState(if (state.query.isNotBlank()) "Nichts gefunden" else "Dieser Ordner ist leer")
                    }
                }

                if (settings.grid) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(140.dp),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }) { Column { header() } }
                        items(entries, key = { it.key }, contentType = { if (it is Entry.Folder) 0 else 1 }) { e ->
                            GridTile(e, e.key in state.selection, { onClick(e) }, { onLongClick(e) })
                        }
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                        item { header() }
                        items(entries, key = { it.key }, contentType = { if (it is Entry.Folder) 0 else 1 }) { e ->
                            EntryRow(
                                entry = e,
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
        )
        BrowserDialog.NewFolder -> TextInputDialog(
            title = "Neuer Ordner",
            label = "Name",
            confirm = "Anlegen",
            onDismiss = { dialog = null },
            onConfirm = { dialog = null; model.createFolder(it) },
        )
        BrowserDialog.RemoteUpload -> RemoteUploadDialog(
            folderName = state.current.name.ifEmpty { "Meine Dateien" },
            onDismiss = { dialog = null },
            onConfirm = { dialog = null; model.remoteUpload(it) },
        )
        is BrowserDialog.Rename -> TextInputDialog(
            title = "Umbenennen",
            label = "Neuer Name",
            initial = d.entry.name,
            confirm = "Umbenennen",
            selectWithoutExtension = d.entry is Entry.File,
            onDismiss = { dialog = null },
            onConfirm = { dialog = null; model.rename(d.entry, it) },
        )
        is BrowserDialog.Delete -> {
            val folders = d.entries.count { it is Entry.Folder }
            ConfirmDialog(
                title = if (d.entries.size == 1) "„${d.entries[0].name}“ löschen?" else "${d.entries.size} Einträge löschen?",
                text = "Gelöschte Dateien lassen sich nicht wiederherstellen." +
                    if (folders > 0) " Ordner werden mit ihrem gesamten Inhalt gelöscht." else "",
                confirm = "Löschen",
                destructive = true,
                onDismiss = { dialog = null },
                onConfirm = { dialog = null; model.delete(d.entries) },
            )
        }
        is BrowserDialog.Move -> FolderPickerDialog(
            title = "Verschieben nach",
            confirm = "Hierher verschieben",
            excluded = d.entries.filterIsInstance<Entry.Folder>().map { it.folder.id }.toSet(),
            load = model::foldersOf,
            onDismiss = { dialog = null },
            onPick = { dialog = null; model.move(d.entries, it) },
        )
        is BrowserDialog.Copy -> FolderPickerDialog(
            title = "Kopieren nach",
            confirm = "Hierher kopieren",
            excluded = emptySet(),
            load = model::foldersOf,
            onDismiss = { dialog = null },
            onPick = { dialog = null; model.copy(d.entries, it) },
        )
        is BrowserDialog.FileActions -> FileSheet(
            file = d.file,
            readOnly = state.inForeignShare,
            onDismiss = { dialog = null },
            onDownload = { dialog = null; model.download(listOf(d.file)) },
            onPlay = { dialog = null; model.play(d.file, ::startIntent) },
            onShare = { dialog = null; shareText(context, d.file.name, d.file.url) },
            onCopyLink = { dialog = null; copyLink(d.file.url) },
            onDetails = { dialog = null; model.fileInfo(d.file) { dialog = BrowserDialog.Details(it) } },
            onRename = { dialog = BrowserDialog.Rename(Entry.File(d.file)) },
            onMove = { dialog = BrowserDialog.Move(listOf(Entry.File(d.file))) },
            onCopy = { dialog = BrowserDialog.Copy(listOf(Entry.File(d.file))) },
            onDelete = { dialog = BrowserDialog.Delete(listOf(Entry.File(d.file))) },
        )
        is BrowserDialog.FolderActions -> FolderSheet(
            folder = d.folder,
            readOnly = state.inForeignShare || d.folder.owner != null,
            onDismiss = { dialog = null },
            onOpen = { dialog = null; model.open(d.folder) },
            onShare = {
                dialog = null
                model.shareFolder(d.folder) { link -> shareText(context, d.folder.name, link) }
            },
            onRename = { dialog = BrowserDialog.Rename(Entry.Folder(d.folder)) },
            onMove = { dialog = BrowserDialog.Move(listOf(Entry.Folder(d.folder))) },
            onDelete = { dialog = BrowserDialog.Delete(listOf(Entry.Folder(d.folder))) },
        )
        is BrowserDialog.Details -> DetailsDialog(d.info, onDismiss = { dialog = null }, onCopy = { copyLink(it) })
    }
}

// ---------- Bausteine ----------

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
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Auswahl beenden") } },
        title = { Text("$count ausgewählt") },
        actions = {
            IconButton(onClick = onSelectAll) { Icon(Icons.Outlined.SelectAll, "Alle auswählen") }
            IconButton(onClick = onDownload) { Icon(Icons.Outlined.Download, "Herunterladen") }
            if (!readOnly) {
                IconButton(onClick = onMove) { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, "Verschieben") }
                if (allowCopy) IconButton(onClick = onCopy) { Icon(Icons.Outlined.ContentCopy, "Kopieren") }
                IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, "Löschen") }
            }
        },
    )
}

@Composable
private fun SortMenu(sort: SortOrder, descending: Boolean, onSort: (SortOrder) -> Unit, onDescending: (Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.AutoMirrored.Outlined.Sort, "Sortieren") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(
                SortOrder.NAME to "Name",
                SortOrder.DATE to "Datum",
                SortOrder.SIZE to "Größe",
                SortOrder.TYPE to "Dateityp",
            ).forEach { (s, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = { onSort(s); open = false },
                    trailingIcon = { if (s == sort) Icon(Icons.Outlined.CheckCircle, null) },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Absteigend") },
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
    selected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMore: () -> Unit,
) {
    val context = LocalContext.current
    ListItem(
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
        colors = ListItemDefaults.colors(
            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
        ),
        leadingContent = { EntryIcon(entry, selected) },
        headlineContent = { Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            val text = when (entry) {
                is Entry.Folder -> listOfNotNull(
                    entry.folder.owner?.let { "von $it" },
                    if (entry.folder.shared) "freigegeben" else null,
                    entry.folder.created.takeIf { it.isNotBlank() }?.let(::shortDate),
                ).joinToString(" · ").ifEmpty { "Ordner" }
                is Entry.File -> "${context.size(entry.file.size)} · ${shortDate(entry.file.date)}"
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val locked = (entry as? Entry.File)?.file?.hasPassword == true || (entry as? Entry.Folder)?.folder?.hasPassword == true
                if (locked) Icon(Icons.Outlined.Lock, "Passwort", Modifier.size(14.dp).padding(end = 2.dp))
                Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        trailingContent = {
            if (selecting) {
                Checkbox(checked = selected, onCheckedChange = { onClick() })
            } else {
                IconButton(onClick = onMore) { Icon(Icons.Outlined.MoreVert, "Mehr") }
            }
        },
    )
}

@Composable
private fun EntryIcon(entry: Entry, selected: Boolean, big: Boolean = false) {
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
        Modifier.size(size).background(tint.copy(alpha = 0.14f), MaterialTheme.shapes.medium),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(if (big) 32.dp else 24.dp), tint = tint) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridTile(entry: Entry, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().aspectRatio(1.6f), contentAlignment = Alignment.Center) {
                EntryIcon(entry, selected, big = true)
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
                    is Entry.Folder -> "Ordner"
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
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        modifier = Modifier.fillMaxWidth().padding(12.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message, Modifier.weight(1f))
            TextButton(onClick = onRetry) { Text("Erneut") }
        }
    }
}

@Composable
fun InfoCard(icon: ImageVector, text: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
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
        Box(Modifier.size(88.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Folder, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PendingShareBar(count: Int, folder: String, enabled: Boolean, onUpload: () -> Unit, onCancel: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, tonalElevation = 3.dp) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (count == 1) "1 Datei zum Hochladen" else "$count Dateien zum Hochladen",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                if (enabled) "Zielordner öffnen und dann „Hier hochladen“ tippen. Aktuell: $folder"
                else "In fremde Freigaben kann nicht hochgeladen werden.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onUpload, enabled = enabled) {
                    Icon(Icons.Outlined.CloudUpload, null, Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Hier hochladen")
                }
                OutlinedButton(onClick = onCancel) { Text("Abbrechen") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewSheet(onDismiss: () -> Unit, onUpload: () -> Unit, onFolder: () -> Unit, onRemote: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text("Hinzufügen", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            SheetAction(Icons.Outlined.UploadFile, "Dateien hochladen", "Eine oder mehrere Dateien vom Gerät", onUpload)
            SheetAction(Icons.Outlined.CreateNewFolder, "Neuer Ordner", null, onFolder)
            SheetAction(Icons.Outlined.Public, "Remote-Upload", "1fichier lädt Dateien von einer Web-Adresse", onRemote)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FileSheet(
    file: RemoteFile,
    readOnly: Boolean,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
    onDetails: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = 24.dp)) {
            ListItem(
                leadingContent = { EntryIcon(Entry.File(file), false) },
                headlineContent = { Text(file.name, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text("${context.size(file.size)} · ${shortDate(file.date)}") },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            SheetAction(Icons.Outlined.CloudDownload, "Herunterladen", "In „Download/Fichier M3“", onDownload)
            if (file.isVideo || file.isAudio) {
                SheetAction(Icons.Outlined.PlayCircle, "Abspielen", "Im externen Player streamen (z. B. VLC)", onPlay)
            }
            SheetAction(Icons.Outlined.Share, "Link teilen", null, onShare)
            SheetAction(Icons.Outlined.Link, "Link kopieren", null, onCopyLink)
            SheetAction(Icons.Outlined.Info, "Details", null, onDetails)
            if (!readOnly) {
                SheetAction(Icons.Outlined.DriveFileRenameOutline, "Umbenennen", null, onRename)
                SheetAction(Icons.AutoMirrored.Outlined.DriveFileMove, "Verschieben", null, onMove)
                SheetAction(Icons.Outlined.ContentCopy, "Kopieren", null, onCopy)
                SheetAction(Icons.Outlined.Delete, "Löschen", null, onDelete, destructive = true)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderSheet(
    folder: RemoteFolder,
    readOnly: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = 24.dp)) {
            ListItem(
                leadingContent = { EntryIcon(Entry.Folder(folder), false) },
                headlineContent = { Text(folder.name, fontWeight = FontWeight.SemiBold) },
                supportingContent = { folder.owner?.let { Text("Freigabe von $it") } },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            SheetAction(Icons.Outlined.Folder, "Öffnen", null, onOpen)
            if (!readOnly) {
                SheetAction(Icons.Outlined.Share, "Freigeben und Link teilen", "Jeder mit dem Link sieht den Ordner", onShare)
                SheetAction(Icons.Outlined.DriveFileRenameOutline, "Umbenennen", null, onRename)
                SheetAction(Icons.AutoMirrored.Outlined.DriveFileMove, "Verschieben", null, onMove)
                SheetAction(Icons.Outlined.Delete, "Löschen", "Mit gesamtem Inhalt", onDelete, destructive = true)
            }
        }
    }
}

@Composable
private fun SheetAction(icon: ImageVector, title: String, subtitle: String?, onClick: () -> Unit, destructive: Boolean = false) {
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
        title = { Text("Details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Detail("Name", info.name)
                Detail("Größe", "${context.size(info.size)} (${"%,d".format(info.size)} Bytes)")
                Detail("Typ", info.contentType.ifBlank { "unbekannt" })
                Detail("Hochgeladen", shortDate(info.date))
                if (info.path.isNotBlank()) Detail("Ordner", info.path)
                if (info.description.isNotBlank()) Detail("Beschreibung", info.description)
                Detail("Passwortschutz", if (info.hasPassword) "ja" else "nein")
                if (info.checksum.isNotBlank()) Detail("Prüfsumme", info.checksum)
                Detail("Link", info.url)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Schließen") } },
        dismissButton = { TextButton(onClick = { onCopy(info.url) }) { Text("Link kopieren") } },
    )
}

@Composable
private fun Detail(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
