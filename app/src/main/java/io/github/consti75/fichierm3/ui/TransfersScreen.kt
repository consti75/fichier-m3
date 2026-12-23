package io.github.consti75.fichierm3.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.consti75.fichierm3.MainViewModel
import io.github.consti75.fichierm3.transfer.CheckResult
import io.github.consti75.fichierm3.transfer.Transfer
import io.github.consti75.fichierm3.transfer.TransferKind
import io.github.consti75.fichierm3.transfer.TransferStatus
import io.github.consti75.fichierm3.transfer.remoteFile
import kotlinx.coroutines.launch
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.reader.ReaderState
import androidx.core.net.toUri
import io.github.consti75.fichierm3.tr

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransfersScreen(model: MainViewModel, snackbar: SnackbarHostState, onShowFiles: () -> Unit = {}) {
    val real by model.transfers.store.items.collectAsState()
    val demo by model.demo.collectAsState()
    val all = if (demo) io.github.consti75.fichierm3.Demo.transfers else real
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val kind = if (tab == 1) TransferKind.UPLOAD else TransferKind.DOWNLOAD
    val items = remember(all, kind) {
        all.filter { it.kind == kind }.sortedWith(compareBy<Transfer> { it.status.finished }.thenByDescending { it.created })
    }
    val screenHaze = rememberGlassHaze()

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column(Modifier.fillMaxWidth().glassTopBar(screenHaze)) {
                TopAppBar(
                    colors = glassTopBarColors(),
                    title = { Text(tr(R.string.transfers)) },
                    actions = {
                        if (tab < 2) {
                            val anyActive = items.any { !it.status.finished && it.status != TransferStatus.PAUSED }
                            val anyPaused = items.any { it.status == TransferStatus.PAUSED || it.status == TransferStatus.FAILED }
                            if (anyActive) IconButton(onClick = { model.transfers.pauseAll(kind) }) { Icon(Icons.Outlined.Pause, tr(R.string.pause_all)) }
                            if (anyPaused) IconButton(onClick = { model.transfers.resumeAll(kind) }) { Icon(Icons.Outlined.PlayArrow, tr(R.string.resume_all)) }
                            if (items.any { it.status.finished }) {
                                IconButton(onClick = { model.transfers.clearFinished(kind) }) { Icon(Icons.Outlined.ClearAll, tr(R.string.clear_finished)) }
                            }
                        } else {
                            IconButton(onClick = model::loadRemoteUploads) { Icon(Icons.Outlined.Refresh, tr(R.string.refresh)) }
                        }
                    },
                )
                PrimaryTabRow(
                    selectedTabIndex = tab,
                    containerColor = Color.Transparent,
                    divider = {},
                ) {
                    val activeDown = all.count { it.kind == TransferKind.DOWNLOAD && !it.status.finished }
                    val activeUp = all.count { it.kind == TransferKind.UPLOAD && !it.status.finished }
                    TabWithBadge(tab == 0, tr(R.string.downloads), Icons.Outlined.CloudDownload, activeDown) { tab = 0 }
                    TabWithBadge(tab == 1, tr(R.string.uploads), Icons.Outlined.CloudUpload, activeUp) { tab = 1 }
                    TabWithBadge(tab == 2, tr(R.string.remote), Icons.Outlined.Public, 0) { tab = 2 }
                }
            }
        },
        bottomBar = {
            val barSpace = LocalBottomBarSpace.current
            if (barSpace > 0.dp) Spacer(Modifier.navigationBarsPadding().height(barSpace))
        },
    ) { padding ->
        val topPad = padding.calculateTopPadding()
        val bottomPad = padding.calculateBottomPadding()
        Box(Modifier.fillMaxSize().glassSource(screenHaze)) {
            if (tab == 2) {
                RemoteList(model, topPad, bottomPad)
            } else if (items.isEmpty()) {
                EmptyTransfers(
                    if (kind == TransferKind.DOWNLOAD) tr(R.string.no_downloads) else tr(R.string.no_uploads),
                    topPad,
                    bottomPad,
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = topPad + 12.dp, bottom = bottomPad + 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(items, key = { it.id }) { TransferCard(it, items, model, snackbar, onShowFiles) }
                }
            }
        }
    }
}

@Composable
private fun TabWithBadge(selected: Boolean, text: String, icon: ImageVector, count: Int, onClick: () -> Unit) {
    Tab(
        selected = selected,
        onClick = onClick,
        text = { Text(text) },
        icon = {
            BadgedBox(badge = { if (count > 0) Badge { Text("$count") } }) { Icon(icon, null) }
        },
    )
}

