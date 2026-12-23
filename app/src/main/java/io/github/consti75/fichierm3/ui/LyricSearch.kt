package io.github.consti75.fichierm3.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.player.LyricHit
import io.github.consti75.fichierm3.player.LyricSource
import io.github.consti75.fichierm3.player.PlayerHub
import io.github.consti75.fichierm3.player.PlayerState
import io.github.consti75.fichierm3.player.SongMatch
import io.github.consti75.fichierm3.player.SourceChoice
import io.github.consti75.fichierm3.player.songOf
import io.github.consti75.fichierm3.tr

/**
 * Songtext von Hand suchen oder wechseln: Titel und Interpret ändern, aus den Treffern aller Quellen
 * wählen. Sucht beim Öffnen sofort mit den Angaben der Datei.
 */
@Composable
internal fun LyricSearch(s: PlayerState, hub: PlayerHub, onClose: () -> Unit, onChosen: () -> Unit) {
    val start = remember(s.current?.id) { songOf(s.title, s.artist) }
    var title by rememberSaveable(s.current?.id) { mutableStateOf(start.first) }
    var artist by rememberSaveable(s.current?.id) { mutableStateOf(start.second) }
    var sources by rememberSaveable { mutableStateOf(false) }
    var asked by remember(s.current?.id) { mutableStateOf(start) }
    var round by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val hits = remember { mutableStateListOf<LyricHit>() }
    val focus = LocalFocusManager.current

    LaunchedEffect(asked, round, sources) {
        if (sources) return@LaunchedEffect
        hits.clear()
        if (asked.first.isBlank()) return@LaunchedEffect
        busy = true
        try {
            hub.searchLyrics(asked.first, asked.second).collect { hit ->
                hits += hit
                // Passende Länge zuerst, dann die genauesten, dann nach Quelle
                val order = hub.lyricSources.value.map { it.source }
                val sorted = hits.sortedWith(compareBy({ !SongMatch.lengthFits(s.duration, it.found.durationMs) }, { -it.found.lyrics.rank }, { order.indexOf(it.source) }))
                hits.clear()
                hits.addAll(sorted)
            }
        } finally {
            busy = false
        }
    }
    fun search() { focus.clearFocus(); asked = title.trim() to artist.trim(); round++ }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (sources) sources = false else onClose() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.back)) }
            Text(tr(if (sources) R.string.lyrics_sources else R.string.lyrics_find), Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleLarge)
            if (!sources) IconButton(onClick = { focus.clearFocus(); sources = true }) { Icon(Icons.Outlined.Tune, tr(R.string.lyrics_sources)) }
        }
        if (sources) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { SourceList(hub) }
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        title, { title = it }, Modifier.fillMaxWidth(), label = { Text(tr(R.string.lyrics_find_title)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    )
                    OutlinedTextField(
                        artist, { artist = it }, Modifier.fillMaxWidth(), label = { Text(tr(R.string.lyrics_find_artist)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { search() }),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Button(onClick = ::search, enabled = title.isNotBlank()) {
                            Icon(Icons.Outlined.Search, null, Modifier.size(20.dp))
                            Text(tr(R.string.search), Modifier.padding(start = 8.dp))
                        }
                        if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                    }
                }
            }
            items(hits) { HitCard(it, s) { hub.chooseLyrics(it.found); onChosen() } }
            if (!busy && hits.isEmpty()) item { Text(tr(R.string.lyrics_find_none), Modifier.padding(vertical = 12.dp), color = LocalContentColor.current.copy(alpha = 0.7f)) }
            item {
                Column {
                    if (s.lyricsOwn) TextButton(onClick = { hub.autoLyrics(); onChosen() }) {
                        Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(20.dp))
                        Text(tr(R.string.lyrics_auto), Modifier.padding(start = 8.dp))
                    }
                    if (s.lyrics != null) TextButton(onClick = { hub.chooseLyrics(null); onClose() }) {
                        Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(20.dp))
                        Text(tr(R.string.lyrics_hide), Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun HitCard(hit: LyricHit, s: PlayerState, onClick: () -> Unit) {
    val f = hit.found
    val fits = SongMatch.lengthFits(s.duration, f.durationMs)
    val soft = LocalContentColor.current.copy(alpha = 0.7f)
    val current = s.lyrics == f.lyrics
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(LocalContentColor.current.copy(alpha = if (current) 0.24f else 0.10f))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            hit.source.title + " · " + tr(when (f.lyrics.rank) { 2 -> R.string.lyrics_kind_word; 1 -> R.string.lyrics_kind_line; else -> R.string.lyrics_kind_plain }),
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
        )
        val about = listOf(f.title, f.artist).filter { it.isNotBlank() }.joinToString(" – ")
        val length = if (f.durationMs > 0) formatDuration(f.durationMs) else ""
        if (about.isNotEmpty() || length.isNotEmpty()) Text(
            listOf(about, length).filter { it.isNotEmpty() }.joinToString(" · ") + if (fits) "" else " · " + tr(R.string.lyrics_other_length),
            style = MaterialTheme.typography.bodySmall, color = soft, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Text(
            f.lyrics.lines.map { it.text }.filter { it.isNotBlank() }.take(2).joinToString("\n"),
            Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

private val ROW = 68.dp

/** Songtext-Quellen: ein- und ausschalten, am Griff in die gewünschte Reihenfolge ziehen. */
@Composable
internal fun ColumnScope.SourceList(hub: PlayerHub) {
    val saved by hub.lyricSources.collectAsState()
    var list by remember(saved) { mutableStateOf(saved) }
    var dragged by remember { mutableStateOf<LyricSource?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    fun moved(source: LyricSource, by: Int): List<SourceChoice>? {
        val from = list.indexOfFirst { it.source == source }
        val to = from + by
        return if (from < 0 || to !in list.indices) null else list.toMutableList().apply { add(to, removeAt(from)) }
    }

    Text(
        tr(R.string.lyrics_sources_text), Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium, color = LocalContentColor.current.copy(alpha = 0.7f),
    )
    list.forEachIndexed { i, choice ->
        val source = choice.source
        key(source) {
            val held = dragged == source
            val lift by animateFloatAsState(if (held) 1.02f else 1f, label = "lift")
            val move by rememberUpdatedState(::moved)
            val up = tr(R.string.move_up)
            val down = tr(R.string.move_down)
            Row(
                Modifier.fillMaxWidth().height(ROW).zIndex(if (held) 1f else 0f)
                    .graphicsLayer { translationY = if (held) offset else 0f; scaleX = lift; scaleY = lift }
                    .padding(horizontal = 12.dp, vertical = 3.dp).clip(RoundedCornerShape(16.dp))
                    .background(LocalContentColor.current.copy(alpha = if (held) 0.20f else 0.07f))
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(up) { move(source, -1)?.let(hub::setLyricSources) != null },
                            CustomAccessibilityAction(down) { move(source, 1)?.let(hub::setLyricSources) != null },
                        )
                    }
                    .padding(end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.DragHandle, tr(R.string.lyrics_sources_drag, source.title),
                    Modifier.pointerInput(source) {
                        // Werte direkt setzen (keine Animation je Ereignis), Tausch ab halber Zeilenhöhe
                        val row = ROW.toPx()
                        detectVerticalDragGestures(
                            onDragStart = { dragged = source; offset = 0f },
                            onDragEnd = { dragged = null; hub.setLyricSources(list) },
                            onDragCancel = { dragged = null; list = hub.lyricSources.value },
                        ) { change, d ->
                            change.consume()
                            offset += d
                            while (offset > row / 2) { list = move(source, 1) ?: break; offset -= row }
                            while (offset < -row / 2) { list = move(source, -1) ?: break; offset += row }
                        }
                    }.padding(16.dp).size(24.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text("${i + 1}. ${source.title}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        source.site,
                        style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(choice.on, { on -> hub.setLyricSources(list.map { if (it.source == source) it.copy(on = on) else it }) })
            }
        }
    }
    TextButton(onClick = { hub.setLyricSources(null) }, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)) { Text(tr(R.string.lyrics_sources_reset)) }
}

/** Einstellungen → Songtexte. */
@Composable
internal fun LyricSettingsScreen(hub: PlayerHub, onBack: () -> Unit) = SubPage(tr(R.string.player_lyrics), onBack) {
    val on by hub.onlineLyrics.collectAsState()
    Section(tr(R.string.lyrics_motion))
    MotionPreview(hub)
    MotionChips(hub)
    MenuSwitch(tr(R.string.lyrics_search_online), tr(R.string.lyrics_online_sub), on, hub::setOnlineLyrics)
    if (on) {
        Section(tr(R.string.lyrics_sources))
        SourceList(hub)
    }
}
