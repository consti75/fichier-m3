package io.github.consti75.fichierm3.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import io.github.consti75.fichierm3.AppIcon
import io.github.consti75.fichierm3.MainViewModel
import io.github.consti75.fichierm3.MenuAction
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.tr

/** Unterseite der Einstellungen mit Zurück-Pfeil und Glas-Kopfzeile. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val haze = rememberGlassHaze()
    BackHandler(onBack = onBack)
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                modifier = Modifier.glassTopBar(haze),
                colors = glassTopBarColors(),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.back)) } },
                title = { Text(title) },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().glassSource(haze), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(top = padding.calculateTopPadding() + 8.dp).navigationBarsPadding().padding(bottom = 24.dp),
                content = content,
            )
        }
    }
}

/** Farbkreise für die Akzentfarbe. */
@Composable
fun AccentPicker(current: Int, dark: Boolean, onPick: (Int) -> Unit) {
    FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ACCENTS.forEach { hue ->
            val color = accentColor(hue, dark)
            val on = hue == current
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(color)
                    .border(if (on) 3.dp else 0.dp, if (on) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                    .clickable { onPick(hue) }
                    .semantics { selected = on; contentDescription = "$hue" },
                contentAlignment = Alignment.Center,
            ) { if (on) Icon(Icons.Outlined.Check, null, tint = if (dark) Color.Black else Color.White) }
        }
    }
}

/** App-Symbol auswählen. */
@Composable
fun IconScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var current by remember { mutableStateOf(AppIcon.current(context)) }
    SubPage(tr(R.string.app_icon), onBack) {
        Text(tr(R.string.app_icon_text), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(
            Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = 2,
        ) {
            AppIcon.entries.forEach { icon ->
                val shape = RoundedCornerShape(24.dp)
                Column(
                    Modifier.weight(1f).glassPanel(shape, selected = icon == current).clip(shape)
                        .clickable { AppIcon.set(context, icon); current = icon }.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val bitmap = remember(icon) { resources.getDrawable(icon.icon, null).toBitmap(216, 216).asImageBitmap() }
                    Image(bitmap, null, Modifier.size(80.dp).clip(RoundedCornerShape(22.dp)))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (icon == current) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp))
                        Text(tr(icon.label), Modifier.padding(start = 4.dp), textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

/** Festlegen, was in den Menüs von Dateien und Ordnern erscheint. */
@Composable
fun MenusScreen(model: MainViewModel, onBack: () -> Unit) {
    val settings by model.settings.state.collectAsState()
    SubPage(tr(R.string.menus), onBack) {
        Text(tr(R.string.menus_text), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        listOf(false to R.string.menus_files, true to R.string.menus_folders).forEach { (folder, title) ->
            Section(tr(title))
            GlassGroup {
                MenuAction.entries.filter { if (folder) it.folder else it.file }.forEachIndexed { i, a ->
                    if (i > 0) GlassDivider()
                    val id = a.id(folder)
                    SwitchSetting(a.icon, tr(a.label), null, id !in settings.hiddenActions) { on ->
                        model.settings.update { it.copy(hiddenActions = if (on) it.hiddenActions - id else it.hiddenActions + id) }
                    }
                }
            }
        }
        if (settings.hiddenActions.isNotEmpty()) {
            TextButton(onClick = { model.settings.update { it.copy(hiddenActions = emptySet()) } }, Modifier.align(Alignment.CenterHorizontally)) {
                Text(tr(R.string.menus_reset))
            }
        }
    }
}