@Composable
private fun TransferCard(t: Transfer, all: List<Transfer>, model: MainViewModel, snackbar: SnackbarHostState, onShowFiles: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = model.transfers
    val shape = RoundedCornerShape(24.dp)
    var menu by remember { mutableStateOf(false) }
    fun start(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar(tr(R.string.no_app)) }
        }
    }
    // Antippen öffnet Fertiges: Downloads vom Gerät, Uploads direkt vom Server.
    val local = remember(t.id, t.status, t.check) { if (t.kind == TransferKind.DOWNLOAD && t.status == TransferStatus.DONE && t.check != CheckResult.BAD) manager.openIntent(t) else null }
    val remote = t.remoteFile()
    val open: (() -> Unit)? = when {
        remote != null -> ({ model.openUpload(t, all) { start(Intent.createChooser(it, tr(R.string.open_with))) } })
        local != null -> {
            val reader = remember(t.id) { t.localUri?.let { ReaderState.of(t.name, t.total, it.toUri()) } }
            if (reader != null) ({ model.readers.add(reader) }) else ({ start(local) })
        }
        else -> null
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = shape,
        modifier = Modifier.fillMaxWidth().glassPanel(shape).clip(shape).then(if (open != null) Modifier.clickable(onClickLabel = tr(R.string.open), onClick = open) else Modifier),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusIcon(t)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(t.name, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        statusLine(context, t),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (t.status == TransferStatus.FAILED || t.check == CheckResult.BAD) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                when (t.status) {
                    TransferStatus.RUNNING, TransferStatus.QUEUED ->
                        IconButton(onClick = { manager.pause(t.id) }) { Icon(Icons.Outlined.Pause, tr(R.string.pause)) }
                    TransferStatus.PAUSED, TransferStatus.FAILED ->
                        IconButton(onClick = { manager.resume(t.id) }) {
                            Icon(if (t.status == TransferStatus.FAILED) Icons.Outlined.Refresh else Icons.Outlined.PlayArrow, tr(R.string.resume))
                        }
                    TransferStatus.DONE -> when (t.kind) {
                        TransferKind.DOWNLOAD -> if (t.check == CheckResult.BAD) {
                            IconButton(onClick = { manager.downloadAgain(t) }) { Icon(Icons.Outlined.Refresh, tr(R.string.check_again)) }
                        } else if (open != null) IconButton(onClick = open) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, tr(R.string.open)) }
                        TransferKind.UPLOAD -> if (open != null) IconButton(onClick = open) {
                            Icon(
                                when {
                                    remote?.isVideo == true || remote?.isAudio == true -> Icons.Outlined.PlayCircle
                                    remote?.isImage == true -> Icons.Outlined.Image
                                    else -> Icons.AutoMirrored.Outlined.OpenInNew
                                },
                                tr(R.string.open),
                            )
                        }
                    }
                    TransferStatus.CANCELED -> Unit
                }
                if (remote != null) {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, tr(R.string.more)) }
                } else IconButton(onClick = {
                    if (t.status.finished) manager.remove(t.id) else manager.cancel(t.id)
                }) { Icon(Icons.Outlined.Close, if (t.status.finished) tr(R.string.remove) else tr(R.string.cancel)) }
            }
            if (!t.status.finished) {
                if (t.status == TransferStatus.RUNNING && t.total > 0) {
                    LinearProgressIndicator(progress = { t.progress }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp))
                } else if (t.status == TransferStatus.RUNNING) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp))
                } else if (t.total > 0) {
                    LinearProgressIndicator(
                        progress = { t.progress },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp),
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
    }
    if (menu && remote != null) AppMenu({ menu = false }) {
        MenuItem(Icons.AutoMirrored.Outlined.OpenInNew, tr(R.string.open)) { menu = false; open?.invoke() }
        MenuItem(Icons.Outlined.Folder, tr(R.string.show_folder)) { menu = false; model.openFolderOf(remote, onShowFiles) }
        MenuItem(Icons.Outlined.Share, tr(R.string.share_link)) { menu = false; shareText(context, t.name, remote.url) }
        MenuItem(Icons.Outlined.Link, tr(R.string.copy_link)) {
            menu = false
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(t.name, remote.url))
            scope.launch { snackbar.showSnackbar(tr(R.string.link_copied)) }
        }
        MenuItem(Icons.Outlined.CloudDownload, tr(R.string.download)) { menu = false; model.downloadFiles(listOf(remote)) }
        MenuDivider()
        MenuItem(Icons.Outlined.Close, tr(R.string.remove_from_list), tr(R.string.remove_from_list_sub)) { menu = false; manager.remove(t.id) }
    }
}

