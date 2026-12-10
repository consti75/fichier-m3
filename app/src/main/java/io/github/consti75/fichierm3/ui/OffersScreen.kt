package io.github.consti75.fichierm3.ui

import android.content.Intent
import android.net.Uri
import android.webkit.WebView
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
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Redeem
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.consti75.fichierm3.MainViewModel
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.stats.LiveOffer
import io.github.consti75.fichierm3.stats.WebPrices
import io.github.consti75.fichierm3.tr
import kotlinx.coroutines.launch

/** Offizielle Preis- und Kaufseite von 1fichier. Gekauft wird nur dort, nie in der App. */
private const val PRICES_URL = WebPrices.URL

private sealed interface PricesUi {
    data object Loading : PricesUi
    data class Live(val offers: List<LiveOffer>) : PricesUi
    data object Unavailable : PricesUi
}

/**
 * Angebote: Die Preisseite von 1fichier wird unsichtbar geladen und als eigene Karten gezeigt
 * (immer aktuell, mit Aktionspreisen). Klappt das nicht, erscheinen Leistungen und Richtpreise
 * (Stand Dezember 2026, ohne Gewähr). „Kaufen“ öffnet immer die Seite von 1fichier im Browser.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OffersScreen(model: MainViewModel, snackbar: SnackbarHostState, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var voucher by remember { mutableStateOf(false) }
    var engine by remember { mutableStateOf<WebPrices?>(null) }
    var prices by remember { mutableStateOf<PricesUi>(PricesUi.Loading) }
    var attempt by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    fun openShop() {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRICES_URL))) }
    }

    LaunchedEffect(engine, attempt) {
        if (io.github.consti75.fichierm3.Session.get(context).demo.value) {
            prices = PricesUi.Live(io.github.consti75.fichierm3.Demo.offers)
            return@LaunchedEffect
        }
        val e = engine ?: return@LaunchedEffect
        prices = PricesUi.Loading
        val offers = runCatching { e.read() }.getOrDefault(emptyList())
        prices = if (offers.isEmpty()) PricesUi.Unavailable else PricesUi.Live(offers)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(tr(R.string.offers)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.back)) } },
                actions = {
                    IconButton(onClick = { attempt++ }) { Icon(Icons.Outlined.Refresh, tr(R.string.retry)) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, tr(R.string.more)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(tr(R.string.open_in_browser)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null) },
                                onClick = { menu = false; openShop() },
                            )
                            DropdownMenuItem(
                                text = { Text(tr(R.string.stats_diag)) },
                                leadingIcon = { Icon(Icons.Outlined.BugReport, null) },
                                onClick = {
                                    menu = false
                                    val e = engine ?: return@DropdownMenuItem
                                    scope.launch {
                                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, e.diagnostics())
                                        runCatching { context.startActivity(Intent.createChooser(send, tr(R.string.stats_diag))) }
                                    }
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            // Unsichtbarer Browser: lädt die Preisseite im Hintergrund.
            AndroidView(
                modifier = Modifier.size(1.dp).alpha(0f),
                factory = { ctx -> WebView(ctx).also { engine = WebPrices(it) } },
                onRelease = { it.destroy() },
            )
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

                when (val p = prices) {
                    PricesUi.Loading -> Row(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                        Spacer(Modifier.size(12.dp))
                        Text(tr(R.string.offers_loading), style = MaterialTheme.typography.bodyLarge)
                    }
                    is PricesUi.Live -> {
                        Text(tr(R.string.offers_live_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        p.offers.forEach { o -> LiveOfferCard(o, onBuy = ::openShop) }
                    }
                    PricesUi.Unavailable -> {
                        Text(tr(R.string.offers_fallback), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ReferenceOffers(onBuy = ::openShop)
                    }
                }

                OutlinedButton(onClick = { voucher = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Redeem, null, Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(tr(R.string.voucher))
                }
                Text(
                    tr(if (prices is PricesUi.Live) R.string.offers_live_disclaimer else R.string.prices_disclaimer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (voucher) VoucherDialog(model, onDismiss = { voucher = false })
}

/** Ein Angebot mit den Preisen von der 1fichier-Seite (alte Preise durchgestrichen). */
@Composable
private fun LiveOfferCard(offer: LiveOffer, onBuy: () -> Unit) {
    val gold = offer.name.contains("gold", ignoreCase = true)
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (gold) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.WorkspacePremium, null, tint = if (gold) Color(0xFFB8860B) else MaterialTheme.colorScheme.primary)
                Text(offer.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
            }
            offer.rows.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(r.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    if (r.old != null) {
                        Text(
                            r.old,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textDecoration = TextDecoration.LineThrough,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                    Text(r.price, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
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

/** Leistungen und Richtpreise als Ersatz, wenn die Preisseite nicht gelesen werden kann. */
@Composable
private fun ReferenceOffers(onBuy: () -> Unit) {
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
        onBuy = onBuy,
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
        onBuy = onBuy,
    )
    OfferCard(
        name = tr(R.string.extra_cold_title),
        price = tr(R.string.price_cold),
        features = listOf(tr(R.string.feat_extra_cold), tr(R.string.feat_extra_cold_2)),
        highlight = false,
        onBuy = onBuy,
    )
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
