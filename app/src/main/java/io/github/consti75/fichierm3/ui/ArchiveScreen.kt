package io.github.consti75.fichierm3.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.RemoteFile
import io.github.consti75.fichierm3.reader.ArchiveItem
import io.github.consti75.fichierm3.reader.Archives
import io.github.consti75.fichierm3.reader.ReadKind
import io.github.consti75.fichierm3.reader.ReaderState
import io.github.consti75.fichierm3.reader.isPage
import io.github.consti75.fichierm3.reader.pageOrder
import io.github.consti75.fichierm3.reader.single
import io.github.consti75.fichierm3.reader.unpack
import io.github.consti75.fichierm3.reader.unpackToDownloads
import io.github.consti75.fichierm3.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Was in einem Ordner des Archivs liegt. */
internal class ArchiveFolder(val folders: List<Pair<String, Int>>, val files: List<ArchiveItem>)

internal fun folderOf(items: List<ArchiveItem>, path: String): ArchiveFolder {
    val prefix = if (path.isEmpty()) "" else "$path/"
    val counts = LinkedHashMap<String, Int>()
    val files = ArrayList<ArchiveItem>()
    for (i in items) {
        if (!i.path.startsWith(prefix) || i.path.length == prefix.length) continue
        val rest = i.path.substring(prefix.length)
        val name = rest.substringBefore('/')
        // Viele Archive nennen ihre Ordner nicht eigens
        if (rest.contains('/')) counts[name] = (counts[name] ?: 0) + if (i.folder) 0 else 1
        else if (i.folder) counts.putIfAbsent(name, 0)
        else files += i
    }
    return ArchiveFolder(counts.toList().sortedNaturally { it.first }, files.sortedNaturally { it.name })
}

