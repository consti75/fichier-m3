package io.github.consti75.fichierm3.ui

import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.consti75.fichierm3.Entry
import io.github.consti75.fichierm3.MainViewModel
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.findLinks
import io.github.consti75.fichierm3.tr

/** Fremde 1fichier-Links einfügen: prüfen, herunterladen oder ins eigene Konto kopieren. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinksScreen(model: MainViewModel, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val initial = model.linksText ?: return
    var text by rememberSaveable(initial) { mutableStateOf(initial) }
    var password by remember { mutableStateOf("") }
    var off by remember(model.linkItems.size) { mutableStateOf(emptySet<String>()) }
    var picking by remember { mutableStateOf(false) }
    val haze = rememberGlassHaze()
    val found = remember(text) { findLinks(text) }
    val usable = model.linkItems.filter { it.ok == true }
    val chosen = usable.filter { it.url !in off }
    BackHandler(onBack = model::closeLinks)
    // Aus dem Teilen-Menü oder per Link geöffnet: gleich prüfen.
    LaunchedEffect(initial) { if (found.isNotEmpty() && model.linkItems.isEmpty()) model.checkLinks(found, null) }

    Surface(Modifier.fillMaxSize()) {
        GlassBackdrop(Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(snackbar) },
                topBar = {
                    Column(Modifier.fillMaxWidth().glassTopBar(haze)) {
                        TopAppBar(
                            colors = glassTopBarColors(),
                            navigationIcon = { IconButton(onClick = model::closeLinks) { Icon(Icons.Outlined.Close, tr(R.string.close)) } },
                            title = { Text(tr(R.string.links_title)) },
                        )
                        if (model.task != null || model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                },
                bottomBar = {
                    if (chosen.isNotEmpty()) {
                        Column(
                            Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)
                                .glassPanel(RoundedCornerShape(28.dp)).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("${tr(R.string.n_selected, chosen.size)} · ${context.size(chosen.sumOf { it.size })}")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { model.downloadLinks(chosen, password) }, Modifier.weight(1f), enabled = model.task == null) {
                                    Icon(Icons.Outlined.CloudDownload, null)
                                    Text(tr(R.string.download), Modifier.padding(start = 6.dp), maxLines = 1)
                                }
                                OutlinedButton(onClick = { picking = true }, Modifier.weight(1f), enabled = !model.busy) {
                                    Icon(Icons.Outlined.ContentCopy, null)
                                    Text(tr(R.string.links_copy), Modifier.padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                },
            ) { padding ->
                LazyColumn(
                    Modifier.fillMaxSize().glassSource(haze).imePadding(),
                    contentPadding = PaddingValues(top = padding.calculateTopPadding() + 12.dp, bottom = padding.calculateBottomPadding() + 24.dp),
                ) {
                    item {
                        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(tr(R.string.links_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(
                                value = text,
                                onValueChange = { text = it },
                                label = { Text(tr(R.string.links_field)) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp, max = 220.dp),
                                trailingIcon = {
                                    IconButton(onClick = {
                                        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                                        val pasted = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(context).toString() else ""
                                        if (pasted.isNotBlank()) text = (text.trimEnd() + "\n" + pasted).trim()
                                    }) { Icon(Icons.Outlined.ContentPaste, tr(R.string.links_paste)) }
                                },
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text(tr(R.string.links_password)) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = { model.checkLinks(found, password) },
                                enabled = found.isNotEmpty() && model.task == null,
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(tr(R.string.links_check, found.size)) }
                        }
                    }
                    items(model.linkItems, key = { it.url }) { l ->
                        val on = l.ok == true && l.url !in off
                        fun toggle() { if (l.ok == true) off = if (l.url in off) off - l.url else off + l.url }
                        ListItem(
                            modifier = Modifier.clickable { toggle() },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = {
                                if (l.ok == false) Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
                                else EntryIcon(Entry.File(l.file), false)
                            },
                            headlineContent = { Text(l.name.ifEmpty { l.url }, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Text(
                                    l.error ?: if (l.ok == null) tr(R.string.links_checking) else context.size(l.size),
                                    color = if (l.error != null) MaterialTheme.colorScheme.error else Color.Unspecified,
                                )
                            },
                            trailingContent = { if (l.ok == true) Checkbox(on, { toggle() }) },
                        )
                    }
                }
            }
        }
    }

    if (picking) {
        FolderPickerDialog(
            title = tr(R.string.copy_to),
            confirm = tr(R.string.copy_here),
            excluded = emptySet(),
            load = model::foldersOf,
            onDismiss = { picking = false },
            onPick = { picking = false; model.copyLinks(chosen, password, it) },
        )
    }
}
