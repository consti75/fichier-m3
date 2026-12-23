package io.github.consti75.fichierm3.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.consti75.fichierm3.Entry
import io.github.consti75.fichierm3.MainViewModel
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.RemoteFile
import io.github.consti75.fichierm3.duplicateGroups
import io.github.consti75.fichierm3.tr

/** So viele Dateien zeigen die Reiter „Größte“ und „Älteste“. */
private const val LIST_LIMIT = 300

/** Aufräumen: größte, doppelte und älteste Dateien des ganzen Kontos, mit Löschen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CleanupScreen(model: MainViewModel, snackbar: SnackbarHostState, onBack: () -> Unit) {
    val context = LocalContext.current
    val index by model.index.state.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var selected by remember(tab) { mutableStateOf(emptySet<String>()) }
    var confirm by remember { mutableStateOf(false) }
    val haze = rememberGlassHaze()
    LaunchedEffect(Unit) { model.refreshIndex() }

    val all = index.files.orEmpty()
    val largest = remember(all) { all.sortedByDescending { it.size }.take(LIST_LIMIT) }
    val oldest = remember(all) { all.filter { it.date.isNotBlank() }.sortedBy { it.date }.take(LIST_LIMIT) }
    val groups = remember(all) { duplicateGroups(all) }
    val chosen = remember(all, selected) { all.filter { it.url in selected } }
    fun toggle(f: RemoteFile) { selected = if (f.url in selected) selected - f.url else selected + f.url }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column(Modifier.fillMaxWidth().glassTopBar(haze)) {
                TopAppBar(
                    colors = glassTopBarColors(),
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.back)) } },
                    title = { Text(tr(R.string.cleanup)) },
                )
                Box(Modifier.padding(horizontal = 16.dp)) { IndexStatus(index, onRefresh = { model.refreshIndex(force = true) }) }
                PrimaryTabRow(selectedTabIndex = tab, containerColor = Color.Transparent, divider = {}) {
                    listOf(R.string.cleanup_largest, R.string.cleanup_duplicates, R.string.cleanup_oldest).forEachIndexed { i, label ->
                        Tab(selected = tab == i, onClick = { tab = i }, text = { Text(tr(label), maxLines = 1) })
                    }
                }
                if (index.loading || model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        bottomBar = {
            if (chosen.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)
                        .glassPanel(RoundedCornerShape(28.dp), tint = MaterialTheme.colorScheme.errorContainer).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "${tr(R.string.n_selected, chosen.size)} · ${context.size(chosen.sumOf { it.size })}",
                        Modifier.weight(1f).padding(start = 8.dp),
                    )
                    TextButton(onClick = { selected = emptySet() }) { Text(tr(R.string.cancel)) }
                    Button(
                        onClick = { confirm = true },
                        enabled = !model.busy,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    ) { Icon(Icons.Outlined.Delete, null); Text(tr(R.string.delete)) }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().glassSource(haze),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        ) {
            index.error?.let { item { InfoCard(Icons.Outlined.Delete, it) } }
            when {
                index.files == null -> Unit
                tab == 1 && groups.isEmpty() -> item { EmptyState(tr(R.string.cleanup_no_duplicates)) }
                all.isEmpty() -> item { EmptyState(tr(R.string.nothing_found)) }
            }
            if (tab == 1) {
                if (groups.isNotEmpty()) {
                    item(key = "sum") {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                tr(R.string.cleanup_wasted, context.size(groups.sumOf { it[0].size * (it.size - 1) })),
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            TextButton(onClick = { selected = groups.flatMap { g -> g.drop(1) }.mapTo(HashSet()) { it.url } }) {
                                Text(tr(R.string.cleanup_select_copies))
                            }
                        }
                    }
                }
                groups.forEach { g ->
                    item(key = "g" + g[0].url) {
                        Text(
                            tr(R.string.cleanup_group, g.size, context.size(g[0].size)),
                            Modifier.padding(start = 24.dp, top = 12.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    items(g, key = { it.url }) { f -> CleanupRow(f, f.url in selected) { toggle(f) } }
                }
            } else {
                items(if (tab == 0) largest else oldest, key = { it.url }) { f -> CleanupRow(f, f.url in selected) { toggle(f) } }
            }
        }
    }

    if (confirm) {
        ConfirmDialog(
            title = if (chosen.size == 1) tr(R.string.delete_one_q, chosen[0].name) else tr(R.string.delete_many_q, chosen.size),
            text = tr(R.string.delete_text) +
                // Alle Exemplare einer Datei ausgewählt: ausdrücklich warnen.
                if (groups.any { g -> g.all { it.url in selected } }) " " + tr(R.string.cleanup_all_copies) else "",
            confirm = tr(R.string.delete),
            destructive = true,
            onDismiss = { confirm = false },
            onConfirm = { confirm = false; model.delete(chosen.map { Entry.File(it) }) { selected = emptySet() } },
        )
    }
}

@Composable
private fun CleanupRow(file: RemoteFile, selected: Boolean, onToggle: () -> Unit) {
    val context = LocalContext.current
    ListItem(
        modifier = Modifier.clickable(onClick = onToggle),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { EntryIcon(Entry.File(file), false) },
        headlineContent = { Text(file.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text("${context.size(file.size)} · ${shortDate(file.date, withTime = false)}") },
        trailingContent = { Checkbox(checked = selected, onCheckedChange = { onToggle() }) },
    )
}
