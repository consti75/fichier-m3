package io.github.consti75.fichierm3.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.RemoteFile
import io.github.consti75.fichierm3.player.Lyrics
import io.github.consti75.fichierm3.player.PlayerHub
import io.github.consti75.fichierm3.player.PlayerState
import io.github.consti75.fichierm3.player.SleepMode
import io.github.consti75.fichierm3.tr
import java.util.Locale

/** Höhe des Mini-Players samt Abstand zur Leiste darunter. */
val MINI_PLAYER_SPACE = 68.dp

fun formatDuration(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return if (s >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
    else String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
}

fun speedLabel(v: Float): String = (if (v % 1f == 0f) v.toInt().toString() else v.toString().trimEnd('0')) + "×"

/** Schmale Glas-Leiste über der Navigation, solange Musik läuft. Hochwischen oder antippen öffnet sie groß. */
@Composable
fun MiniPlayer(hub: PlayerHub, onOpen: () -> Unit) {
    val s by hub.state.collectAsState()
    val shape = RoundedCornerShape(20.dp)
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .height(60.dp)
                .glassFill(GlassBarDefaults.containerColor(), shape)
                .border(GlassBarDefaults.EdgeWidth, GlassBarDefaults.borderColor(), shape)
                .clip(shape)
                .clickable(onClick = onOpen)
                .pointerInput(Unit) {
                    var sum = 0f
                    detectVerticalDragGestures(onDragStart = { sum = 0f }, onDragEnd = { if (sum < -40.dp.toPx()) onOpen() }) { _, d -> sum += d }
                },
        ) {
            Row(Modifier.weight(1f).padding(start = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(s.art, 44.dp, 10.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    val sub = s.error ?: s.artist
                    if (sub.isNotEmpty()) {
                        Text(
                            sub,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (s.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = hub::toggle) {
                    Icon(if (s.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, tr(if (s.playing) R.string.pause else R.string.play))
                }
                IconButton(onClick = hub::next, enabled = s.queue.size > 1) { Icon(Icons.Filled.SkipNext, tr(R.string.player_next)) }
                IconButton(onClick = hub::stop) { Icon(Icons.Outlined.Close, tr(R.string.player_stop)) }
            }
            MiniProgress(hub, s.duration)
        }
    }
    Spacer(Modifier.height(8.dp))
}

/** Eigene Funktion, damit nur der Balken fünfmal pro Sekunde neu zeichnet. */
@Composable
private fun MiniProgress(hub: PlayerHub, duration: Long) {
    val at by hub.position.collectAsState()
    LinearProgressIndicator(
        progress = { if (duration > 0) (at.toFloat() / duration).coerceIn(0f, 1f) else 0f },
        modifier = Modifier.fillMaxWidth().height(2.dp),
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}

@Composable
private fun Cover(art: Bitmap?, size: Dp?, corner: Dp, modifier: Modifier = Modifier) {
    val box = (if (size != null) modifier.size(size) else modifier.aspectRatio(1f)).clip(RoundedCornerShape(corner))
    if (art != null) {
        val image = remember(art) { art.asImageBitmap() }
        Image(image, null, box, contentScale = ContentScale.Crop)
    } else {
        Box(box.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.MusicNote, null, Modifier.fillMaxSize(0.45f), tint = LocalContentColor.current.copy(alpha = 0.7f))
        }
    }
}

private enum class Panel { COVER, QUEUE, LYRICS }

/** Musik-Ansicht: großes Titelbild auf einem Hintergrund in dessen Farbe, unten Warteschlange und Songtext. */
@Composable
fun NowPlayingScreen(hub: PlayerHub, onClose: () -> Unit, onDownload: (RemoteFile) -> Unit) {
    val s by hub.state.collectAsState()
    var panel by rememberSaveable { mutableStateOf(Panel.COVER) }
    var menu by remember { mutableStateOf(false) }
    BackHandler { if (panel != Panel.COVER) panel = Panel.COVER else onClose() }

    val base = Color(0xFF101114)
    val tone by animateColorAsState(s.color ?: Color(0xFF3B4366), tween(600), label = "tone")
    val accent = Color.White
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = accent, onPrimary = Color.Black, surface = base, background = base,
            secondaryContainer = Color(0x33FFFFFF), onSecondaryContainer = Color.White,
        ),
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            BoxWithConstraints(
                Modifier.fillMaxSize()
                    .background(Brush.verticalGradient(listOf(tone, tone.copy(alpha = 0.45f).compositeOver(base), base)))
                    // Tipps nicht an die Seite dahinter durchlassen
                    .pointerInput(Unit) {
                        var sum = 0f
                        detectVerticalDragGestures(onDragStart = { sum = 0f }, onDragEnd = { if (sum > 90.dp.toPx()) onClose() }) { _, d -> sum += d }
                    }
                    .clickable(interactionSource = null, indication = null) {},
            ) {
                val wide = maxWidth > maxHeight
                Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onClose) { Icon(Icons.Outlined.KeyboardArrowDown, tr(R.string.close)) }
                        Text(
                            tr(R.string.player_track_of, s.index + 1, s.queue.size),
                            Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.75f),
                        )
                        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, tr(R.string.more)) }
                    }
                    if (wide) {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { PanelContent(panel, s, hub) }
                            Column(Modifier.weight(1f)) {
                                Controls(s, hub)
                                PanelTabs(panel) { panel = if (panel == it) Panel.COVER else it }
                            }
                        }
                    } else {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { PanelContent(panel, s, hub) }
                        Controls(s, hub)
                        PanelTabs(panel) { panel = if (panel == it) Panel.COVER else it }
                    }
                }
            }
            if (menu) PlayerMenu(hub, s, onDismiss = { menu = false }, onDownload = onDownload)
        }
    }
}

