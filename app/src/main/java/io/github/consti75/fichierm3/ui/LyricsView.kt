package io.github.consti75.fichierm3.ui

import android.os.Build
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.player.FlowPath
import io.github.consti75.fichierm3.player.LyricLine
import io.github.consti75.fichierm3.player.LyricMotion
import io.github.consti75.fichierm3.player.LyricWord
import io.github.consti75.fichierm3.player.Lyrics
import io.github.consti75.fichierm3.player.PlayerHub
import io.github.consti75.fichierm3.player.PlayerState
import io.github.consti75.fichierm3.tr
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay

private const val DIM = 0.35f

/**
 * Songtext wie bei YouTube Music mit Morphe: große Schrift, die aktuelle Zeile hebt sich ab, die Wörter
 * füllen sich im Takt (wenn der Text Wort-Zeiten hat), alles andere ist blass und leicht unscharf.
 */
@Composable
internal fun LyricsView(s: PlayerState, hub: PlayerHub, full: Boolean, onFull: (Boolean) -> Unit, onSearch: () -> Unit) {
    val lyrics = s.lyrics ?: return NoLyrics(s, hub, onSearch)
    var size by remember { mutableStateOf(hub.lyricSize) }
    var roman by remember { mutableStateOf(hub.lyricRoman) }
    var translation by remember { mutableStateOf(hub.lyricTranslation) }
    var shift by remember(s.current?.id) { mutableLongStateOf(s.current?.let(hub::lyricShift) ?: 0) }
    var options by remember { mutableStateOf(false) }

    val language = LocalConfiguration.current.locales[0].language
    val shown = remember(lyrics) { lyrics.withGaps() }
    // Übersetzungen in einer anderen Sprache als der eigenen helfen nicht
    fun translated(l: LyricLine) = l.translation?.takeIf { l.translationLanguage == null || Locale.forLanguageTag(l.translationLanguage).language == language }

    val view = LocalView.current
    DisposableEffect(s.playing, lyrics.synced) {
        view.keepScreenOn = s.playing && lyrics.synced
        onDispose { view.keepScreenOn = false }
    }

    Box(Modifier.fillMaxSize()) {
        if (shown.synced) {
            SyncedLyrics(shown, s.playing, hub, shift, size, roman = { it.roman.takeIf { roman } }, translation = { if (translation) translated(it) else null })
        } else {
            LazyColumn(Modifier.fillMaxSize().fadingEdges(), contentPadding = PaddingValues(top = 48.dp, bottom = 48.dp)) {
                item { Text(lyrics.lines.joinToString("\n") { it.text }, Modifier.padding(horizontal = 8.dp), style = plainStyle(size)) }
                item { Source(lyrics) }
            }
        }
        Row(Modifier.align(Alignment.TopEnd), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            RoundButton(onClick = onSearch) { Icon(Icons.Outlined.Search, tr(R.string.lyrics_find), Modifier.size(20.dp)) }
            RoundButton(onClick = { options = true }) { Icon(Icons.Outlined.Tune, tr(R.string.lyrics_options), Modifier.size(20.dp)) }
            RoundButton(onClick = { onFull(!full) }) {
                Icon(if (full) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen, tr(if (full) R.string.lyrics_full_off else R.string.lyrics_full), Modifier.size(22.dp))
            }
        }
    }

    if (options) AppMenu(onDismiss = { options = false }, width = 320.dp) {
        MenuTitle(tr(R.string.lyrics_size))
        ChipRow {
            listOf(R.string.size_small, R.string.size_medium, R.string.size_large).forEachIndexed { i, label ->
                FilterChip(size == i, onClick = { size = i; hub.lyricSize = i }, label = { Text(tr(label)) })
            }
        }
        if (lyrics.lines.any { it.words.isNotEmpty() }) {
            MenuTitle(tr(R.string.lyrics_motion))
            MotionChips(hub)
        }
        if (lyrics.synced) s.current?.let { track ->
            fun set(ms: Long) { shift = ms.coerceIn(-10_000, 10_000); hub.setLyricShift(track, shift) }
            MenuTitle(tr(R.string.lyrics_shift) + if (shift != 0L) " · " + "%+.1f s".format(shift / 1000f) else "")
            ChipRow {
                FilterChip(false, onClick = { set(shift + 200) }, label = { Text(tr(R.string.lyrics_earlier)) })
                FilterChip(false, onClick = { set(shift - 200) }, label = { Text(tr(R.string.lyrics_later)) })
                if (shift != 0L) FilterChip(false, onClick = { set(0) }, label = { Text(tr(R.string.lyrics_shift_reset)) })
            }
        }
        if (lyrics.lines.any { it.roman != null }) MenuSwitch(tr(R.string.lyrics_roman), null, roman) { roman = it; hub.lyricRoman = it }
        if (lyrics.lines.any { translated(it) != null }) MenuSwitch(tr(R.string.lyrics_translation), null, translation) { translation = it; hub.lyricTranslation = it }
        MenuItem(Icons.Outlined.Search, tr(R.string.lyrics_find), tr(R.string.lyrics_find_sub)) { options = false; onSearch() }
    }
}

