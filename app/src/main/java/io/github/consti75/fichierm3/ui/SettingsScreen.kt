package io.github.consti75.fichierm3.ui

import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import android.provider.DocumentsContract
import io.github.consti75.fichierm3.AppIcon
import io.github.consti75.fichierm3.AppLock
import io.github.consti75.fichierm3.StartPage
import io.github.consti75.fichierm3.SwipeAction
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.Science
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Redeem
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Speed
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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.consti75.fichierm3.AccountInfo
import io.github.consti75.fichierm3.BuildConfig
import io.github.consti75.fichierm3.Updater
import io.github.consti75.fichierm3.L
import io.github.consti75.fichierm3.MainViewModel
import io.github.consti75.fichierm3.AccountWatch
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.player.PlayerHub
import io.github.consti75.fichierm3.transfer.FolderSync
import io.github.consti75.fichierm3.transfer.SyncFolder
import io.github.consti75.fichierm3.ThemeMode
import io.github.consti75.fichierm3.backup.Backup
import io.github.consti75.fichierm3.tr

private const val PAGE_MAIN = 0
private const val PAGE_OFFERS = 1
private const val PAGE_BACKUP = 2
private const val PAGE_CLEANUP = 3
private const val PAGE_ICON = 4
private const val PAGE_MENUS = 5

/** Suchtext der Einstellungen; null = keine Suche. */
val LocalSettingsFilter = compositionLocalOf<String?> { null }

/** Passt die Einstellung zur Suche? Alle Wörter müssen vorkommen. */
@Composable
private fun matches(vararg texts: String?): Boolean {
    val q = LocalSettingsFilter.current ?: return true
    val all = texts.filterNotNull().joinToString(" ").lowercase()
    return q.lowercase().split(' ').all { it in all }
}