@Composable
private fun PanelContent(panel: Panel, s: PlayerState, hub: PlayerHub) {
    Crossfade(panel, label = "panel") { p ->
        when (p) {
            Panel.COVER -> BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val side = minOf(maxWidth, maxHeight, 460.dp) - 8.dp
                val scale by animateFloatAsState(if (s.playing) 1f else 0.92f, tween(250), label = "cover")
                Cover(
                    s.art, side.coerceAtLeast(40.dp), 20.dp,
                    Modifier
                        .graphicsLayer { scaleX = scale; scaleY = scale }
                        .pointerInput(Unit) {
                            var sum = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { sum = 0f },
                                onDragEnd = { if (sum < -60.dp.toPx()) hub.next() else if (sum > 60.dp.toPx()) hub.previous() },
                            ) { _, d -> sum += d }
                        },
                )
            }
            Panel.QUEUE -> QueueList(s, hub)
            Panel.LYRICS -> LyricsView(s, hub)
        }
    }
}

@Composable
private fun PanelTabs(panel: Panel, onPick: (Panel) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf(
            Triple(Panel.QUEUE, Icons.AutoMirrored.Outlined.PlaylistPlay, R.string.player_queue),
            Triple(Panel.LYRICS, Icons.Outlined.Lyrics, R.string.player_lyrics),
        ).forEach { (p, icon, label) ->
            val on = panel == p
            Row(
                Modifier.clip(CircleShape).background(Color.White.copy(alpha = if (on) 0.22f else 0.08f)).clickable { onPick(p) }
                    .heightIn(min = 44.dp).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(icon, null, Modifier.size(20.dp))
                Text(tr(label), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun Controls(s: PlayerState, hub: PlayerHub) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(s.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        val sub = listOf(s.artist, s.album).filter { it.isNotBlank() }.joinToString(" · ")
        if (sub.isNotEmpty()) {
            Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.7f))
        }
        s.error?.let { Text(it, color = Color(0xFFFFB4AB), style = MaterialTheme.typography.bodyMedium) }
        SeekBar(hub, s.duration)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { hub.setShuffle(!s.shuffle) }) {
                Icon(Icons.Outlined.Shuffle, tr(R.string.player_shuffle), tint = Color.White.copy(alpha = if (s.shuffle) 1f else 0.45f))
            }
            IconButton(onClick = hub::previous, Modifier.size(56.dp)) { Icon(Icons.Filled.SkipPrevious, tr(R.string.player_previous), Modifier.size(38.dp)) }
            Box(
                Modifier.size(72.dp).clip(CircleShape).background(Color.White).clickable(onClick = hub::toggle),
                contentAlignment = Alignment.Center,
            ) {
                if (s.buffering && s.playing && s.error == null) CircularProgressIndicator(Modifier.size(72.dp).padding(3.dp), color = Color.Black.copy(alpha = 0.35f), strokeWidth = 3.dp)
                Icon(
                    if (s.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    tr(if (s.playing) R.string.pause else R.string.play),
                    Modifier.size(40.dp),
                    tint = Color.Black,
                )
            }
            IconButton(onClick = hub::next, Modifier.size(56.dp)) { Icon(Icons.Filled.SkipNext, tr(R.string.player_next), Modifier.size(38.dp)) }
            IconButton(onClick = hub::cycleRepeat) {
                Icon(
                    if (s.repeat == Player.REPEAT_MODE_ONE) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat,
                    tr(R.string.player_repeat),
                    tint = Color.White.copy(alpha = if (s.repeat == Player.REPEAT_MODE_OFF) 0.45f else 1f),
                )
            }
        }
    }
}

