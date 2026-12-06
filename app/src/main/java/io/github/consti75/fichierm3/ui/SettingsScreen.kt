package io.github.consti75.fichierm3.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Redeem
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.consti75.fichierm3.AccountInfo
import io.github.consti75.fichierm3.BuildConfig
import io.github.consti75.fichierm3.MainViewModel
import io.github.consti75.fichierm3.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(model: MainViewModel, snackbar: SnackbarHostState) {
    val settings by model.settings.state.collectAsState()
    val context = LocalContext.current
    var confirmLogout by remember { mutableStateOf(false) }
    var voucher by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { model.loadAccount() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = { TopAppBar(title = { Text("Einstellungen") }) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            ) {
                AccountCard(model.account, model.accountError, onRefresh = { model.loadAccount(force = true) })

                Section("Übertragungen")
                SliderSetting(Icons.Outlined.CloudDownload, "Gleichzeitige Downloads", settings.parallelDownloads) { v ->
                    model.settings.update { it.copy(parallelDownloads = v) }
                }
                SliderSetting(Icons.Outlined.CloudUpload, "Gleichzeitige Uploads", settings.parallelUploads) { v ->
                    model.settings.update { it.copy(parallelUploads = v) }
                }
                SwitchSetting(
                    Icons.Outlined.Wifi,
                    "Nur über WLAN",
                    "Keine Übertragungen über mobile Daten",
                    settings.wifiOnly,
                ) { v ->
                    model.settings.update { it.copy(wifiOnly = v) }
                    model.transfers.reschedulePending()
                }

                Section("Darstellung")
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.Palette, null) },
                    headlineContent = { Text("Design") },
                    supportingContent = {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            listOf(ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Hell", ThemeMode.DARK to "Dunkel")
                                .forEachIndexed { i, (mode, label) ->
                                    SegmentedButton(
                                        selected = settings.theme == mode,
                                        onClick = { model.settings.update { it.copy(theme = mode) } },
                                        shape = SegmentedButtonDefaults.itemShape(i, 3),
                                    ) { Text(label) }
                                }
                        }
                    },
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SwitchSetting(
                        Icons.Outlined.Palette,
                        "Farben vom Hintergrundbild",
                        "Material You (dynamische Farben)",
                        settings.dynamicColor,
                    ) { v -> model.settings.update { it.copy(dynamicColor = v) } }
                }

                Section("Konto")
                ClickSetting(Icons.Outlined.Redeem, "Gutschein einlösen", "Bei 1fichier oder einem Händler gekauften Code aktivieren") {
                    voucher = true
                }
                ClickSetting(Icons.AutoMirrored.Outlined.Logout, "Abmelden", "Schlüssel von diesem Gerät löschen", destructive = true) {
                    confirmLogout = true
                }

                Section("Über")
                ClickSetting(Icons.Outlined.Info, "Fichier M3 ${BuildConfig.VERSION_NAME}", "Inoffiziell · kostenlos · ohne Werbung. Nicht mit 1fichier.com oder DSTORAGE verbunden.") {}
                ClickSetting(Icons.Outlined.Code, "Quellcode", "github.com/consti75/fichier-m3") {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/consti75/fichier-m3")))
                    }
                }
            }
        }
    }

    if (confirmLogout) {
        ConfirmDialog(
            title = "Abmelden?",
            text = "Der Schlüssel wird von diesem Gerät gelöscht. Laufende Übertragungen werden pausiert. " +
                "Bei Anmeldung per QR-Code kannst du das Gerät zusätzlich auf 1fichier.com unter „Verknüpfte Geräte“ entfernen.",
            confirm = "Abmelden",
            destructive = true,
            onDismiss = { confirmLogout = false },
            onConfirm = { confirmLogout = false; model.logout() },
        )
    }
    if (voucher) VoucherDialog(model, onDismiss = { voucher = false })
}

@Composable
private fun AccountCard(info: AccountInfo?, error: String?, onRefresh: () -> Unit) {
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth().padding(16.dp),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Person, null, tint = MaterialTheme.colorScheme.onPrimary)
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(info?.email ?: "Konto", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        when {
                            info == null && error != null -> error
                            info == null -> "Lädt …"
                            else -> offerName(info.offer) +
                                if (info.subscriptionEnd.isNotBlank()) " · bis ${shortDate(info.subscriptionEnd).substringBefore(",")}" else ""
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                IconButton(onClick = onRefresh) { Icon(Icons.Outlined.Refresh, "Aktualisieren") }
            }
            if (info != null) {
                StorageBar("Speicher (Hot Storage)", info.hotStorage, info.hotStorage + info.availableStorage.coerceAtLeast(0), context)
                if (info.allowedColdStorage > 0 || info.coldStorage > 0) {
                    StorageBar("Cold Storage", info.coldStorage, info.allowedColdStorage, context)
                }
                if (info.uploadForbidden) {
                    Text("Hochladen ist gesperrt (Speicher voll?)", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun StorageBar(label: String, used: Long, total: Long, context: android.content.Context) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            Text(
                if (total > 0) "${context.size(used)} von ${context.size(total)}" else "${context.size(used)} belegt",
                style = MaterialTheme.typography.labelLarge,
            )
        }
        if (total > 0) {
            LinearProgressIndicator(
                progress = { (used.toFloat() / total).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
            )
        }
    }
}

private fun offerName(offer: Int) = when (offer) {
    0 -> "Kostenloses Konto"
    1 -> "Premium"
    2 -> "Premium (Abo)"
    else -> "Angebot $offer"
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

@Composable
private fun SliderSetting(icon: ImageVector, title: String, value: Int, onChange: (Int) -> Unit) {
    ListItem(
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(title) },
        trailingContent = { Text("$value", style = MaterialTheme.typography.titleMedium) },
        supportingContent = {
            Slider(
                value = value.toFloat(),
                onValueChange = { onChange(it.toInt()) },
                valueRange = 1f..5f,
                steps = 3,
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun SwitchSetting(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        modifier = Modifier.clickable { onChange(!checked) },
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun ClickSetting(icon: ImageVector, title: String, subtitle: String?, destructive: Boolean = false, onClick: () -> Unit) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { Icon(icon, null, tint = if (destructive) color else MaterialTheme.colorScheme.onSurfaceVariant) },
        headlineContent = { Text(title, color = color) },
        supportingContent = subtitle?.let { { Text(it) } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun VoucherDialog(model: MainViewModel, onDismiss: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }
    var checked by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gutschein einlösen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Code eines bereits gekauften 1fichier-Gutscheins. Erst prüfen, dann einlösen.")
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it; checked = false; result = null },
                    label = { Text("Gutschein-Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                result?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            }
        },
        confirmButton = {
            if (!checked) {
                TextButton(onClick = {
                    model.voucher(code, apply = false) { result = it; checked = true }
                }, enabled = code.isNotBlank() && !model.busy) { Text("Prüfen") }
            } else {
                TextButton(onClick = {
                    model.voucher(code, apply = true) { result = it }
                }, enabled = !model.busy) { Text("Einlösen") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Schließen") } },
    )
}