@Composable
private fun StatusIcon(t: Transfer) {
    val (icon, color) = when (t.status) {
        TransferStatus.DONE -> Icons.Outlined.CheckCircle to MaterialTheme.colorScheme.primary
        TransferStatus.FAILED -> Icons.Outlined.ErrorOutline to MaterialTheme.colorScheme.error
        TransferStatus.PAUSED -> Icons.Outlined.PauseCircle to MaterialTheme.colorScheme.outline
        TransferStatus.QUEUED -> Icons.Outlined.Schedule to MaterialTheme.colorScheme.outline
        TransferStatus.CANCELED -> Icons.Outlined.Close to MaterialTheme.colorScheme.outline
        TransferStatus.RUNNING -> (if (t.kind == TransferKind.DOWNLOAD) Icons.Outlined.CloudDownload else Icons.Outlined.CloudUpload) to
            MaterialTheme.colorScheme.tertiary
    }
    Box(
        Modifier
            .size(40.dp)
            .background(color.copy(alpha = 0.16f), MaterialTheme.shapes.medium)
            .border(GlassBarDefaults.EdgeWidth, color.copy(alpha = 0.28f), MaterialTheme.shapes.medium),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = color)
    }
}

private fun statusLine(context: android.content.Context, t: Transfer): String {
    val sizes = if (t.total > 0) tr(R.string.x_of_y, context.size(t.done), context.size(t.total)) else context.size(t.done)
    return when (t.status) {
        TransferStatus.QUEUED -> "${tr(R.string.waiting)} · $sizes"
        TransferStatus.RUNNING -> buildString {
            append(sizes)
            if (t.total > 0) append(" · ${(t.progress * 100).toInt()} %")
            if (t.speed > 0) {
                append(" · ${context.size(t.speed)}/s")
                if (t.total > 0) {
                    val secs = (t.total - t.done) / t.speed
                    append(" · " + tr(R.string.remaining, duration(secs)))
                }
            }
        }
        TransferStatus.PAUSED -> "${tr(R.string.paused)} · $sizes"
        TransferStatus.DONE -> context.size(t.total.coerceAtLeast(t.done)) +
            if (t.kind == TransferKind.UPLOAD) " · " + tr(R.string.in_folder, t.folderName) else " · " + tr(R.string.in_downloads) + when (t.check) {
                CheckResult.OK -> " · " + tr(R.string.check_ok)
                CheckResult.RUNNING -> " · " + tr(R.string.check_running)
                CheckResult.BAD -> " · " + tr(R.string.check_bad)
                CheckResult.NONE -> ""
            }
        TransferStatus.FAILED -> tr(R.string.error_x, t.error ?: tr(R.string.unknown))
        TransferStatus.CANCELED -> tr(R.string.canceled)
    }
}

private fun duration(secs: Long): String = when {
    secs < 60 -> "$secs s"
    secs < 3600 -> "${secs / 60} min"
    else -> "${secs / 3600} h ${(secs % 3600) / 60} min"
}

@Composable
private fun EmptyTransfers(text: String, topPad: Dp, bottomPad: Dp) {
    Box(Modifier.fillMaxSize().padding(top = topPad, bottom = bottomPad), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(88.dp).glassPanel(CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.CloudDownload, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RemoteList(model: MainViewModel, topPad: Dp, bottomPad: Dp) {
    LaunchedEffect(Unit) { if (model.remoteUploads == null) model.loadRemoteUploads() }
    val list = model.remoteUploads
    val refreshing = model.busy && list == null
    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = model::loadRemoteUploads,
        state = pullState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = refreshing,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = topPad),
            )
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = topPad + 8.dp, bottom = bottomPad + 8.dp)) {
            item {
                InfoCard(
                    Icons.Outlined.Public,
                    tr(R.string.remote_info),
                )
            }
            if (list != null && list.isEmpty()) item { EmptyState(tr(R.string.no_remote)) }
            items(list.orEmpty(), key = { it.id }) { r ->
                ListItem(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).glassPanel(MaterialTheme.shapes.large),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = {
                        Icon(
                            if (r.executed.isNotBlank()) Icons.Outlined.CheckCircle else Icons.Outlined.Schedule,
                            null,
                            tint = if (r.executed.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        )
                    },
                    headlineContent = { Text(tr(R.string.job_n, r.id.toString())) },
                    supportingContent = {
                        Text(
                            tr(R.string.requested_at, shortDate(r.requested)) +
                                if (r.executed.isNotBlank()) "\n" + tr(R.string.done_at, shortDate(r.executed)) else "\n" + tr(R.string.waiting_execution),
                        )
                    },
                )
            }
            if (list == null) item {
                TextButton(onClick = model::loadRemoteUploads, modifier = Modifier.padding(16.dp)) { Text(tr(R.string.load)) }
            }
        }
    }
}
