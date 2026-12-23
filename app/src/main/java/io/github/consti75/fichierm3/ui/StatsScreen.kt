package io.github.consti75.fichierm3.ui

import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.Button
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.stats.CountryCount
import io.github.consti75.fichierm3.stats.StatsFile
import io.github.consti75.fichierm3.stats.WebStats
import io.github.consti75.fichierm3.tr
import io.github.consti75.fichierm3.stats.PopularFile
import io.github.consti75.fichierm3.stats.StatsHistory
import io.github.consti75.fichierm3.stats.StatsPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.util.Locale

/** Höchstens so viele Dateien eines Ordners auswerten (info.pl fragt 100 Dateien auf einmal ab). */
private const val FOLDER_LIMIT = 1000

private sealed interface StatsUi {
    data class Loading(val message: String) : StatsUi
    data class Login(val error: String?) : StatsUi
    data class Code(val error: String?) : StatsUi
    data class Result(val countries: List<CountryCount>, val total: Long, val files: Int, val missing: Int, val limited: Boolean, val history: List<StatsPoint> = emptyList(), val popular: List<PopularFile> = emptyList()) : StatsUi
    data class Failed(val reason: String) : StatsUi
}

/**
 * Download-Statistik als eigene Ansicht. Die 1fichier-Webseite wird nur unsichtbar im
 * Hintergrund geladen (siehe [WebStats]); angezeigt wird nur diese Übersicht.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsDialog(title: String, files: List<StatsFile>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var engine by remember { mutableStateOf<WebStats?>(null) }
    var ui by remember { mutableStateOf<StatsUi>(StatsUi.Loading(tr(R.string.stats_connecting))) }
    var attempt by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }

    LaunchedEffect(engine, attempt) {
        if (io.github.consti75.fichierm3.Session.get(context).demo.value) {
            val demo = io.github.consti75.fichierm3.Demo.stats
            ui = StatsUi.Result(demo, demo.sumOf { it.count }, files.size.coerceAtMost(FOLDER_LIMIT), 0, files.size > FOLDER_LIMIT)
            return@LaunchedEffect
        }
        val e = engine ?: return@LaunchedEffect
        ui = StatsUi.Loading(tr(R.string.stats_connecting))
        val todo = files.take(FOLDER_LIMIT)
        suspend fun run() = runCatching {
            e.stats(todo) { done, of -> ui = StatsUi.Loading(if (of > 1) tr(R.string.stats_reading_n, done, of) else tr(R.string.stats_reading)) }
        }.getOrElse { WebStats.Outcome.Failed(it.javaClass.simpleName) }
        var o = run()
        // Einmal neu versuchen (z. B. wenn der unsichtbare Browser beim ersten Mal noch langsam war).
        if (o is WebStats.Outcome.Failed) {
            delay(2000)
            o = run()
        }
        ui = when (o) {
            is WebStats.Outcome.Stats -> {
                val book = StatsHistory.get(context)
                val (history, popular) = withContext(Dispatchers.IO) { book.record(todo, title, o.total) to book.popular(10) }
                StatsUi.Result(o.countries, o.total, o.files, o.missing, files.size > FOLDER_LIMIT, history, popular)
            }
            WebStats.Outcome.NeedLogin -> StatsUi.Login(null)
            WebStats.Outcome.NeedCode -> StatsUi.Code(null)
            is WebStats.Outcome.Failed -> StatsUi.Failed(o.reason)
            WebStats.Outcome.LoggedIn -> StatsUi.Failed("")
        }
    }

    fun shareDiagnostics() {
        val e = engine ?: return
        scope.launch {
            shareDiagnostics(context, "fichier-m3-stats", e.diagnostics())
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val screenHaze = rememberGlassHaze()
        Surface(Modifier.fillMaxSize()) {
            GlassBackdrop(Modifier.fillMaxSize()) {
                Scaffold(
                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    topBar = {
                        TopAppBar(
                            colors = glassTopBarColors(),
                            modifier = Modifier.glassTopBar(screenHaze),
                            title = {
                                Column {
                                    Text(tr(R.string.download_stats), maxLines = 1)
                                    Text(title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            },
                            navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, tr(R.string.close)) } },
                            actions = {
                                IconButton(onClick = { attempt++ }) { Icon(Icons.Outlined.Refresh, tr(R.string.retry)) }
                                Box {
                                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, tr(R.string.more)) }
                                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                        DropdownMenuItem(
                                            text = { Text(tr(R.string.stats_diag)) },
                                            leadingIcon = { Icon(Icons.Outlined.BugReport, null) },
                                            onClick = { menu = false; shareDiagnostics() },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(tr(R.string.stats_web_logout)) },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Logout, null) },
                                            onClick = { menu = false; engine?.logout(); ui = StatsUi.Login(null) },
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
                        // Unsichtbarer Browser: lädt die 1fichier-Seiten im Hintergrund.
                        AndroidView(
                            modifier = Modifier.size(1.dp).alpha(0f),
                            factory = { ctx -> WebView(ctx).also { engine = WebStats(it) } },
                            onRelease = { it.destroy() },
                        )
                        Box(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                            when (val s = ui) {
                                is StatsUi.Loading -> Box(Modifier.fillMaxSize().padding(top = topPad, bottom = bottomPad)) { LoadingView(s.message) }
                                is StatsUi.Login -> Box(Modifier.fillMaxSize().padding(top = topPad, bottom = bottomPad)) {
                                    LoginView(s.error) { email, pass ->
                                        val e = engine ?: return@LoginView
                                        scope.launch {
                                            ui = StatsUi.Loading(tr(R.string.stats_connecting))
                                            ui = when (runCatching { e.login(email, pass) }.getOrElse { WebStats.Outcome.Failed("") }) {
                                                WebStats.Outcome.LoggedIn -> { attempt++; StatsUi.Loading(tr(R.string.stats_reading)) }
                                                WebStats.Outcome.NeedCode -> StatsUi.Code(null)
                                                else -> StatsUi.Login(tr(R.string.stats_login_failed))
                                            }
                                        }
                                    }
                                }
                                is StatsUi.Code -> Box(Modifier.fillMaxSize().padding(top = topPad, bottom = bottomPad)) {
                                    CodeView(s.error) { code ->
                                        val e = engine ?: return@CodeView
                                        scope.launch {
                                            ui = StatsUi.Loading(tr(R.string.stats_connecting))
                                            ui = when (runCatching { e.code(code) }.getOrElse { WebStats.Outcome.Failed("") }) {
                                                WebStats.Outcome.LoggedIn -> { attempt++; StatsUi.Loading(tr(R.string.stats_reading)) }
                                                else -> StatsUi.Code(tr(R.string.stats_login_failed))
                                            }
                                        }
                                    }
                                }
                                is StatsUi.Result -> ResultView(s, topPad, bottomPad)
                                is StatsUi.Failed -> Box(Modifier.fillMaxSize().padding(top = topPad, bottom = bottomPad)) {
                                    FailedView(s.reason, onRetry = { attempt++ }, onDiagnostics = ::shareDiagnostics)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingView(message: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(message, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun LoginView(error: String?, onLogin: (String, String) -> Unit) {
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(Icons.Outlined.Public, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
        Text(tr(R.string.stats_login_title), style = MaterialTheme.typography.headlineSmall)
        Text(tr(R.string.stats_login_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = email, onValueChange = { email = it }, label = { Text(tr(R.string.stats_email)) },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = pass, onValueChange = { pass = it }, label = { Text(tr(R.string.stats_password)) },
            singleLine = true, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        Button(
            onClick = { val p = pass; pass = ""; onLogin(email.trim(), p) },
            enabled = email.isNotBlank() && pass.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(tr(R.string.stats_login)) }
    }
}

@Composable
private fun CodeView(error: String?, onCode: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(tr(R.string.stats_otp_title), style = MaterialTheme.typography.headlineSmall)
        Text(tr(R.string.stats_otp_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = code, onValueChange = { code = it.filter(Char::isLetterOrDigit).take(12) }, label = { Text(tr(R.string.stats_otp)) },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        Button(onClick = { onCode(code) }, enabled = code.length >= 4, modifier = Modifier.fillMaxWidth()) { Text(tr(R.string.stats_confirm)) }
    }
}

@Composable
private fun FailedView(reason: String, onRetry: () -> Unit, onDiagnostics: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(tr(R.string.stats_failed), style = MaterialTheme.typography.bodyLarge)
        if (reason.isNotBlank()) Text("($reason)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(tr(R.string.stats_diag_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onDiagnostics, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.BugReport, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(tr(R.string.stats_diag))
        }
        OutlinedButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text(tr(R.string.retry)) }
    }
}

private fun flag(code: String): String =
    if (code.length == 2) code.uppercase().map { Character.toChars(0x1F1E6 + (it - 'A')).concatToString() }.joinToString("") else "🌐"

private fun countryName(code: String): String =
    Locale.Builder().setRegion(code).build().getDisplayCountry(appLocale()).ifBlank { code }

@Composable
private fun ResultView(r: StatsUi.Result, topPad: androidx.compose.ui.unit.Dp, bottomPad: androidx.compose.ui.unit.Dp) {
    val max = r.countries.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
    val sum = r.countries.sumOf { it.count }.coerceAtLeast(1)
    val cardShape = RoundedCornerShape(28.dp)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = topPad + 16.dp,
            bottom = bottomPad + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                shape = cardShape,
                modifier = Modifier.fillMaxWidth().glassPanel(cardShape, tint = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(tr(R.string.stats_total), style = MaterialTheme.typography.titleMedium)
                    Text(fmt(r.total), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.SemiBold)
                    if (r.history.size > 1) {
                        val before = r.history[r.history.size - 2]
                        Text(
                            tr(R.string.stats_since, "+" + fmt((r.total - before.total).coerceAtLeast(0)), shortDay(before.time)),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (r.files > 1) Text(tr(R.string.stats_folder_note, r.files), style = MaterialTheme.typography.bodyMedium)
                    if (r.limited) Text(tr(R.string.stats_folder_limit, FOLDER_LIMIT), style = MaterialTheme.typography.bodySmall)
                    if (r.missing > 0) Text(tr(R.string.stats_missing, r.missing), style = MaterialTheme.typography.bodySmall)
                    val known = r.countries.sumOf { it.count }
                    if (r.countries.isNotEmpty() && known < r.total) {
                        Text(tr(R.string.stats_partial, fmt(known), fmt(r.total)), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (r.countries.isEmpty()) {
            item {
                Text(
                    tr(if (r.total == 0L) R.string.stats_none else R.string.stats_no_countries),
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(8.dp),
                )
            }
        } else {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HighlightCard(Icons.Outlined.TrendingUp, tr(R.string.stats_most), r.countries.first(), Modifier.weight(1f))
                    if (r.countries.size > 1) HighlightCard(Icons.Outlined.TrendingDown, tr(R.string.stats_least), r.countries.last(), Modifier.weight(1f))
                }
            }
            item { Text(tr(R.string.stats_countries, r.countries.size), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
            items(r.countries, key = { it.code }) { c -> CountryBar(c, max, sum) }
        }
        if (r.history.size > 1) {
            item { Text(tr(R.string.stats_history), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
            item { HistoryCard(r.history) }
        }
        if (r.popular.size > 1) {
            item { Text(tr(R.string.stats_popular), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
            items(r.popular) { p ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(p.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(fmt(p.total), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
    }
}

private fun shortDay(time: Long): String =
    java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT, appLocale()).format(java.util.Date(time))

/** Zuwachs je Abfrage, neueste zuerst. */
@Composable
private fun HistoryCard(points: List<StatsPoint>) {
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().glassPanel(shape).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        points.zipWithNext().reversed().take(12).forEach { (a, b) ->
            Row {
                Text(shortDay(b.time), Modifier.weight(1f))
                Text(fmt(b.total), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("+" + fmt((b.total - a.total).coerceAtLeast(0)), Modifier.widthIn(min = 72.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun HighlightCard(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, c: CountryCount, modifier: Modifier) {
    val shape = RoundedCornerShape(24.dp)
    Card(
        colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        shape = shape,
        modifier = modifier.glassPanel(shape),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelLarge)
            }
            Text("${flag(c.code)} ${countryName(c.code)}", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(fmt(c.count), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun CountryBar(c: CountryCount, max: Long, sum: Long) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(flag(c.code), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(8.dp))
            Text(countryName(c.code), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(fmt(c.count), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(
                " · ${"%.0f".format(appLocale(), c.count * 100.0 / sum)} %",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(10.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(5.dp))) {
            Box(
                Modifier.fillMaxWidth((c.count.toFloat() / max).coerceIn(0.02f, 1f)).height(10.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(5.dp)),
            )
        }
    }
}

private fun fmt(n: Long): String = java.text.NumberFormat.getIntegerInstance(appLocale()).format(n)