@Composable
private fun NoLyrics(s: PlayerState, hub: PlayerHub, onSearch: () -> Unit) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    val online by hub.onlineLyrics.collectAsState()
    if (s.lyricsLoading) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator()
        Text(tr(R.string.lyrics_searching), color = Color.White.copy(alpha = 0.7f))
    }
    else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tr(if (s.lyricsFailed) R.string.lyrics_failed else R.string.lyrics_none), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        when {
            s.lyricsOwn -> Button(onClick = hub::autoLyrics) { Text(tr(R.string.lyrics_auto)) }
            !online -> {
                Text(tr(R.string.lyrics_online_sub), textAlign = TextAlign.Center, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { hub.setOnlineLyrics(true) }) { Text(tr(R.string.lyrics_search_online)) }
            }
            s.lyricsFailed -> Button(onClick = hub::retryLyrics) { Text(tr(R.string.retry)) }
        }
        if (online) {
            if (!s.lyricsFailed && !s.lyricsOwn) Text(tr(R.string.lyrics_not_there), textAlign = TextAlign.Center, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onSearch) { Text(tr(R.string.lyrics_find)) }
        }
    }
}

/**
 * Unter dem Titelbild: die Zeile, die gerade gesungen wird (Antippen öffnet den ganzen Text), sonst
 * dass gesucht wird bzw. nichts gefunden wurde (Antippen: selbst suchen).
 */
@Composable
internal fun LiveLyric(s: PlayerState, hub: PlayerHub, onSearch: () -> Unit, onOpen: () -> Unit) {
    val online by hub.onlineLyrics.collectAsState()
    val lyrics = s.lyrics
    if (lyrics == null && online && !s.lyricsOwn && s.current != null) {
        Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(56.dp), contentAlignment = Alignment.Center) {
            if (s.lyricsLoading) Text(tr(R.string.lyrics_searching), color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium)
            else TextButton(onClick = onSearch) { Text(tr(R.string.lyrics_none) + " · " + tr(R.string.lyrics_find_self), color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center) }
        }
        return
    }
    if (lyrics?.synced != true) return
    val shown = remember(lyrics) { lyrics.withGaps() }
    val now = lyricClock(hub, s.playing, s.current?.let(hub::lyricShift) ?: 0)
    val motion by hub.lyricMotion.collectAsState()
    val current by remember(shown) { derivedStateOf { shown.lineAt(now() + 120) } }
    // Feste Höhe, damit das Titelbild darüber nicht bei jeder Zeile springt
    Box(
        Modifier.fillMaxWidth().padding(top = 8.dp).height(56.dp).clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = tr(R.string.player_lyrics), onClick = onOpen),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(current, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(180)) }, label = "live") { i ->
            val line = shown.lines.getOrNull(i)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when {
                    line == null -> Unit
                    line.text.isEmpty() -> Dots(line, true, now)
                    else -> SweepText(line.text, line.words, true, now, motion, smallStyle(1), TextAlign.Center, maxLines = 2) { 1f }
                }
            }
        }
    }
}

