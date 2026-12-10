package io.github.consti75.fichierm3.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import io.github.consti75.fichierm3.MainViewModel
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.backup.Backup
import io.github.consti75.fichierm3.tr
import kotlinx.coroutines.launch

/**
 * Einstellungen für das automatische Sichern. Die Prüfung läuft über WorkManager, also auch bei
 * geschlossener App und nach einem Neustart. Manche Hersteller (Xiaomi/HyperOS) bremsen das aber,
 * deshalb zeigt die Seite, wann zuletzt geprüft wurde, und warnt, wenn das zu lange her ist.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(model: MainViewModel, snackbar: SnackbarHostState, onBack: () -> Unit) {
    val context = LocalContext.current
    val backup = remember { Backup.get(context) }
    val config by backup.config.collectAsState()
    val scope = rememberCoroutineScope()
    var pendingTree by remember { mutableStateOf<Uri?>(null) }
    var pickTarget by remember { mutableStateOf(false) }
    var unrestricted by remember { mutableStateOf(isIgnoringBattery(context)) }

    // Nach der Rückkehr aus den System-Einstellungen den Akku-Status neu lesen.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) unrestricted = isIgnoringBattery(context) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) pendingTree = uri
    }
    val screenHaze = rememberGlassHaze()

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = glassTopBarColors(),
                modifier = Modifier.glassTopBar(screenHaze),
                title = { Text(tr(R.string.backup_auto)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.back)) } },
            )
        },
    ) { padding ->
        val topPad = padding.calculateTopPadding()
        val bottomPad = padding.calculateBottomPadding()
        Box(Modifier.fillMaxSize().glassSource(screenHaze), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(top = topPad + 8.dp, bottom = bottomPad + 24.dp),
            ) {
                Text(
                    tr(R.string.backup_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )

                GlassGroup {
                    SwitchSetting(
                        Icons.Outlined.Backup,
                        tr(R.string.backup_enable),
                        if (config.folders.isEmpty()) tr(R.string.backup_no_folders) else null,
                        config.enabled,
                    ) { on ->
                        if (on && config.folders.isEmpty()) {
                            treePicker.launch(null)
                        } else {
                            backup.update { it.copy(enabled = on) }
                            backup.schedule()
                            if (on) backup.runNow()
                        }
                    }
                }

                StatusCard(config.enabled, config.lastRun, config.lastFound, config.lastError, config.intervalHours)

                if (!unrestricted) {
                    BatteryCard(context, onDone = { unrestricted = isIgnoringBattery(context) })
                }

                Section(tr(R.string.backup_folders))
                GlassGroup {
                    config.folders.forEach { tree ->
                        ListItem(
                            leadingContent = { Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.primary) },
                            headlineContent = { Text(Backup.folderLabel(tree)) },
                            trailingContent = {
                                IconButton(onClick = { backup.removeFolder(tree) }) { Icon(Icons.Outlined.Close, tr(R.string.remove)) }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                        GlassDivider()
                    }
                    ClickSetting(Icons.Outlined.CreateNewFolder, tr(R.string.backup_add_folder), tr(R.string.backup_add_folder_sub)) {
                        treePicker.launch(null)
                    }
                }

                Section(tr(R.string.backup_target))
                GlassGroup {
                    ClickSetting(Icons.Outlined.FolderOpen, config.targetName.ifEmpty { tr(R.string.my_files) }, tr(R.string.backup_target_sub)) {
                        pickTarget = true
                    }
                }

                Section(tr(R.string.backup_when))
                GlassGroup {
                    ListItem(
                        leadingContent = { Icon(Icons.Outlined.Schedule, null) },
                        headlineContent = { Text(tr(R.string.backup_interval)) },
                        supportingContent = {
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                val options = listOf(1, 6, 24)
                                options.forEachIndexed { i, h ->
                                    SegmentedButton(
                                        selected = config.intervalHours == h,
                                        onClick = { backup.update { it.copy(intervalHours = h) }; backup.schedule() },
                                        shape = SegmentedButtonDefaults.itemShape(i, options.size),
                                    ) { Text(tr(R.string.n_hours, h)) }
                                }
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                    GlassDivider()
                    SwitchSetting(Icons.Outlined.Wifi, tr(R.string.wifi_only), tr(R.string.backup_wifi_sub), config.wifiOnly) { v ->
                        backup.update { it.copy(wifiOnly = v) }; backup.schedule()
                    }
                    GlassDivider()
                    SwitchSetting(Icons.Outlined.BatteryChargingFull, tr(R.string.backup_charging), tr(R.string.backup_charging_sub), config.chargingOnly) { v ->
                        backup.update { it.copy(chargingOnly = v) }; backup.schedule()
                    }
                }

                Button(
                    onClick = {
                        backup.runNow()
                        scope.launch { snackbar.showSnackbar(tr(R.string.backup_started)) }
                    },
                    enabled = config.enabled && config.folders.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) { Text(tr(R.string.backup_now)) }
            }
        }
    }

    pendingTree?.let { tree ->
        AlertDialog(
            onDismissRequest = { pendingTree = null },
            title = { Text(Backup.folderLabel(tree.toString())) },
            text = { Text(tr(R.string.backup_existing_q)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingTree = null
                    backup.update { it.copy(enabled = true) }
                    scope.launch { backup.addFolder(tree, includeExisting = true) }
                }) { Text(tr(R.string.backup_existing_all)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingTree = null
                    backup.update { it.copy(enabled = true) }
                    scope.launch { backup.addFolder(tree, includeExisting = false) }
                }) { Text(tr(R.string.backup_existing_new)) }
            },
        )
    }

    if (pickTarget) {
        FolderPickerDialog(
            title = tr(R.string.backup_target),
            confirm = tr(R.string.backup_target_here),
            excluded = emptySet(),
            load = model::foldersOf,
            onDismiss = { pickTarget = false },
            onPick = { ref ->
                pickTarget = false
                backup.update { it.copy(targetId = ref.id, targetName = ref.name) }
            },
        )
    }
}

@Composable
private fun StatusCard(enabled: Boolean, lastRun: Long, lastFound: Int, lastError: String?, intervalHours: Int) {
    // Überfällig: deutlich länger als das Intervall nicht geprüft (Puffer für Wartebedingungen wie WLAN).
    val overdue = enabled && lastRun > 0 &&
        System.currentTimeMillis() - lastRun > (intervalHours * 3L + 2) * 3_600_000L
    val error = lastError != null
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .glassPanel(shape, tint = if (overdue || error) MaterialTheme.colorScheme.errorContainer else null),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (lastRun == 0L) tr(R.string.backup_never) else tr(R.string.backup_last, formatTime(lastRun), lastFound),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (lastError != null) {
                Text(
                    if (lastError == "no_access") tr(R.string.backup_no_access) else tr(R.string.error_x, lastError),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (overdue) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Warning, null)
                    Text(tr(R.string.backup_overdue), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun BatteryCard(context: Context, onDone: () -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .glassPanel(shape, tint = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr(R.string.backup_battery_title), style = MaterialTheme.typography.titleSmall)
            Text(tr(R.string.backup_battery_text), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = { requestUnrestricted(context); onDone() }, modifier = Modifier.fillMaxWidth()) {
                Text(tr(R.string.backup_battery_button))
            }
            OutlinedButton(onClick = { openAppSettings(context) }, modifier = Modifier.fillMaxWidth()) {
                Text(tr(R.string.backup_app_settings))
            }
        }
    }
}

private fun isIgnoringBattery(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

@SuppressLint("BatteryLife")
private fun requestUnrestricted(context: Context) {
    val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
    runCatching { context.startActivity(direct) }.onFailure {
        runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }
}

/** App-Info: dort finden sich bei HyperOS „Autostart“ und „Akku-Sparmodus“. */
private fun openAppSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
    }
}
