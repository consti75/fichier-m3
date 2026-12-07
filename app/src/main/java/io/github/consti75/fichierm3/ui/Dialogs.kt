package io.github.consti75.fichierm3.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.consti75.fichierm3.FolderRef
import io.github.consti75.fichierm3.Listing
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.RemoteFolder
import io.github.consti75.fichierm3.UserShare
import io.github.consti75.fichierm3.tr

/** Dialog mit einem Textfeld (neuer Ordner, Umbenennen). Bei Dateien wird der Name ohne Endung markiert. */
@Composable
fun TextInputDialog(
    title: String,
    label: String,
    initial: String = "",
    confirm: String = tr(R.string.ok),
    selectWithoutExtension: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val end = if (selectWithoutExtension && initial.contains('.')) initial.lastIndexOf('.') else initial.length
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, end))) }
    val focus = remember { FocusRequester() }
    val valid = value.text.isNotBlank() && value.text.none { it in "/\\<>:\"|?*" }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                singleLine = true,
                isError = value.text.isNotEmpty() && !valid,
                supportingText = if (value.text.isNotEmpty() && !valid) {
                    { Text(tr(R.string.invalid_chars)) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value.text.trim()) }, enabled = valid && value.text.trim() != initial) {
                Text(confirm)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.cancel)) } },
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    destructive: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirm, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.cancel)) } },
    )
}

/** Remote-Upload: mehrere Links, einer pro Zeile. */
@Composable
fun RemoteUploadDialog(folderName: String, onDismiss: () -> Unit, onConfirm: (List<String>) -> Unit) {
    var text by remember { mutableStateOf("") }
    val urls = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val valid = urls.isNotEmpty() && urls.all { it.startsWith("http://") || it.startsWith("https://") || it.startsWith("ftp://") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.remote_upload)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr(R.string.remote_upload_text, folderName), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(tr(R.string.links)) },
                    minLines = 3,
                    maxLines = 8,
                    isError = urls.isNotEmpty() && !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(urls) }, enabled = valid) { Text(tr(R.string.request)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.cancel)) } },
    )
}

/** Passwort für eine oder mehrere Dateien setzen oder entfernen. */
@Composable
fun PasswordDialog(name: String, hasPassword: Boolean, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var pass by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    val valid = pass.length >= 6
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.password_title, name), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr(R.string.password_text), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text(tr(R.string.password)) },
                    singleLine = true,
                    isError = pass.isNotEmpty() && !valid,
                    supportingText = { Text(tr(R.string.password_min)) },
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { show = !show }) {
                            Icon(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, tr(R.string.show))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (hasPassword) {
                    OutlinedButton(onClick = { onConfirm("") }, modifier = Modifier.fillMaxWidth()) {
                        Text(tr(R.string.password_remove), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(pass) }, enabled = valid) { Text(tr(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.cancel)) } },
    )
}

/** Beschreibung einer Datei bearbeiten (erscheint auf der Download-Seite). */
@Composable
fun DescriptionDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.description_edit)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(tr(R.string.description)) },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(text.trim()) }) { Text(tr(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.cancel)) } },
    )
}

/**
 * Ordner freigeben: öffentlicher Link (optional mit Passwort) und Freigaben für andere
 * 1fichier-Nutzer. Bestehende Nutzer-Freigaben kann die API nicht auslesen; sie bleiben
 * unverändert, solange hier niemand eingetragen wird.
 */
@Composable
fun ShareFolderDialog(
    folder: RemoteFolder,
    onDismiss: () -> Unit,
    onConfirm: (public: Boolean, password: String?, users: List<UserShare>) -> Unit,
) {
    var public by remember { mutableStateOf(true) }
    var pass by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var write by remember { mutableStateOf(false) }
    var hide by remember { mutableStateOf(false) }
    val users = remember { mutableStateListOf<UserShare>() }
    val passValid = pass.isEmpty() || pass.length >= 6
    val emailValid = email.contains('@') && email.contains('.')

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.share_title, folder.name), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr(R.string.share_public), style = MaterialTheme.typography.titleSmall)
                        Text(tr(R.string.share_public_text), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = public, onCheckedChange = { public = it })
                }
                if (public) {
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text(tr(R.string.password_optional)) },
                        singleLine = true,
                        isError = !passValid,
                        supportingText = { Text(tr(R.string.password_min)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                HorizontalDivider()
                Text(tr(R.string.share_users), style = MaterialTheme.typography.titleSmall)
                Text(tr(R.string.share_users_text), style = MaterialTheme.typography.bodySmall)
                users.forEach { u ->
                    ListItem(
                        leadingContent = { Icon(Icons.Outlined.Person, null) },
                        headlineContent = { Text(u.email, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            Text(
                                listOfNotNull(
                                    if (u.write) tr(R.string.share_write) else tr(R.string.share_read),
                                    if (u.hideLinks) tr(R.string.share_hide_links) else null,
                                ).joinToString(" · "),
                            )
                        },
                        trailingContent = {
                            IconButton(onClick = { users.remove(u) }) { Icon(Icons.Outlined.Close, tr(R.string.remove)) }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it.trim() },
                    label = { Text(tr(R.string.email)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )
                CheckRow(tr(R.string.share_write_long), write) { write = it; if (it) hide = false }
                CheckRow(tr(R.string.share_hide_links_long), hide) { hide = it; if (it) write = false }
                OutlinedButton(
                    onClick = {
                        users.add(UserShare(email, write, hide))
                        email = ""; write = false; hide = false
                    },
                    enabled = emailValid,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(tr(R.string.add_user)) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(public, pass.ifEmpty { null }, users.toList()) },
                enabled = passValid,
            ) { Text(tr(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.cancel)) } },
    )
}

@Composable
private fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Zielordner wählen (Verschieben/Kopieren/Sichern). Lädt Unterordner bei Bedarf über [load].
 * [excluded] = Ordner, die nicht als Ziel taugen (die zu verschiebenden selbst).
 */
@Composable
fun FolderPickerDialog(
    title: String,
    confirm: String,
    excluded: Set<Long>,
    load: suspend (Long) -> Listing,
    onDismiss: () -> Unit,
    onPick: (FolderRef) -> Unit,
) {
    var path by remember { mutableStateOf(listOf(FolderRef(0, ""))) }
    var listing by remember { mutableStateOf<Listing?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val current = path.last()

    LaunchedEffect(current.id) {
        listing = null
        error = null
        try {
            listing = load(current.id)
        } catch (e: Exception) {
            error = e.message ?: tr(R.string.err_loading)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (path.size > 1) {
                        IconButton(onClick = { path = path.dropLast(1) }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.back))
                        }
                    } else {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Home, null) }
                    }
                    Text(
                        current.name.ifEmpty { tr(R.string.my_files) },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                HorizontalDivider()
                Box(Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 380.dp)) {
                    val l = listing
                    when {
                        error != null -> Text(error!!, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
                        l == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        else -> {
                            val folders = l.folders.filter { it.id !in excluded && it.owner == null }.sortedBy { it.name.lowercase() }
                            if (folders.isEmpty()) {
                                Text(tr(R.string.no_subfolders), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            LazyColumn {
                                items(folders, key = { it.id }) { f ->
                                    ListItem(
                                        headlineContent = { Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        leadingContent = { Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.primary) },
                                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                                        modifier = Modifier.clickable { path = path + FolderRef(f.id, f.name) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(current) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.cancel)) } },
    )
}