/** Bei jedem Bild die Stelle im Lied (gleichmäßig, siehe [SmoothClock]); gelesen wird sie nur beim Zeichnen, damit nichts neu aufgebaut wird. */
@Composable
private fun lyricClock(hub: PlayerHub, playing: Boolean, shift: Long): () -> Long {
    var at by remember { mutableLongStateOf(hub.positionNow()) }
    val offset by rememberUpdatedState(shift)
    LaunchedEffect(playing) {
        if (playing) while (true) withInfiniteAnimationFrameNanos { at = hub.lyricPosition(it) }
        // Angehalten: nur noch folgen, wenn jemand im Lied springt
        else hub.position.collect { if (abs(it - at) > 400) at = it }
    }
    return remember { { at + offset } }
}

@Composable
private fun RoundButton(onClick: () -> Unit, content: @Composable () -> Unit) =
    IconButton(onClick, Modifier.padding(2.dp).background(Color.Black.copy(alpha = 0.25f), CircleShape)) { content() }

@Composable
private fun Source(lyrics: Lyrics) {
    if (lyrics.source.isEmpty()) return
    Text(
        tr(R.string.lyrics_source, lyrics.source),
        Modifier.padding(start = 8.dp, top = 24.dp),
        style = MaterialTheme.typography.bodySmall,
        color = Color.White.copy(alpha = 0.5f),
    )
}

private fun plainStyle(size: Int) = TextStyle(fontSize = (16 + 3 * size).sp, lineHeight = (26 + 4 * size).sp, fontWeight = FontWeight.Medium)
private fun lineStyle(size: Int) = TextStyle(fontSize = (23 + 5 * size).sp, lineHeight = (30 + 6 * size).sp, fontWeight = FontWeight.Bold)
private fun smallStyle(size: Int) = TextStyle(fontSize = (15 + 2 * size).sp, lineHeight = (20 + 3 * size).sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun SyncedLyrics(
    lyrics: Lyrics,
    playing: Boolean,
    hub: PlayerHub,
    shift: Long,
    size: Int,
    roman: (LyricLine) -> String?,
    translation: (LyricLine) -> String?,
) {
    val now = lyricClock(hub, playing, shift)
    val motion by hub.lyricMotion.collectAsState()

    val current by remember(lyrics) { derivedStateOf { lyrics.lineAt(now() + 120) } }
    val list = rememberLazyListState()
    val dragged by list.interactionSource.collectIsDraggedAsState()
    var follow by remember { mutableStateOf(true) }
    LaunchedEffect(dragged) {
        if (dragged) follow = false
        else if (!follow) { delay(3_500); follow = true }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val anchor = maxHeight * 0.3f
        val anchorPx = with(androidx.compose.ui.platform.LocalDensity.current) { anchor.roundToPx() }
        var placed by remember(lyrics) { mutableStateOf(false) }
        LaunchedEffect(current, follow, lyrics, size, anchorPx) {
            if (!follow) return@LaunchedEffect
            val target = current.coerceAtLeast(0)
            // Abstand oben ist schon in contentPadding enthalten
            if (!placed) { list.scrollToItem(target); placed = true; return@LaunchedEffect }
            val item = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
            if (item != null) list.animateScrollBy(item.offset.toFloat(), tween(650, easing = FastOutSlowInEasing))
            else list.animateScrollToItem(target)
        }
        LazyColumn(
            Modifier.fillMaxSize().fadingEdges(),
            state = list,
            contentPadding = PaddingValues(top = anchor, bottom = maxHeight * 0.6f),
        ) {
            itemsIndexed(lyrics.lines) { i, line ->
                val active by remember(lyrics, line) {
                    derivedStateOf { i == current || (line.words.isNotEmpty() && now() in line.timeMs until maxOf(line.endMs, line.background?.endMs ?: 0)) }
                }
                LineBlock(
                    line, active, distance = if (follow) abs(i - current.coerceAtLeast(0)) else 0, size, now, motion,
                    roman(line), translation(line),
                    onClick = { follow = true; hub.seek((line.timeMs - shift).coerceAtLeast(0)) },
                )
            }
            item { Source(lyrics) }
        }
    }
}

@Composable
private fun LineBlock(
    line: LyricLine, active: Boolean, distance: Int, size: Int, now: () -> Long, motion: LyricMotion,
    roman: String?, translation: String?, onClick: () -> Unit,
) {
    val scale = animateFloatAsState(if (active) 1f else 0.94f, tween(350), label = "scale")
    val alpha = animateFloatAsState(if (active) 1f else DIM, tween(350), label = "alpha")
    val blur = animateFloatAsState(if (active) 0f else (distance * 0.9f).coerceAtMost(4f), tween(350), label = "blur")
    val align = if (line.right) TextAlign.End else TextAlign.Start
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                transformOrigin = TransformOrigin(if (line.right) 1f else 0f, 0.5f)
                val r = blur.value.dp.toPx()
                if (Build.VERSION.SDK_INT >= 31 && r > 0.5f) renderEffect = BlurEffect(r, r, TileMode.Decal)
            }
            // Duett: jede Stimme auf ihrer Seite
            .padding(start = if (line.right) 48.dp else 0.dp)
            .padding(vertical = 7.dp),
        horizontalAlignment = if (line.right) Alignment.End else Alignment.Start,
    ) {
        if (line.text.isEmpty()) return@Column Dots(line, active, now)
        val small = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
        roman?.let { Text(it, small.graphicsLayer { this.alpha = alpha.value }, style = smallStyle(size), textAlign = align, color = Color.White.copy(alpha = 0.8f)) }
        SweepText(line.text, line.words, active, now, motion, lineStyle(size), align) { alpha.value }
        // Hintergrundgesang erscheint nur, solange die Zeile dran ist
        Column(Modifier.fillMaxWidth().animateContentSize(tween(300))) {
            line.background?.takeIf { active }?.let { SweepText(it.text, it.words, true, now, motion, smallStyle(size), align) { 0.85f } }
        }
        translation?.let { Text(it, small.padding(top = 2.dp).graphicsLayer { this.alpha = alpha.value }, style = smallStyle(size), textAlign = align, color = Color.White.copy(alpha = 0.7f)) }
    }
}