@Composable
fun SettingsScreen(
    model: MainViewModel,
    snackbar: SnackbarHostState,
    onSubPageChange: (Boolean) -> Unit = {},
) {
    var page by rememberSaveable { mutableIntStateOf(PAGE_MAIN) }
    LaunchedEffect(page) { onSubPageChange(page != PAGE_MAIN) }
    DisposableEffect(Unit) { onDispose { onSubPageChange(false) } }
    BackHandler(enabled = page != PAGE_MAIN) { page = PAGE_MAIN }
    when (page) {
        PAGE_OFFERS -> OffersScreen(model, snackbar, onBack = { page = PAGE_MAIN })
        PAGE_BACKUP -> BackupScreen(model, snackbar, onBack = { page = PAGE_MAIN })
        PAGE_CLEANUP -> CleanupScreen(model, snackbar, onBack = { page = PAGE_MAIN })
        PAGE_ICON -> IconScreen(onBack = { page = PAGE_MAIN })
        PAGE_MENUS -> MenusScreen(model, onBack = { page = PAGE_MAIN })
        else -> SettingsMain(model, snackbar, onOpen = { page = it })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsMain(model: MainViewModel, snackbar: SnackbarHostState, onOpen: (Int) -> Unit) {
    val settings by model.settings.state.collectAsState()
    val context = LocalContext.current
    val backup by Backup.get(context).config.collectAsState()
    var confirmLogout by remember { mutableStateOf(false) }
    var stopSync by remember { mutableStateOf<SyncFolder?>(null) }
    val syncs by remember { FolderSync.get(context) }.folders.collectAsState()
    var voucher by remember { mutableStateOf(false) }
    var language by remember { mutableStateOf(false) }
    var versionTaps by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val demo by model.demo.collectAsState()

    val screenHaze = rememberGlassHaze()
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var swipe by remember { mutableStateOf<Boolean?>(null) }
    BackHandler(enabled = filter != null) { filter = null }

    LaunchedEffect(Unit) { model.loadAccount() }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    val q = filter
                    if (q == null) Text(tr(R.string.settings))
                    else {
                        val focus = remember { FocusRequester() }
                        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                        TextField(
                            value = q,
                            onValueChange = { filter = it },
                            placeholder = { Text(tr(R.string.settings_search), maxLines = 1) },
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { filter = if (filter == null) "" else null }) {
                        if (filter == null) Icon(Icons.Outlined.Search, tr(R.string.settings_search)) else Icon(Icons.Outlined.Close, tr(R.string.search_close))
                    }
                },
                colors = glassTopBarColors(),
                modifier = Modifier.glassTopBar(screenHaze),
            )
        },
        bottomBar = {
            val barSpace = LocalBottomBarSpace.current
            if (barSpace > 0.dp) Spacer(Modifier.navigationBarsPadding().height(barSpace))
        },
    ) { padding ->
        val topPad = padding.calculateTopPadding()
        val bottomPad = padding.calculateBottomPadding()
        CompositionLocalProvider(LocalSettingsFilter provides filter?.trim()?.ifEmpty { null }) {
        Box(Modifier.fillMaxSize().glassSource(screenHaze), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(top = topPad + 4.dp, bottom = bottomPad + 24.dp),
            ) {
                val account = model.account
                val hub = remember { PlayerHub.get(context) }
                val lyricsOnline by hub.lyricChoice.collectAsState()
                val all = LocalSettingsFilter.current == null
                if (all) AccountCard(account, model.accountError, onRefresh = { model.loadAccount(force = true) })

                if (all && settings.accountWarnings && account != null && !demo) {
                    AccountWatch.warnings(account).forEach { InfoCard(Icons.Outlined.WarningAmber, it) }
                }

                Section(tr(R.string.account))
                GlassGroup {
                    ClickSetting(Icons.Outlined.LocalOffer, tr(R.string.offers), tr(R.string.offers_sub), onClick = { onOpen(PAGE_OFFERS) })
                    if (account != null) {
                        GlassDivider()
                        SwitchSetting(
                            Icons.Outlined.Speed,
                            tr(R.string.use_cdn),
                            tr(R.string.use_cdn_sub),
                            account.useCdn,
                        ) { model.setUseCdn(it) }
                    }
                    GlassDivider()
                    ClickSetting(Icons.Outlined.Redeem, tr(R.string.voucher), tr(R.string.voucher_sub)) { voucher = true }
                    GlassDivider()
                    SwitchSetting(Icons.Outlined.NotificationsActive, tr(R.string.warnings), tr(R.string.warnings_sub), settings.accountWarnings) { v ->
                        model.settings.update { it.copy(accountWarnings = v) }
                        AccountWatch.schedule(context)
                    }
                }

                Section(tr(R.string.glass_design))
                GlassGroup {
                    SwitchSetting(
                        Icons.Outlined.BlurOn,
                        tr(R.string.glass_blur),
                        tr(R.string.glass_blur_sub),
                        settings.glassBlur,
                    ) { v -> model.settings.update { it.copy(glassBlur = v) } }
                    if (settings.glassBlur) {
                        GlassDivider()
                        SwitchSetting(
                            Icons.Outlined.BatterySaver,
                            tr(R.string.blur_saver),
                            tr(R.string.blur_saver_sub),
                            settings.blurSaver,
                        ) { v -> model.settings.update { it.copy(blurSaver = v) } }
                    }
                    GlassDivider()
                    SwitchSetting(
                        Icons.Outlined.Label,
                        tr(R.string.bar_labels),
                        tr(R.string.bar_labels_sub),
                        settings.barLabels,
                    ) { v -> model.settings.update { it.copy(barLabels = v) } }
                }

                Section(tr(R.string.appearance))
                GlassGroup {
                    if (Build.VERSION.SDK_INT >= 33) {
                        val tag = L.current(context)
                        ClickSetting(
                            Icons.Outlined.Language,
                            tr(R.string.language),
                            L.languages.firstOrNull { it.first == tag }?.second ?: tr(R.string.language_system),
                        ) { language = true }
                        GlassDivider()
                    }
                    if (matches(tr(R.string.theme), tr(R.string.appearance), tr(R.string.theme_dark), tr(R.string.theme_light))) ListItem(
                        leadingContent = { Icon(Icons.Outlined.Palette, null) },
                        headlineContent = { Text(tr(R.string.theme)) },
                        supportingContent = {
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                listOf(
                                    ThemeMode.SYSTEM to tr(R.string.theme_system),
                                    ThemeMode.LIGHT to tr(R.string.theme_light),
                                    ThemeMode.DARK to tr(R.string.theme_dark),
                                ).forEachIndexed { i, (mode, label) ->
                                    SegmentedButton(
                                        selected = settings.theme == mode,
                                        onClick = { model.settings.update { it.copy(theme = mode) } },
                                        shape = SegmentedButtonDefaults.itemShape(i, 3),
                                    ) { Text(label) }
                                }
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        GlassDivider()
                        SwitchSetting(
                            Icons.Outlined.Palette,
                            tr(R.string.dynamic_color),
                            tr(R.string.dynamic_color_sub),
                            settings.dynamicColor,
                        ) { v -> model.settings.update { it.copy(dynamicColor = v) } }
                    }
                    GlassDivider()
                    if (matches(tr(R.string.accent), tr(R.string.accent_sub))) ListItem(
                        leadingContent = { Icon(Icons.Outlined.ColorLens, null) },
                        headlineContent = { Text(tr(R.string.accent)) },
                        supportingContent = {
                            Column {
                                Text(tr(R.string.accent_sub))
                                AccentPicker(if (settings.dynamicColor && Build.VERSION.SDK_INT >= 31) -2 else settings.accent, GlassBarDefaults.isDark()) { hue ->
                                    model.settings.update { it.copy(accent = hue, dynamicColor = false) }
                                }
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                    GlassDivider()
                    SwitchSetting(Icons.Outlined.DarkMode, tr(R.string.pure_black), tr(R.string.pure_black_sub), settings.pureBlack) { v ->
                        model.settings.update { it.copy(pureBlack = v) }
                    }
                    GlassDivider()
                    ClickSetting(Icons.Outlined.Apps, tr(R.string.app_icon), tr(AppIcon.current(context).label)) { onOpen(PAGE_ICON) }
                }

                Section(tr(R.string.usage))
                GlassGroup {
                    if (matches(tr(R.string.start_page), tr(R.string.favorites))) ListItem(
                        leadingContent = { Icon(Icons.Outlined.Home, null) },
                        headlineContent = { Text(tr(R.string.start_page)) },
                        supportingContent = {
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                listOf(
                                    StartPage.FILES to tr(R.string.files),
                                    StartPage.FAVORITES to tr(R.string.favorites),
                                    StartPage.TRANSFERS to tr(R.string.transfers),
                                ).forEachIndexed { i, (p, label) ->
                                    SegmentedButton(
                                        selected = settings.startPage == p,
                                        onClick = { model.settings.update { it.copy(startPage = p) } },
                                        shape = SegmentedButtonDefaults.itemShape(i, 3),
                                        icon = {},
                                    ) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                }
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                    GlassDivider()
                    ClickSetting(
                        Icons.Outlined.Folder, tr(R.string.start_folder),
                        model.startFolder?.let { tr(R.string.start_folder_is, it.name) } ?: tr(R.string.start_folder_sub),
                    ) { if (model.startFolder != null) model.setStartFolder(null) }
                    GlassDivider()
                    ClickSetting(Icons.Outlined.Swipe, tr(R.string.swipe_right), tr(settings.swipeRight.label)) { swipe = true }
                    GlassDivider()
                    ClickSetting(Icons.Outlined.Swipe, tr(R.string.swipe_left), tr(settings.swipeLeft.label)) { swipe = false }
                    GlassDivider()
                    SwitchSetting(Icons.Outlined.Lyrics, tr(R.string.lyrics_search_online), tr(R.string.lyrics_online_sub), lyricsOnline == true) { hub.setOnlineLyrics(it) }
                    GlassDivider()
                    ClickSetting(Icons.Outlined.Checklist, tr(R.string.menus), tr(R.string.menus_sub)) { onOpen(PAGE_MENUS) }
                    GlassDivider()
                    SwitchSetting(Icons.Outlined.Fingerprint, tr(R.string.app_lock), tr(R.string.app_lock_sub), settings.appLock) { v ->
                        if (v && !AppLock.available(context)) scope.launch { snackbar.showSnackbar(tr(R.string.app_lock_none)) }
                        else {
                            AppLock.enabledNow()
                            model.settings.update { it.copy(appLock = v) }
                            // Eintrag im Dateiauswahl-Dialog anderer Apps ein- bzw. ausblenden
                            context.contentResolver.notifyChange(DocumentsContract.buildRootsUri(context.packageName + ".documents"), null)
                        }
                    }
                }

                Section(tr(R.string.backup))
                GlassGroup {
                    ClickSetting(
                        Icons.Outlined.Backup,
                        tr(R.string.backup_auto),
                        if (backup.enabled) tr(R.string.backup_on_summary, backup.folders.size) else tr(R.string.backup_off_summary),
                        onClick = { onOpen(PAGE_BACKUP) },
                    )
                    GlassDivider()
                    SwitchSetting(Icons.Outlined.PlayCircle, tr(R.string.tap_opens), tr(R.string.tap_opens_sub), settings.tapOpens) { v ->
                        model.settings.update { it.copy(tapOpens = v) }
                    }
                    GlassDivider()
                    ClickSetting(Icons.Outlined.CleaningServices, tr(R.string.cleanup), tr(R.string.cleanup_sub)) { onOpen(PAGE_CLEANUP) }
                }

                Section(tr(R.string.transfers))
                GlassGroup {
                    SliderSetting(Icons.Outlined.CloudDownload, tr(R.string.parallel_downloads), settings.parallelDownloads) { v ->
                        model.settings.update { it.copy(parallelDownloads = v) }
                        model.transfers.kick()
                    }
                    GlassDivider()
                    SliderSetting(Icons.Outlined.CloudUpload, tr(R.string.parallel_uploads), settings.parallelUploads) { v ->
                        model.settings.update { it.copy(parallelUploads = v) }
                        model.transfers.kick()
                    }
                    GlassDivider()
                    SwitchSetting(Icons.Outlined.Wifi, tr(R.string.wifi_only), tr(R.string.wifi_only_sub), settings.wifiOnly) { v ->
                        model.settings.update { it.copy(wifiOnly = v) }
                        model.transfers.reschedulePending()
                    }
                    GlassDivider()
                    SwitchSetting(Icons.Outlined.Verified, tr(R.string.verify), tr(R.string.verify_sub), settings.verifyDownloads) { v ->
                        model.settings.update { it.copy(verifyDownloads = v) }
                    }
                    syncs.forEach { s ->
                        GlassDivider()
                        ClickSetting(
                            Icons.Outlined.Sync,
                            tr(R.string.sync_row, s.name),
                            s.lastError ?: if (s.lastRun == 0L) tr(R.string.sync_waiting) else tr(R.string.sync_state, formatTime(s.lastRun), s.lastFound),
                        ) { stopSync = s }
                    }
                }

                Section(tr(R.string.about))
                GlassGroup {
                    ClickSetting(Icons.Outlined.Info, "Fichier M3 ${BuildConfig.VERSION_NAME}", tr(R.string.about_text)) {
                        // Wie bei Android: 7× tippen schaltet die Entwickler-Optionen frei.
                        if (!model.developer && ++versionTaps >= 7) {
                            model.enableDeveloper()
                            scope.launch { snackbar.showSnackbar(tr(R.string.developer_enabled)) }
                        }
                    }
                    GlassDivider()
                    if (BuildConfig.UPDATER) {
                        ClickSetting(Icons.Outlined.SystemUpdate, tr(R.string.update_search), tr(R.string.update_search_sub)) { Updater.get(context).checkNow() }
                        GlassDivider()
                        SwitchSetting(Icons.Outlined.Update, tr(R.string.update_auto), tr(R.string.update_auto_sub), settings.updateCheck) { v ->
                            model.settings.update { it.copy(updateCheck = v) }
                        }
                        GlassDivider()
                    }
                    ClickSetting(Icons.Outlined.Code, tr(R.string.source_code), "github.com/consti75/fichier-m3") {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/consti75/fichier-m3")))
                        }
                    }
                    GlassDivider()
                    ClickSetting(Icons.Outlined.Favorite, tr(R.string.donate), tr(R.string.donate_sub)) {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://ko-fi.com/consti75"))) }
                    }
                }

                if (model.developer || demo) {
                    Section(tr(R.string.developer))
                    GlassGroup {
                        SwitchSetting(Icons.Outlined.Science, tr(R.string.demo_mode), tr(R.string.demo_mode_sub), demo) { model.setDemo(it) }
                    }
                }

                Spacer(Modifier.height(12.dp))
                GlassGroup {
                    ClickSetting(Icons.AutoMirrored.Outlined.Logout, tr(R.string.logout), tr(R.string.logout_sub), destructive = true) {
                        confirmLogout = true
                    }
                }
            }
        }
        }
    }

    swipe?.let { right ->
        AlertDialog(
            onDismissRequest = { swipe = null },
            title = { Text(tr(if (right) R.string.swipe_right else R.string.swipe_left)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    SwipeAction.entries.forEach { a ->
                        val on = a == if (right) settings.swipeRight else settings.swipeLeft
                        Row(
                            Modifier.fillMaxWidth().selectable(on, role = Role.RadioButton) {
                                model.settings.update { if (right) it.copy(swipeRight = a) else it.copy(swipeLeft = a) }
                                swipe = null
                            }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(on, onClick = null)
                            Text(tr(a.label), Modifier.padding(start = 12.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { swipe = null }) { Text(tr(R.string.close)) } },
        )
    }
    stopSync?.let { s ->
        ConfirmDialog(
            title = tr(R.string.sync_stop),
            text = tr(R.string.sync_stop_sub) + " (${s.name})",
            confirm = tr(R.string.sync_stop),
            destructive = false,
            onDismiss = { stopSync = null },
            onConfirm = { stopSync = null; model.stopSync(s.id) },
        )
    }
    if (confirmLogout) {
        ConfirmDialog(
            title = tr(R.string.logout_q),
            text = tr(R.string.logout_text),
            confirm = tr(R.string.logout),
            destructive = true,
            onDismiss = { confirmLogout = false },
            onConfirm = { confirmLogout = false; model.logout() },
        )
    }
    if (voucher) VoucherDialog(model, onDismiss = { voucher = false })
    if (language) LanguageDialog(onDismiss = { language = false })
}

@Composable
private fun LanguageDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val current = L.current(context)
    val options = listOf<Pair<String?, String>>(null to tr(R.string.language_system)) + L.languages
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.language)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { (tag, name) ->
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(selected = tag == current, role = Role.RadioButton) {
                                onDismiss()
                                // Android baut die Activity mit der neuen Sprache neu auf.
                                L.set(context, tag)
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = tag == current, onClick = null)
                        Text(name, Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.close)) } },
    )
}

@Composable
private fun AccountCard(info: AccountInfo?, error: String?, onRefresh: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(28.dp)
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .glassPanel(shape, tint = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Person, null, tint = MaterialTheme.colorScheme.onPrimary)
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(info?.email ?: tr(R.string.account), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        when {
                            info == null && error != null -> error
                            info == null -> tr(R.string.loading)
                            info.subscriptionEnd.isNotBlank() ->
                                tr(R.string.offer_until, offerName(info.offer), shortDate(info.subscriptionEnd, withTime = false))
                            else -> offerName(info.offer)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                IconButton(onClick = onRefresh) { Icon(Icons.Outlined.Refresh, tr(R.string.refresh)) }
            }
            if (info != null) {
                StorageBar(tr(R.string.hot_storage), info.hotStorage, 0, context)
                if (info.allowedColdStorage > 0 || info.coldStorage > 0) {
                    StorageBar(tr(R.string.cold_storage), info.coldStorage, info.allowedColdStorage, context)
                }
                if (info.extendedColdTb > 0) {
                    val tb = formatNumber(info.extendedColdTb)
                    Text(
                        if (info.extendedColdEnd.isNotBlank()) {
                            tr(R.string.extra_cold_until, tb, shortDate(info.extendedColdEnd, withTime = false))
                        } else {
                            tr(R.string.extra_cold, tb)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Row {
                    Text(tr(R.string.cdn_credit), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    Text(tr(R.string.n_gb, formatNumber(info.cdnGb)), style = MaterialTheme.typography.labelLarge)
                }
                if (info.overQuota) {
                    Text(tr(R.string.over_quota), color = MaterialTheme.colorScheme.error)
                }
                if (info.uploadForbidden) {
                    Text(tr(R.string.upload_forbidden), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/** Zahl ohne unnötige Nachkommastellen im Format der App-Sprache (z. B. 1,5 bzw. 1.5). */
fun formatNumber(value: Double): String {
    val f = java.text.NumberFormat.getNumberInstance(appLocale())
    f.maximumFractionDigits = if (value >= 100) 0 else 2
    return f.format(value)
}

@Composable
private fun StorageBar(label: String, used: Long, total: Long, context: android.content.Context) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            Text(
                if (total > 0) tr(R.string.x_of_y, context.size(used), context.size(total)) else context.size(used),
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

/** offer aus user/info.cgi: 0 = kostenlos, 1 = Premium, 2 = Access. */
fun offerName(offer: Int) = when (offer) {
    0 -> tr(R.string.offer_free)
    1 -> "Premium"
    2 -> "Access"
    else -> tr(R.string.offer_n, offer)
}

@Composable
fun Section(title: String) {
    if (LocalSettingsFilter.current != null) return
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 4.dp),
    )
}

@Composable
private fun SliderSetting(icon: ImageVector, title: String, value: Int, onChange: (Int) -> Unit) {
    if (!matches(title)) return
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
fun SwitchSetting(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    if (!matches(title, subtitle)) return
    ListItem(
        modifier = Modifier.clickable(enabled = enabled) { onChange(!checked) },
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange, enabled = enabled) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
fun ClickSetting(icon: ImageVector, title: String, subtitle: String?, destructive: Boolean = false, onClick: () -> Unit) {
    if (!matches(title, subtitle)) return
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
fun VoucherDialog(model: MainViewModel, onDismiss: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }
    var checked by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.voucher)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr(R.string.voucher_text))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it; checked = false; result = null },
                    label = { Text(tr(R.string.voucher_code)) },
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
                }, enabled = code.isNotBlank() && !model.busy) { Text(tr(R.string.check)) }
            } else {
                TextButton(onClick = {
                    model.voucher(code, apply = true) { result = it }
                }, enabled = !model.busy) { Text(tr(R.string.redeem)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.close)) } },
    )
}