/** Zeitleiste; beim Ziehen springt der Player erst beim Loslassen (jeder Sprung lädt neu). */
@Composable
fun SeekBar(hub: PlayerHub, duration: Long, modifier: Modifier = Modifier) {
    val at by hub.position.collectAsState()
    var drag by remember { mutableStateOf<Float?>(null) }
    val shown = drag ?: at.toFloat()
    val max = duration.coerceAtLeast(1).toFloat()
    Column(modifier) {
        Slider(
            value = shown.coerceIn(0f, max),
            onValueChange = { drag = it },
            onValueChangeFinished = { drag?.let { hub.seek(it.toLong()) }; drag = null },
            valueRange = 0f..max,
            enabled = duration > 0,
            colors = SliderDefaults.colors(
                thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                disabledThumbColor = Color.White.copy(alpha = 0.5f), disabledInactiveTrackColor = Color.White.copy(alpha = 0.2f),
            ),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text(formatDuration(shown.toLong()), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
            Spacer(Modifier.weight(1f))
            Text(formatDuration(duration), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
        }
    }
}

@Composable
private fun QueueList(s: PlayerState, hub: PlayerHub) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (s.index - 1).coerceAtLeast(0))
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(vertical = 8.dp)) {
        itemsIndexed(s.queue, key = { _, t -> t.id }) { i, t ->
            var menu by remember { mutableStateOf(false) }
            val on = i == s.index
            ListItem(
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) Color.White.copy(alpha = 0.14f) else Color.Transparent).clickable { hub.jumpTo(i) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent, headlineColor = Color.White, leadingIconColor = Color.White, trailingIconColor = Color.White),
                leadingContent = {
                    if (on) Icon(Icons.Outlined.GraphicEq, null) else Text("${i + 1}", Modifier.widthIn(min = 24.dp), textAlign = TextAlign.Center, color = Color.White.copy(alpha = 0.6f))
                },
                headlineContent = {
                    Text(PlayerHub.displayTitle(t.file.name), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (on) FontWeight.Bold else null)
                },
                trailingContent = {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, tr(R.string.more)) }
                        androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
                            if (!on) androidx.compose.material3.DropdownMenuItem(
                                text = { Text(tr(R.string.player_play_next)) },
                                onClick = { menu = false; hub.move(i, if (i < s.index) s.index else s.index + 1) },
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(tr(R.string.player_remove)) },
                                onClick = { menu = false; hub.removeAt(i) },
                            )
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun LyricsView(s: PlayerState, hub: PlayerHub) {
    val lyrics: Lyrics = s.lyrics ?: return Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (s.lyricsLoading) CircularProgressIndicator()
        else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr(R.string.lyrics_none), style = MaterialTheme.typography.titleMedium)
            Text(tr(R.string.lyrics_none_sub), textAlign = TextAlign.Center, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium)
            if (!hub.onlineLyrics) {
                FilterChip(false, onClick = { hub.onlineLyrics = true }, label = { Text(tr(R.string.lyrics_search_online)) })
                Text(tr(R.string.lyrics_online_sub), textAlign = TextAlign.Center, color = Color.White.copy(alpha = 0.55f), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    val position = hub.position.collectAsState()
    val line by remember(lyrics) { derivedStateOf { lyrics.lineAt(position.value + 150) } }
    val list = rememberLazyListState()
    LaunchedEffect(line, lyrics) {
        if (lyrics.synced && line >= 0 && !list.isScrollInProgress) list.animateScrollToItem((line - 2).coerceAtLeast(0))
    }
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        itemsIndexed(lyrics.lines) { i, l ->
            val on = !lyrics.synced || i == line
            Text(
                l.text.ifBlank { "♪" },
                Modifier.fillMaxWidth().then(if (lyrics.synced) Modifier.clickable(interactionSource = null, indication = null) { hub.seek(l.timeMs) } else Modifier),
                style = if (lyrics.synced) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                fontWeight = if (lyrics.synced) FontWeight.Bold else null,
                color = Color.White.copy(alpha = if (on) 1f else 0.4f),
            )
        }
        if (lyrics.source.isNotEmpty()) {
            item { Text(tr(R.string.lyrics_source, lyrics.source), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.5f)) }
        }
    }
}

