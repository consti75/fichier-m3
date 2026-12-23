package io.github.consti75.fichierm3

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import io.github.consti75.fichierm3.player.PlayerHub
import io.github.consti75.fichierm3.player.VideoActivity
import io.github.consti75.fichierm3.ui.BrowserScreen
import io.github.consti75.fichierm3.ui.ImageViewer
import io.github.consti75.fichierm3.ui.ReaderHost
import io.github.consti75.fichierm3.ui.MINI_PLAYER_SPACE
import io.github.consti75.fichierm3.ui.MiniPlayer
import io.github.consti75.fichierm3.ui.NowPlayingScreen
import io.github.consti75.fichierm3.ui.FichierTheme
import io.github.consti75.fichierm3.ui.GlassBackdrop
import io.github.consti75.fichierm3.ui.GlassBarDefaults
import io.github.consti75.fichierm3.ui.GlassPillBar
import io.github.consti75.fichierm3.ui.GlassPillItem
import io.github.consti75.fichierm3.ui.LinksScreen
import io.github.consti75.fichierm3.ui.LocalBottomBarSpace
import io.github.consti75.fichierm3.ui.LocalGlassEnabled
import io.github.consti75.fichierm3.ui.LocalGlassSaver
import io.github.consti75.fichierm3.ui.LocalGlassHaze
import io.github.consti75.fichierm3.ui.LockScreen
import io.github.consti75.fichierm3.ui.LoginScreen
import io.github.consti75.fichierm3.ui.SettingsScreen
import io.github.consti75.fichierm3.ui.TouchPoint
import io.github.consti75.fichierm3.ui.TransfersScreen
import io.github.consti75.fichierm3.ui.UpdateHost
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class AppActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    /** Tab, der von außen (Benachrichtigung) geöffnet werden soll. */
    private val requestedTab = MutableStateFlow<Int?>(null)

    /** Musik-Ansicht öffnen (Tipp auf die Benachrichtigung). */
    private val requestedPlayer = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        L.ctx = this
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            val settings by model.settings.state.collectAsState()
            FichierTheme(settings) {
                CompositionLocalProvider(LocalGlassEnabled provides settings.glassBlur, LocalGlassSaver provides settings.blurSaver) {
                    Surface(Modifier.fillMaxSize()) {
                        // Gesperrt wird die App ganz aus dem Bild genommen (auch offene Menüs), ihr Stand bleibt gemerkt.
                        val saved = rememberSaveableStateHolder()
                        if (AppLock.locked) {
                            LaunchedEffect(Unit) { AppLock.prompt(this@AppActivity, REQUEST_UNLOCK) }
                            LockScreen { AppLock.promptFailed(); AppLock.prompt(this@AppActivity, REQUEST_UNLOCK) }
                        } else {
                            saved.SaveableStateProvider("app") { App(model, requestedTab, requestedPlayer) }
                        }
                    }
                    LaunchedEffect(settings.appLock) { hideFromRecents(settings.appLock) }
                }
            }
        }
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        TouchPoint.record(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onStart() {
        super.onStart()
        if (model.loggedIn) model.transfers.onAppVisible()
    }

    override fun onDestroy() {
        // Keine beendete Activity festhalten: Texte dann wieder über die Application holen.
        if (L.ctx === this) L.ctx = applicationContext
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Mit App-Sperre kein Vorschaubild in der Liste der letzten Apps. */
    private fun hideFromRecents(hide: Boolean) {
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!hide)
        else if (hide) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
    }

    @Deprecated("Nur für die Displaysperre bis Android 9")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_UNLOCK) if (resultCode == RESULT_OK) AppLock.unlocked() else AppLock.promptFailed()
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        when (intent.getStringExtra(EXTRA_ACTION)) {
            ACTION_SEARCH -> { requestedTab.value = 0; model.searchWanted = true }
            ACTION_FAVORITES -> { requestedTab.value = 0; model.showMarked(true) }
            ACTION_LINKS -> model.openLinks()
            ACTION_TRANSFERS -> requestedTab.value = 1
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_TRANSFERS, false)) requestedTab.value = 1
        if (intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false)) {
            if (PlayerHub.get(this).state.value.video && !AppLock.active(this)) startActivity(Intent(this, VideoActivity::class.java)) else requestedPlayer.value = true
        }
        // 1fichier-Link geöffnet oder als Text geteilt
        val text = when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        }
        if (text != null && findLinks(text).isNotEmpty()) {
            model.openLinks(text)
            return
        }
        val shared: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(intent.parcelable(Intent.EXTRA_STREAM))
            Intent.ACTION_SEND_MULTIPLE -> intent.parcelableList(Intent.EXTRA_STREAM)
            else -> emptyList()
        }
        if (shared.isNotEmpty()) {
            model.shareIntoApp(shared)
            requestedTab.value = 0
        }
    }

    @Suppress("DEPRECATION")
    private fun Intent.parcelable(key: String): Uri? =
        if (Build.VERSION.SDK_INT >= 33) getParcelableExtra(key, Uri::class.java) else getParcelableExtra(key)

    @Suppress("DEPRECATION")
    private fun Intent.parcelableList(key: String): List<Uri> =
        (if (Build.VERSION.SDK_INT >= 33) getParcelableArrayListExtra(key, Uri::class.java) else getParcelableArrayListExtra(key))
            .orEmpty()

    companion object {
        const val EXTRA_OPEN_TRANSFERS = "open_transfers"
        const val EXTRA_OPEN_PLAYER = "open_player"

        /** Schnellzugriffe (Widget, langes Drücken aufs App-Symbol; Werte auch in xml/shortcuts.xml). */
        const val EXTRA_ACTION = "action"
        const val ACTION_SEARCH = "search"
        const val ACTION_FAVORITES = "favorites"
        const val ACTION_LINKS = "links"
        const val ACTION_TRANSFERS = "transfers"
        private const val REQUEST_UNLOCK = 41
    }
}

