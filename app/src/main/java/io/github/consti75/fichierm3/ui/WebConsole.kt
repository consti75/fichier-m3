package io.github.consti75.fichierm3.ui

import android.content.Intent
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.tr

/** Dateiverwaltung („Konsole“) auf der 1fichier-Webseite: dort stehen die Download-Statistiken. */
const val CONSOLE_URL = "https://1fichier.com/console/index.pl"

private fun isOwn(host: String?) = host != null && (host == "1fichier.com" || host.endsWith(".1fichier.com"))

/**
 * Die 1fichier-Webseite in der App, für alles, was die API nicht bietet (vor allem die
 * Download-Statistik: wie oft und aus welchen Ländern). Die API kennt dafür keinen Endpunkt.
 * Anmeldung auf der Webseite ist getrennt von der App und bleibt gespeichert (Cookies im
 * WebView); [hint] sagt, welche Datei bzw. welcher Ordner gemeint ist.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebConsoleDialog(hint: String?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var web by remember { mutableStateOf<WebView?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler(enabled = canGoBack) { web?.goBack() }
        Surface(Modifier.fillMaxSize()) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text(tr(R.string.web_console), maxLines = 1)
                                if (hint != null) {
                                    Text(hint, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        },
                        navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, tr(R.string.close)) } },
                        actions = {
                            IconButton(onClick = { failed = false; loading = true; web?.reload() }) {
                                Icon(Icons.Outlined.Refresh, tr(R.string.retry))
                            }
                            IconButton(onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(web?.url ?: CONSOLE_URL))) }
                            }) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, tr(R.string.open_in_browser)) }
                            IconButton(onClick = {
                                // Nur die Web-Anmeldung löschen; die App bleibt angemeldet.
                                CookieManager.getInstance().removeAllCookies { web?.loadUrl(CONSOLE_URL) }
                                WebView(context).clearCache(true)
                            }) { Icon(Icons.AutoMirrored.Outlined.Logout, tr(R.string.web_logout)) }
                        },
                    )
                },
            ) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    Text(
                        tr(R.string.web_console_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (failed) {
                        Text(
                            tr(R.string.offers_live_error),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                CookieManager.getInstance().setAcceptCookie(true)
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                        if (isOwn(request.url.host)) return false
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                                        return true
                                    }

                                    override fun onPageFinished(view: WebView, url: String?) {
                                        loading = false
                                        canGoBack = view.canGoBack()
                                        CookieManager.getInstance().flush()
                                    }

                                    override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                                        canGoBack = view.canGoBack()
                                    }

                                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                        if (request.isForMainFrame) { failed = true; loading = false }
                                    }
                                }
                                loadUrl(CONSOLE_URL)
                                web = this
                            }
                        },
                        onRelease = { it.destroy() },
                    )
                }
            }
        }
    }
}
