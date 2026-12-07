package io.github.consti75.fichierm3.ui

import android.content.Intent
import android.annotation.SuppressLint
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.viewinterop.AndroidView
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Redeem
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.consti75.fichierm3.MainViewModel
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.tr

/** Offizielle Preis- und Kaufseite von 1fichier. Gekauft wird nur dort, nie in der App. */
private const val PRICES_URL = "https://1fichier.com/tarifs.html"

/**
 * Angebote: Reiter „Live“ lädt die echte Preisseite von 1fichier (immer aktuell), Reiter
 * „Übersicht“ zeigt Leistungen und Richtpreise (Stand Dezember 2026, ohne Gewähr) als Ersatz.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OffersScreen(model: MainViewModel, snackbar: SnackbarHostState, onBack: () -> Unit) {
    val context = LocalContext.current
    var voucher by remember { mutableStateOf(false) }
    fun openShop() {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRICES_URL))) }
    }

    var tab by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(tr(R.string.offers)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.back)) } },
                actions = {
                    IconButton(onClick = ::openShop) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, tr(R.string.open_in_browser)) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(tr(R.string.offers_live)) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(tr(R.string.offers_overview)) })
            }
            if (tab == 0) {
                LivePrices(onOverview = { tab = 1 })
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    model.account?.let { info ->
                        Text(
                            if (info.subscriptionEnd.isNotBlank()) {
                                tr(R.string.your_offer_until, offerName(info.offer), shortDate(info.subscriptionEnd, withTime = false))
                            } else {
                                tr(R.string.your_offer, offerName(info.offer))
                            },
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }

                    OfferCard(
                        name = "Premium",
                        price = tr(R.string.price_premium),
                        features = listOf(
                            tr(R.string.feat_no_wait),
                            tr(R.string.feat_hot_unlimited),
                            tr(R.string.feat_cold, "4"),
                            tr(R.string.feat_cdn, "200"),
                            tr(R.string.feat_api),
                        ),
                        highlight = false,
                        onBuy = ::openShop,
                    )
                    OfferCard(
                        name = "Premium GOLD",
                        price = tr(R.string.price_gold),
                        features = listOf(
                            tr(R.string.feat_all_premium),
                            tr(R.string.feat_cold, "10"),
                            tr(R.string.feat_cdn, "500"),
                            tr(R.string.feat_support),
                        ),
                        highlight = true,
                        onBuy = ::openShop,
                    )
                    OfferCard(
                        name = tr(R.string.extra_cold_title),
                        price = tr(R.string.price_cold),
                        features = listOf(tr(R.string.feat_extra_cold), tr(R.string.feat_extra_cold_2)),
                        highlight = false,
                        onBuy = ::openShop,
                    )

                    OutlinedButton(onClick = { voucher = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Redeem, null, Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(tr(R.string.voucher))
                    }
                    Text(
                        tr(R.string.prices_disclaimer),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                }
            }
        }
    }
    if (voucher) VoucherDialog(model, onDismiss = { voucher = false })
}

/**
 * Die echte Preisseite von 1fichier, live auf dem Gerät geladen: zeigt immer die aktuellen
 * Angebote und Aktionen. Nur die Preisseite selbst bleibt in der App; jeder andere Link
 * (Kauf, Anmeldung) öffnet sich im Browser, wo man bei 1fichier angemeldet ist.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun LivePrices(onOverview: () -> Unit) {
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        Text(
            tr(R.string.offers_live_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        if (loading && !failed) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (failed) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr(R.string.offers_live_error), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { failed = false; loading = true; attempt++ }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr(R.string.retry))
                }
                OutlinedButton(onClick = onOverview, modifier = Modifier.fillMaxWidth()) { Text(tr(R.string.offers_overview)) }
            }
        } else {
            key(attempt) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                    val url = request.url
                                    val own = url.host?.let { it == "1fichier.com" || it.endsWith(".1fichier.com") } == true
                                    // Weiterleitungen der Preisseite (z. B. Sprache) in der App lassen.
                                    if (own && (request.isRedirect || url.path.orEmpty().startsWith("/tarifs"))) return false
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url)) }
                                    return true
                                }

                                override fun onPageFinished(view: WebView, url: String?) {
                                    loading = false
                                }

                                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                    if (request.isForMainFrame) failed = true
                                }

                                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                                    if (request.isForMainFrame && response.statusCode >= 400) failed = true
                                }
                            }
                            loadUrl(PRICES_URL)
                        }
                    },
                    onRelease = { it.destroy() },
                )
            }
        }
    }
}

@Composable
private fun OfferCard(name: String, price: String, features: List<String>, highlight: Boolean, onBuy: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (highlight) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.WorkspacePremium,
                    null,
                    tint = if (highlight) Color(0xFFB8860B) else MaterialTheme.colorScheme.primary,
                )
                Text(
                    name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Text(price, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            features.forEach { f ->
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Outlined.Check, null, Modifier.size(18.dp).padding(top = 2.dp))
                    Text(f, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp))
                }
            }
            Button(onClick = onBuy, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(tr(R.string.buy_at_1fichier))
                Spacer(Modifier.size(8.dp))
                Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(18.dp))
            }
        }
    }
}