val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
val SLEEP_MINUTES = listOf(10, 20, 30, 45, 60, 90)

/** Tempo, Einschlaf-Timer, A-B-Wiederholung und weitere Optionen; auch für Videos. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerMenu(hub: PlayerHub, s: PlayerState, onDismiss: () -> Unit, onDownload: ((RemoteFile) -> Unit)?, extra: @Composable () -> Unit = {}) {
    AppSheet(onDismiss) {
        extra()
        MenuTitle(tr(R.string.player_speed))
        ChipRow { SPEEDS.forEach { v -> FilterChip(s.speed == v, onClick = { hub.setSpeed(v) }, label = { Text(speedLabel(v)) }) } }
        val left = if (s.sleep == SleepMode.TIME) ((s.sleepAt - System.currentTimeMillis()) / 60_000 + 1).toInt() else 0
        MenuTitle(tr(R.string.player_sleep) + if (left > 0) " · " + tr(R.string.n_minutes, left) else "")
        ChipRow {
            FilterChip(s.sleep == SleepMode.OFF, onClick = { hub.setSleep(0) }, label = { Text(tr(R.string.off)) })
            FilterChip(s.sleep == SleepMode.END_OF_TRACK, onClick = { hub.setSleep(-1) }, label = { Text(tr(R.string.player_sleep_track)) })
            SLEEP_MINUTES.forEach { m -> FilterChip(false, onClick = { hub.setSleep(m) }, label = { Text(tr(R.string.n_minutes, m)) }) }
        }
        MenuTitle(tr(R.string.player_loop))
        ChipRow {
            FilterChip(
                s.loopStart != null,
                onClick = hub::markLoop,
                label = {
                    Text(
                        when {
                            s.loopStart == null -> tr(R.string.player_loop_start)
                            s.loopEnd == null -> "A ${formatDuration(s.loopStart)} · " + tr(R.string.player_loop_end)
                            else -> "A ${formatDuration(s.loopStart)} – B ${formatDuration(s.loopEnd)} · " + tr(R.string.player_loop_off)
                        },
                    )
                },
            )
        }
        if (!s.video) {
            MenuTitle(tr(R.string.player_fade))
            ChipRow {
                listOf(0, 2, 4, 8).forEach { v ->
                    FilterChip(s.fadeSeconds == v, onClick = { hub.setFade(v) }, label = { Text(if (v == 0) tr(R.string.off) else "$v s") })
                }
            }
        }
        MenuSwitch(tr(R.string.player_skip_silence), tr(R.string.player_skip_silence_sub), s.skipSilence, hub::setSkipSilence)
        if (!s.video) {
            var online by remember { mutableStateOf(hub.onlineLyrics) }
            MenuSwitch(tr(R.string.lyrics_search_online), tr(R.string.lyrics_online_sub), online) { online = it; hub.onlineLyrics = it }
        }
        s.current?.file?.let { f ->
            if (onDownload != null) SheetAction(Icons.Outlined.CloudDownload, tr(R.string.download), null, { onDismiss(); onDownload(f) })
        }
        if (!s.video) SheetAction(Icons.Outlined.StopCircle, tr(R.string.player_stop), null, { onDismiss(); hub.stop() })
    }
}

@Composable
fun MenuTitle(text: String) =
    Text(text, Modifier.padding(start = 20.dp, top = 14.dp, end = 20.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipRow(content: @Composable () -> Unit) =
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
private fun MenuSwitch(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) = ListItem(
    modifier = Modifier.padding(top = 6.dp).clickable { onChange(!on) },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    headlineContent = { Text(title) },
    supportingContent = { Text(sub) },
    trailingContent = { Switch(on, onChange) },
)
