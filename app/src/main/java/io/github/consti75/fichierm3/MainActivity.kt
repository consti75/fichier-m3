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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.consti75.fichierm3.ui.BrowserScreen
import io.github.consti75.fichierm3.ui.FichierTheme
import io.github.consti75.fichierm3.ui.LoginScreen
import io.github.consti75.fichierm3.ui.SettingsScreen
import io.github.consti75.fichierm3.ui.TransfersScreen
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    /** Tab, der von außen (Benachrichtigung) geöffnet werden soll. */
    private val requestedTab = MutableStateFlow<Int?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        L.ctx = this
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            val settings by model.settings.state.collectAsState()
            FichierTheme(settings) {
                Surface(Modifier.fillMaxSize()) { App(model, requestedTab) }
            }
        }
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

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        if (intent.getBooleanExtra(EXTRA_OPEN_TRANSFERS, false)) requestedTab.value = 1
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
    }
}

private data class Destination(@androidx.annotation.StringRes val label: Int, val icon: ImageVector, val selectedIcon: ImageVector)

private val destinations = listOf(
    Destination(R.string.files, Icons.Outlined.Folder, Icons.Filled.Folder),
    Destination(R.string.transfers, Icons.Outlined.SwapVert, Icons.Filled.SwapVert),
    Destination(R.string.settings, Icons.Outlined.Settings, Icons.Filled.Settings),
)

@Composable
private fun App(model: MainViewModel, requestedTab: MutableStateFlow<Int?>) {
    val api by model.apiState.collectAsState()
    if (api == null) {
        LoginScreen(model)
        return
    }

    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val requested by requestedTab.collectAsState()
    LaunchedEffect(requested) {
        requested?.let { tab = it; requestedTab.value = null }
    }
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

    val transfers by model.transfers.store.items.collectAsState()
    val active = transfers.count { !it.status.finished }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            destinations.forEachIndexed { i, d ->
                item(
                    selected = tab == i,
                    onClick = { tab = i },
                    icon = {
                        val icon = if (tab == i) d.selectedIcon else d.icon
                        if (i == 1 && active > 0) {
                            BadgedBox(badge = { Badge { Text("$active") } }) { Icon(icon, tr(d.label)) }
                        } else {
                            Icon(icon, tr(d.label))
                        }
                    },
                    label = { Text(tr(d.label)) },
                )
            }
        },
    ) {
        when (tab) {
            0 -> BrowserScreen(model, snackbar)
            1 -> TransfersScreen(model, snackbar)
            else -> SettingsScreen(model, snackbar)
        }
    }
}
