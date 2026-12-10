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
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import io.github.consti75.fichierm3.stats.PlanCard
import io.github.consti75.fichierm3.stats.PlanPrice
import io.github.consti75.fichierm3.stats.PricePage
import io.github.consti75.fichierm3.stats.WebPrices
import io.github.consti75.fichierm3.tr
import kotlinx.coroutines.launch

/** Offizielle Preis- und Kaufseite von 1fichier. Gekauft wird nur dort, nie in der App. */
private const val PRICES_URL = WebPrices.URL

private sealed interface PricesUi {
    data object Loading : PricesUi
    data class Live(val page: PricePage) : PricesUi
    data class Unavailable(val reason: String) : PricesUi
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
    fun open(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    fun openShop() = open(PRICES_URL)

    LaunchedEffect(engine, attempt) {
        if (io.github.consti75.fichierm3.Session.get(context).demo.value) {
            prices = PricesUi.Live(io.github.consti75.fichierm3.Demo.prices)
            return@LaunchedEffect
        }
        val e = engine ?: return@LaunchedEffect
        prices = PricesUi.Loading
        var page = runCatching { e.read() }.getOrNull()
        if (page == null) { // einmal neu versuchen
            kotlinx.coroutines.delay(2000)
            page = runCatching { e.read() }.getOrNull()
        }
        prices = if (page == null) PricesUi.Unavailable(e.lastError) else PricesUi.Live(page)
    }

    val screenHaze = rememberGlassHaze()

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = glassTopBarColors(),
                modifier = Modifier.glassTopBar(screenHaze),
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
                                        shareDiagnostics(context, "fichier-m3-prices", e.diagnostics())
                                    }
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        val topPad = padding.calculateTopPadding()
        val bottomPad = padding.calculateBottomPadding()
        Box(Modifier.fillMaxSize().glassSource(screenHaze), contentAlignment = Alignment.TopCenter) {
            // Unsichtbarer Browser: lädt die Preisseite im Hintergrund.
            AndroidView(
                modifier = Modifier.size(1.dp).alpha(0f),
                factory = { ctx -> WebView(ctx).also { engine = WebPrices(it) } },
                onRelease = { it.destroy() },
            )
            Column(
                Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = topPad + 16.dp, bottom = bottomPad + 24.dp),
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
                        if (p.page.promo.isNotBlank()) PromoCard(p.page.promo) { open(p.page.promoUrl.ifEmpty { PRICES_URL }) }
                        Text(tr(R.string.offers_live_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        p.page.plans.forEach { c -> PlanCardView(c, onOpen = { url -> open(url.ifEmpty { PRICES_URL }) }) }
                        p.page.notes.forEach { n ->
                            Text(n, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    is PricesUi.Unavailable -> {
                        Text(tr(R.string.offers_fallback), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (p.reason.isNotBlank()) {
                            Text("(${p.reason})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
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

/** Aktions-Banner der Preisseite (z. B. Weihnachtsangebot). */
@Composable
private fun PromoCard(text: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = shape,
        modifier = Modifier.fillMaxWidth().glassPanel(shape, tint = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.LocalOffer, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
            Text(
                text.removeSuffix("— Get the deal").trim().trimEnd('—').trim(),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 12.dp).weight(1f),
            )
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(18.dp))
        }
    }
}

/** Ein Tarif von der Preisseite: Leistungen und Laufzeiten; ein Tipp öffnet den Kauf bei 1fichier. */
@Composable
private fun PlanCardView(card: PlanCard, onOpen: (String) -> Unit) {
    val gold = card.name.contains("gold", ignoreCase = true)
    val shape = RoundedCornerShape(28.dp)
    val tint = when {
        card.current -> MaterialTheme.colorScheme.primaryContainer
        gold -> MaterialTheme.colorScheme.tertiaryContainer
        else -> null
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = shape,
        modifier = Modifier.fillMaxWidth().glassPanel(shape, tint = tint),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.WorkspacePremium, null, tint = if (gold) Color(0xFFB8860B) else MaterialTheme.colorScheme.primary)
                Column(Modifier.padding(start = 8.dp).weight(1f)) {
                    Text(card.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    if (card.prices.isEmpty() && card.fromPrice.isNotBlank()) {
                        Text(card.fromPrice, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (card.badge.isNotBlank()) {
                Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        card.badge,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            if (card.subtitle.isNotBlank()) {
                Text(card.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            card.features.forEach { f ->
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Outlined.Check, null, Modifier.size(18.dp).padding(top = 2.dp))
                    Text(f, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp))
                }
            }
            if (card.notice.isNotBlank()) {
                Text(card.notice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (card.prices.isNotEmpty()) Spacer(Modifier.size(4.dp))
            card.prices.forEach { p -> PriceRowView(p, onClick = { onOpen(p.url) }) }
            if (card.prices.isEmpty()) {
                Button(onClick = { onOpen("") }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text(tr(R.string.buy_at_1fichier))
                    Spacer(Modifier.size(8.dp))
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun PriceRowView(p: PlanPrice, onClick: () -> Unit) {
    val dark = GlassBarDefaults.isDark()
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.45f else 0.72f),
        shape = RoundedCornerShape(16.dp),
        border = if (p.best) {
            androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            androidx.compose.foundation.BorderStroke(GlassBarDefaults.EdgeWidth, GlassBarDefaults.borderColor().copy(alpha = 0.35f))
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (p.tag.isNotBlank()) {
                    Text(p.tag, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                }
                Text(p.duration, style = MaterialTheme.typography.titleMedium)
                if (p.meta.isNotBlank()) {
                    Text(p.meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (p.old != null) {
                Text(
                    p.old,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textDecoration = TextDecoration.LineThrough,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            if (p.price.isNotBlank()) {
                Text(p.price, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.padding(start = 8.dp).size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
    val shape = RoundedCornerShape(28.dp)
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = shape,
        modifier = Modifier.fillMaxWidth().glassPanel(shape, tint = if (highlight) MaterialTheme.colorScheme.tertiaryContainer else null),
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