/** In ein Archiv hineinschauen, ohne es zu entpacken. */
@Composable
internal fun ArchiveScreen(state: ReaderState, actions: ReaderActions) {
    val context = LocalContext.current
    Loaded(state, actions, {
        state.listing ?: withContext(Dispatchers.IO) { state.source.descriptor(context).use { Archives.list(it, state.source.single) { n -> state.found = n } } }.also { state.listing = it }
    }) { ArchiveList(state, it.items, it.cut, actions) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArchiveList(state: ReaderState, items: List<ArchiveItem>, cut: Boolean, actions: ReaderActions) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haze = rememberGlassHaze()
    val shown = remember(state.path) { folderOf(items, state.path) }
    val images = remember(shown) { shown.files.filter { isPage(it.path) && !it.locked }.pageOrder { it.path } }
    var menu by remember { mutableStateOf<ArchiveItem?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var doing by remember { mutableStateOf("") }
    var progress by remember { mutableFloatStateOf(0f) }
    // Alles gesperrt? Gleich sagen, nicht erst beim Antippen
    var problem by remember { mutableStateOf(if (items.any { it.locked } && items.all { it.locked || it.folder }) tr(R.string.reader_locked) else null) }

    fun work(text: String, block: suspend () -> Unit) {
        if (job != null) return
        doing = text
        progress = 0f
        problem = null
        job = scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                problem = readError(e)
            } finally {
                job = null
            }
        }
    }
    fun open(item: ArchiveItem, outside: Boolean = false) {
        if (item.locked) { problem = tr(R.string.reader_locked); return }
        if (!outside && isPage(item.path)) return actions.onOpen(ReaderState(ReadKind.COMIC, state.source, images = images, start = images.indexOf(item).coerceAtLeast(0)))
        work(item.name) {
            val file = unpack(context, state.source, item) { progress = it }
            val kind = if (outside || RemoteFile(item.name, item.size, "", "").let { it.isVideo || it.isAudio }) null else ReadKind.of(item.name)
            if (kind != null) actions.onOpen(ReaderState(kind, file)) else openExternally(context, file)
        }
    }
    fun save(list: List<ArchiveItem>, folder: String?) = work(tr(R.string.archive_saving)) {
        val total = list.count { !it.folder && !it.locked }.coerceAtLeast(1)
        unpackToDownloads(context, state.source, list, folder) { progress = it.toFloat() / total }
        toast(context, tr(R.string.archive_saved))
    }

    BackHandler { if (job != null) job?.cancel() else if (state.path.isNotEmpty()) state.path = state.path.substringBeforeLast('/', "") else actions.onClose() }
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    modifier = Modifier.glassTopBar(haze),
                    colors = glassTopBarColors(),
                    navigationIcon = {
                        IconButton(onClick = { if (state.path.isEmpty()) actions.onClose() else state.path = state.path.substringBeforeLast('/', "") }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.back)) }
                    },
                    title = {
                        Column {
                            Text(state.path.substringAfterLast('/').ifEmpty { state.source.name }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val sum = items.sumOf { it.size.coerceAtLeast(0) }
                            Text(
                                if (state.path.isEmpty()) tr(R.string.archive_info, items.count { !it.folder }, context.size(sum)) else state.source.name + "/" + state.path,
                                maxLines = 1, overflow = TextOverflow.StartEllipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )
            },
        ) { padding ->
            LazyColumn(
                Modifier.fillMaxSize().glassSource(haze),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 24.dp),
            ) {
                item {
                    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (images.size > 1) FilledTonalButton(onClick = { open(images[0]) }) {
                            Icon(Icons.Outlined.Image, null, Modifier.size(18.dp))
                            Text(tr(R.string.archive_images, images.size), Modifier.padding(start = 8.dp), maxLines = 1)
                        }
                        if (items.any { !it.folder && !it.locked }) FilledTonalButton(onClick = {
                            val base = state.source.name.substringBeforeLast('.').removeSuffix(".tar")
                            save(if (state.path.isEmpty()) items else items.filter { it.path.startsWith(state.path + "/") }, base)
                        }) {
                            Icon(Icons.Outlined.Unarchive, null, Modifier.size(18.dp))
                            Text(tr(R.string.archive_save_all), Modifier.padding(start = 8.dp), maxLines = 1)
                        }
                    }
                }
                if (cut) item { Text(tr(R.string.archive_cut), Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error) }
                problem?.let { p -> item { Text(p, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error) } }
                if (shown.files.isEmpty() && shown.folders.isEmpty()) item { Text(tr(R.string.archive_empty), Modifier.padding(16.dp)) }
                items(shown.folders, key = { "d" + it.first }) { (name, count) ->
                    ItemRow(name, tr(R.string.archive_count, count), { Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.primary) }, onClick = { state.path = if (state.path.isEmpty()) name else state.path + "/" + name })
                }
                items(shown.files, key = { it.index }) { f ->
                    val file = remember(f) { RemoteFile(f.name, f.size, "", "") }
                    ItemRow(
                        f.name, if (f.size >= 0) context.size(f.size) else "",
                        { if (f.locked) Icon(Icons.Outlined.Lock, tr(R.string.reader_locked)) else Icon(fileIcon(file), null, tint = fileTint(file)) },
                        onMore = { menu = f }, onClick = { open(f) },
                    )
                }
                item { Box(Modifier.navigationBarsPadding()) }
            }
        }
        if (job != null) Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).pointerInput(Unit) { detectTapGestures { } },
            contentAlignment = Alignment.Center,
        ) {
            Card(Modifier.padding(32.dp)) {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (progress > 0f) CircularProgressIndicator(progress = { progress }) else CircularProgressIndicator()
                    Text(doing, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = { job?.cancel() }) { Text(tr(R.string.cancel)) }
                }
            }
        }
    }
    menu?.let { f ->
        AppMenu(onDismiss = { menu = null }) {
            MenuHeader(f.name, if (f.size >= 0) context.size(f.size) else null) { Icon(fileIcon(RemoteFile(f.name, f.size, "", "")), null) }
            MenuItem(Icons.Outlined.SaveAlt, tr(R.string.archive_save)) { menu = null; save(listOf(f), null) }
            MenuItem(Icons.AutoMirrored.Outlined.OpenInNew, tr(R.string.reader_external)) { menu = null; open(f, outside = true) }
        }
    }
}

@Composable
private fun ItemRow(name: String, sub: String, icon: @Composable () -> Unit, onMore: (() -> Unit)? = null, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)).clickable(onClick = onClick).padding(start = 16.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    icon()
    Column(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 6.dp)) {
        Text(name, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (onMore != null) IconButton(onClick = onMore) { Icon(Icons.Outlined.MoreVert, tr(R.string.more)) }
}