/** Pause ohne Gesang: drei Punkte, die sich nacheinander füllen und ruhig „atmen“. */
@Composable
private fun Dots(line: LyricLine, active: Boolean, now: () -> Long) = Row(
    Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    repeat(3) { i ->
        Box(
            Modifier.size(11.dp).graphicsLayer {
                val done = if (active) ((now() - line.timeMs).toFloat() / (line.endMs - line.timeMs).coerceAtLeast(1)).coerceIn(0f, 1f) else 0f
                val part = (done * 3 - i).coerceIn(0f, 1f)
                alpha = DIM + (1 - DIM) * part
                val breath = if (active) 1f + 0.14f * sin(now() / 2400f * 2 * PI).toFloat() else 0.85f
                scaleX = breath
                scaleY = breath
            }.background(Color.White, CircleShape),
        )
    }
}

/** Ein Stück eines Worts in einer Bildschirmzeile. [from]/[to]: Fläche, die es beim Zeichnen belegt. */
private class Piece(val start: Long, val end: Long, val word: LyricWord, val left: Float, val right: Float, val rtl: Boolean, val row: Int) {
    var from = 0f
    var to = 0f
}

/** Eine Bildschirmzeile. [path]: Weg der hellen Kante (von rechts nach links gespiegelt), null bei gemischter Schreibrichtung. */
private class SweepRow(val pieces: List<Piece>) {
    val index = pieces[0].row
    val left = pieces.first().left
    val right = pieces.last().right
    val end = pieces.maxOf { it.end }
    val rtl = pieces[0].rtl
    val path: FlowPath? = if (pieces.any { it.rtl != rtl }) null else {
        val way = if (rtl) pieces.reversed() else pieces
        fun near(p: Piece) = (if (rtl) right - p.right else p.left - left).toDouble()
        fun far(p: Piece) = (if (rtl) right - p.left else p.right - left).toDouble()
        val knots = ArrayList<Pair<Double, Double>>()
        way.forEachIndexed { i, p ->
            knots += p.start.toDouble() to if (i == 0) 0.0 else (far(way[i - 1]) + near(p)) / 2
            // Vor einer Pause am Ende des Worts ankommen, sonst ohne Halt ins nächste
            val next = way.getOrNull(i + 1)
            if (next == null || next.start - p.end > 250) knots += p.end.toDouble() to far(p)
        }
        FlowPath.of(knots)
    }
}