private data class Destination(@androidx.annotation.StringRes val label: Int, val icon: ImageVector, val selectedIcon: ImageVector)

private val destinations = listOf(
    Destination(R.string.files, Icons.Outlined.Folder, Icons.Filled.Folder),
    Destination(R.string.transfers, Icons.Outlined.SwapVert, Icons.Filled.SwapVert),
    Destination(R.string.settings, Icons.Outlined.Settings, Icons.Filled.Settings),
)

@Composable
private fun App(model: MainViewModel, requestedTab: MutableStateFlow<Int?>, requestedPlayer: MutableStateFlow<Boolean>) {
    val api by model.apiState.collectAsState()
    if (api == null) {
        LoginScreen(model)
        return
    }

    val settings by model.settings.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(if (settings.startPage == StartPage.TRANSFERS) 1 else 0) }
    var settingsSubPage by rememberSaveable { mutableStateOf(false) }
    val requested by requestedTab.collectAsState()
    LaunchedEffect(requested) {
        requested?.let { tab = it; requestedTab.value = null }
    }
    val hub = remember { PlayerHub.get(model.getApplication()) }
    val music by remember { hub.state.map { it.active && !it.video }.distinctUntilChanged() }.collectAsState(false)
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    val playerWanted by requestedPlayer.collectAsState()
    LaunchedEffect(playerWanted) { if (playerWanted) { showPlayer = true; requestedPlayer.value = false } }
    LaunchedEffect(model.openPlayerTick) { if (model.openPlayerTick > 0) showPlayer = true }
    LaunchedEffect(Unit) { model.messages.collect { snackbar.showSnackbar(it) } }

    // Benachrichtigungen für den Fortschritt von Übertragungen (Android 13+ fragt nach).
    val context = LocalContext.current
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Nur die Anzahl beobachten: Sonst baut sich hier bei jeder Fortschrittsmeldung alles neu auf.
    val active by remember {
        model.transfers.store.items.map { list -> list.count { !it.status.finished } }.distinctUntilChanged()
    }.collectAsState(0)
    val hazeState = rememberHazeState()
    val blur = settings.glassBlur
    val showBar = !(tab == 0 && model.pendingShare.isNotEmpty()) && !(tab == 2 && settingsSubPage)

    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalBottomBarSpace provides when {
                !showBar -> 0.dp
                music -> GlassBarDefaults.BottomBarSpace + MINI_PLAYER_SPACE
                else -> GlassBarDefaults.BottomBarSpace
            },
        ) {
            GlassBackdrop(
                Modifier
                    .fillMaxSize()
                    .then(if (blur) Modifier.hazeSource(hazeState) else Modifier),
            ) {
            Crossfade(
                targetState = tab,
                animationSpec = tween(180),
                modifier = Modifier.fillMaxSize(),
                label = "mainTab",
            ) { currentTab ->
                when (currentTab) {
                    0 -> BrowserScreen(model, snackbar)
                    1 -> TransfersScreen(model, snackbar, onShowFiles = { tab = 0 })
                    else -> SettingsScreen(model, snackbar, onSubPageChange = { settingsSubPage = it })
                }
            }
            }
        }

        AnimatedVisibility(
            visible = showBar,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            CompositionLocalProvider(LocalGlassHaze provides if (blur) hazeState else null) {
                Column {
                if (music) MiniPlayer(hub, onOpen = { showPlayer = true })
                GlassPillBar(
                    items = destinations.mapIndexed { i, d ->
                        GlassPillItem(
                            icon = if (tab == i) d.selectedIcon else d.icon,
                            label = tr(d.label),
                            selected = tab == i,
                            badgeCount = if (i == 1) active else 0,
                            // Nochmal auf „Dateien“ tippen: zurück ins Startverzeichnis
                            onClick = { if (i == 0 && tab == 0) model.goHome() else tab = i },
                        )
                    },
                    showLabels = settings.barLabels,
                )
                }
            }
        }

        AnimatedVisibility(
            visible = showPlayer && music,
            enter = slideInVertically(tween(280)) { it } + fadeIn(),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(),
        ) {
            NowPlayingScreen(
                hub,
                onClose = { showPlayer = false },
                onDownload = { model.downloadFiles(listOf(it)) },
            )
        }
        if (BuildConfig.UPDATER) UpdateHost(auto = !model.demo.collectAsState().value)
        if (model.linksText != null) LinksScreen(model, snackbar)
        ReaderHost(model)
        model.viewer?.let { ImageViewer(it, onClose = { model.viewer = null }, onDownload = { f -> model.downloadFiles(listOf(f)) }) }
    }
}