private fun rowsOf(layout: TextLayoutResult, words: List<LyricWord>): List<SweepRow> {
    val all = ArrayList<Piece>()
    // Abgeschnittenes (…) zählt nicht mit
    val length = layout.getLineEnd(layout.lineCount - 1, visibleEnd = true)
    var at = 0
    for (w in words) {
        val first = at
        val last = minOf(at + w.text.trimEnd().length, length)
        at += w.text.length
        if (last <= first) continue
        (first until last).groupBy { layout.getLineForOffset(it) }.forEach { (row, chars) ->
            val boxes = chars.map(layout::getBoundingBox)
            fun time(c: Int) = w.startMs + (w.endMs - w.startMs) * (c - first) / (last - first)
            all += Piece(
                time(chars.first()), time(chars.last() + 1), w, boxes.minOf { it.left }, boxes.maxOf { it.right },
                layout.getBidiRunDirection(chars.first()) == ResolvedTextDirection.Rtl, row,
            )
        }
    }
    return all.groupBy { it.row }.toSortedMap().values.map { row ->
        val sorted = row.sortedBy { it.left }
        sorted.forEachIndexed { i, p ->
            p.from = if (i == 0) Float.NEGATIVE_INFINITY else sorted[i - 1].to
            p.to = sorted.getOrNull(i + 1)?.let { (p.right + it.left) / 2 } ?: Float.POSITIVE_INFINITY
        }
        SweepRow(sorted)
    }
}

/** Text, dessen Wörter mit der Musik hell werden, je nach [motion] fließend, mit scharfer Kante oder wortweise. */
@Composable
internal fun SweepText(text: String, words: List<LyricWord>, active: Boolean, now: () -> Long, motion: LyricMotion, style: TextStyle, align: TextAlign, maxLines: Int = Int.MAX_VALUE, alpha: () -> Float) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val rows = remember(layout, words) { layout?.takeIf { words.isNotEmpty() && it.layoutInput.text.text == text }?.let { rowsOf(it, words) }.orEmpty() }
    val sweep = active && rows.isNotEmpty()
    Text(
        text,
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                this.alpha = if (sweep) 1f else alpha()
                compositingStrategy = if (sweep) CompositingStrategy.Offscreen else CompositingStrategy.Auto
            }
            .drawWithContent { if (sweep) layout?.let { drawSweep(it, rows, now(), motion, 8.dp.toPx()) } else drawContent() }
            .padding(horizontal = 8.dp, vertical = 2.dp),
        onTextLayout = { layout = it },
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
        color = Color.White,
        style = if (active && motion == LyricMotion.FLOW) style.copy(shadow = Shadow(Color.White.copy(alpha = 0.4f), blurRadius = 22f)) else style,
    )
}

private fun ContentDrawScope.drawSweep(layout: TextLayoutResult, rows: List<SweepRow>, now: Long, motion: LyricMotion, padX: Float) {
    val padY = 2.dp.toPx()
    val flow = motion == LyricMotion.FLOW
    val lift = if (flow) 2.dp.toPx() else 0f
    val dim = Color.White.copy(alpha = DIM)
    rows.forEachIndexed { n, row ->
        val top = if (n == 0) 0f else layout.getLineTop(row.index) + padY
        val bottom = if (n == rows.lastIndex) size.height else layout.getLineTop(rows[n + 1].index) + padY
        val whole = flow && row.path != null
        for (p in row.pieces) {
            val done = if (now >= p.end) 1f else if (now <= p.start) 0f else (now - p.start).toFloat() / (p.end - p.start)
            val from = (p.from + padX).coerceIn(0f, size.width)
            val to = (p.to + padX).coerceIn(0f, size.width)
            if (to <= from) continue
            clipRect(from, top, to, bottom) {
                translate(top = -lift * FastOutSlowInEasing.transform(done)) { this@drawSweep.drawContent() }
            }
            if (whole) continue
            val area = Size(to - from, bottom - top)
            if (motion == LyricMotion.WORD || motion == LyricMotion.KARAOKE) {
                // Ganzes Wort auf einmal, kurz eingeblendet; Karaoke blendet es danach wieder ab
                val on = ((now - p.word.startMs) / 120f).coerceIn(0f, 1f)
                val off = if (motion == LyricMotion.KARAOKE) ((now - p.word.endMs) / 200f).coerceIn(0f, 1f) else 0f
                drawRect(Color.White.copy(alpha = DIM + (1 - DIM) * on * (1 - off)), Offset(from, top), area, blendMode = BlendMode.DstIn)
                continue
            }
            if (done >= 1f) continue
            val soft = if (flow) 18.dp.toPx() else 1.dp.toPx()
            drawRect(edge(p.left + padX, p.right + padX, done * (p.right - p.left), done, soft, p.rtl, dim), Offset(from, top), area, blendMode = BlendMode.DstIn)
        }
        if (!whole || now >= row.end) return@forEachIndexed
        // Eine einzige weiche Kante gleitet durch die ganze Zeile
        val way = row.path!!.at(now.toDouble()).toFloat()
        val width = row.right - row.left
        val brush = edge(row.left + padX, row.right + padX, way, if (width > 0) way / width else 1f, 30.dp.toPx(), row.rtl, dim)
        drawRect(brush, Offset(0f, top), Size(size.width, bottom - top), blendMode = BlendMode.DstIn)
    }
}

/** Heller Teil bis zur Kante, danach blass. Die Kante ist am Anfang ganz davor und am Ende ganz dahinter. */
private fun edge(left: Float, right: Float, way: Float, done: Float, soft: Float, rtl: Boolean, dim: Color): Brush =
    if (rtl) {
        val head = right - way - soft * done
        Brush.horizontalGradient(listOf(dim, Color.White), head, head + soft)
    } else {
        val head = left + way + soft * done
        Brush.horizontalGradient(listOf(Color.White, dim), head - soft, head)
    }

private val motionNames = listOf(R.string.lyrics_motion_flow, R.string.lyrics_motion_sharp, R.string.lyrics_motion_word, R.string.lyrics_motion_karaoke)

/** Auswahl, wie der Text mitläuft. */
@Composable
internal fun MotionChips(hub: PlayerHub) {
    val motion by hub.lyricMotion.collectAsState()
    ChipRow {
        LyricMotion.entries.forEach { m -> FilterChip(motion == m, onClick = { hub.setLyricMotion(m) }, label = { Text(tr(motionNames[m.ordinal])) }) }
    }
}

/** Beispielzeile, die in der gewählten Art läuft. */
@Composable
internal fun MotionPreview(hub: PlayerHub) {
    val motion by hub.lyricMotion.collectAsState()
    val text = tr(R.string.lyrics_motion_sub)
    val words = remember(text) {
        var at = 300L
        // Schriften ohne Leerzeichen: in kleinen Stücken
        val parts = if (' ' in text) text.split(' ').let { p -> p.mapIndexed { i, w -> if (i < p.lastIndex) "$w " else w } } else text.chunked(2)
        parts.map { p -> val ms = 140L + 55 * p.length; LyricWord(p, at, at + ms).also { at += ms } }
    }
    val around = words.last().endMs + 1200
    var at by remember { mutableLongStateOf(0) }
    LaunchedEffect(around) {
        var begin = -1L
        while (true) withInfiniteAnimationFrameNanos { if (begin < 0) begin = it; at = (it - begin) / 1_000_000 % around }
    }
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).background(Color(0xFF2A2440), RoundedCornerShape(16.dp)).padding(horizontal = 8.dp, vertical = 14.dp),
    ) { SweepText(text, words, true, { at }, motion, smallStyle(2), TextAlign.Start) { 1f } }
}

/** Oben und unten weich ausblenden. */
private fun Modifier.fadingEdges(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(
        Brush.verticalGradient(0f to Color.Transparent, 0.12f to Color.Black, 0.8f to Color.Black, 1f to Color.Transparent),
        blendMode = BlendMode.DstIn,
    )
}
