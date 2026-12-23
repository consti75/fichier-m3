package io.github.consti75.fichierm3.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.reader.PageMode
import io.github.consti75.fichierm3.reader.Pages
import io.github.consti75.fichierm3.reader.ReadKind
import io.github.consti75.fichierm3.reader.ReadMarks
import io.github.consti75.fichierm3.reader.ReaderState
import io.github.consti75.fichierm3.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Seiten, die zusammen gezeigt werden: einzeln, oder quer das Titelblatt und danach immer zwei. */
internal fun spreadsOf(count: Int, two: Boolean): List<List<Int>> =
    if (!two || count < 2) List(count) { listOf(it) }
    else listOf(listOf(0)) + (1 until count).chunked(2)

/** Comics, PDFs und Bilder aus Archiven: blättern, von rechts nach links oder durchlaufend. */
@Composable
internal fun PageReader(state: ReaderState, pages: Pages, actions: ReaderActions) {
    val context = LocalContext.current
    val marks = remember { ReadMarks.get(context) }
    val key = state.source.key
    val remember = state.images == null
    var mode by remember { mutableStateOf(marks.ownMode(key) ?: if (pages.rightToLeft == true) PageMode.RTL else marks.mode(state.kind)) }
    var two by remember { mutableStateOf(marks.twoPages) }
    var page by rememberSaveable { mutableIntStateOf((state.start ?: marks.place(key)?.toIntOrNull() ?: 0).coerceIn(0, pages.count - 1)) }
    /** Seite, zu der gesprungen werden soll (Regler). */
    var jump by remember { mutableStateOf<Int?>(null) }
    var bars by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }

    BackHandler(onBack = actions.onClose)
    ReadingWindow(hideBars = !bars)
    LaunchedEffect(page) {
        pages.focus(page)
        if (remember) marks.setPlace(key, page.toString())
    }

    CompositionLocalProvider(LocalContentColor provides Color.White) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
            val wide = maxWidth > maxHeight
            val spreads = remember(wide, two, mode) { spreadsOf(pages.count, wide && two && state.kind == ReadKind.COMIC && mode != PageMode.SCROLL) }
            if (mode == PageMode.SCROLL) ScrollPages(pages, page, jump, onJumped = { jump = null }, onPage = { page = it }, onTap = { bars = !bars })
            else key(mode, spreads.size) {
                PagedPages(pages, spreads, mode == PageMode.RTL, page, jump, onJumped = { jump = null }, onPage = { page = it }, onTap = { bars = !bars }, onEnd = { bars = true })
            }

            AnimatedVisibility(bars, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
                Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.6f)).statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = actions.onClose) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.back)) }
                    Text(state.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.Tune, tr(R.string.reader_mode)) }
                }
            }
            AnimatedVisibility(bars, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
                Column(
                    Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.6f)).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val next = state.next()
                    if (next != null && page >= spreads.last().first()) TextButton(onClick = { actions.onNext(next) }) {
                        Icon(Icons.AutoMirrored.Outlined.MenuBook, null, tint = Color.White)
                        Text(tr(R.string.reader_next, next.name), Modifier.padding(start = 8.dp), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (pages.count > 1) PageSlider(page, pages.count, mode == PageMode.RTL) { jump = it }
                    Text(tr(R.string.reader_page, page + 1, pages.count), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

    if (menu) AppMenu(onDismiss = { menu = false }) {
        MenuTitle(tr(R.string.reader_mode))
        ChipRow {
            listOf(PageMode.PAGES to R.string.reader_mode_pages, PageMode.RTL to R.string.reader_mode_rtl, PageMode.SCROLL to R.string.reader_mode_scroll).forEach { (m, label) ->
                FilterChip(mode == m, onClick = { mode = m; marks.setMode(key, state.kind, m) }, label = { Text(tr(label)) })
            }
        }
        if (state.kind == ReadKind.COMIC && mode != PageMode.SCROLL) MenuSwitch(tr(R.string.reader_two), null, two) { two = it; marks.twoPages = it }
        if (state.images == null) FileItems(actions) { menu = false }
    }
}

/** Menüpunkte, die es bei jeder gelesenen Datei gibt. */
@Composable
internal fun FileItems(actions: ReaderActions, onDone: () -> Unit) {
    if (actions.onDownload == null && actions.onExternal == null) return
    MenuDivider()
    actions.onDownload?.let { MenuItem(Icons.Outlined.CloudDownload, tr(R.string.download)) { onDone(); it() } }
    actions.onExternal?.let { MenuItem(Icons.AutoMirrored.Outlined.OpenInNew, tr(R.string.reader_external)) { onDone(); it() } }
}

@Composable
private fun PageSlider(page: Int, count: Int, rtl: Boolean, onJump: (Int) -> Unit) {
    var drag by remember { mutableStateOf<Float?>(null) }
    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Slider(
            value = drag ?: page.toFloat(),
            onValueChange = { drag = it },
            onValueChangeFinished = { drag?.let { onJump(it.roundToInt()) }; drag = null },
            valueRange = 0f..(count - 1).toFloat(),
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.3f)),
        )
    }
    drag?.let { Text(tr(R.string.reader_page, it.roundToInt() + 1, count), style = MaterialTheme.typography.titleLarge) }
}

@Composable
private fun PagedPages(
    pages: Pages, spreads: List<List<Int>>, rtl: Boolean, page: Int, jump: Int?,
    onJumped: () -> Unit, onPage: (Int) -> Unit, onTap: () -> Unit, onEnd: () -> Unit,
) {
    fun spreadOf(p: Int) = spreads.indexOfFirst { p in it }.coerceAtLeast(0)
    val pager = rememberPagerState(spreadOf(page)) { spreads.size }
    val scope = rememberCoroutineScope()
    val report by rememberUpdatedState(onPage)
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.drop(1).collect { report(spreads[it].first()) } }
    LaunchedEffect(jump) { jump?.let { pager.scrollToPage(spreadOf(it)); onPage(it); onJumped() } }

    HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, reverseLayout = rtl) { i ->
        Zoomable(i, active = i == pager.settledPage, onTap = { x ->
            // Am Rand tippen blättert, in der Mitte erscheint das Menü
            val step = if (x < 0.28f) -1 else if (x > 0.72f) 1 else 0
            val to = pager.currentPage + if (rtl) -step else step
            when {
                step == 0 -> onTap()
                to in spreads.indices -> scope.launch { pager.animateScrollToPage(to) }
                else -> onEnd()
            }
        }) { zoom ->
            Row(zoom, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                val shown = if (rtl) spreads[i].reversed() else spreads[i]
                shown.forEachIndexed { n, p ->
                    PageImage(
                        pages, p, 3000, Modifier.weight(1f).fillMaxHeight(), ContentScale.Fit,
                        // Zwei Seiten stoßen in der Mitte aneinander
                        if (shown.size == 1) Alignment.Center else if (n == 0) Alignment.CenterEnd else Alignment.CenterStart,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScrollPages(pages: Pages, page: Int, jump: Int?, onJumped: () -> Unit, onPage: (Int) -> Unit, onTap: () -> Unit) {
    val list = rememberLazyListState(page)
    val side = rememberScrollState()
    var zoom by remember { mutableFloatStateOf(1f) }
    val tap by rememberUpdatedState(onTap)
    val report by rememberUpdatedState(onPage)
    // Es zählt die Seite in der Mitte des Bildschirms, ganz unten die letzte
    val middle by remember {
        derivedStateOf {
            val info = list.layoutInfo
            val at = (info.viewportStartOffset + info.viewportEndOffset) / 2
            if (!list.canScrollForward && info.visibleItemsInfo.isNotEmpty()) info.visibleItemsInfo.last().index
            else info.visibleItemsInfo.lastOrNull { it.offset <= at }?.index ?: list.firstVisibleItemIndex
        }
    }
    LaunchedEffect(Unit) { snapshotFlow { middle }.drop(1).collect { report(it) } }
    LaunchedEffect(jump) { jump?.let { list.scrollToItem(it); onPage(it); onJumped() } }

    fun zoomTo(target: Float, x: Float, y: Float) {
        val z = target.coerceIn(1f, 4f)
        val by = z / zoom
        if (by == 1f) return
        val down = (list.firstVisibleItemScrollOffset + y) * (by - 1)
        val right = (side.value + x) * (by - 1)
        zoom = z
        list.dispatchRawDelta(down)
        side.dispatchRawDelta(right)
    }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { tap() }, onDoubleTap = { zoomTo(if (zoom > 1f) 1f else 2f, it.x, it.y) })
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.count { it.pressed } > 1) {
                            val c = event.calculateCentroid()
                            zoomTo(zoom * event.calculateZoom(), c.x, c.y)
                            val pan = event.calculatePan()
                            list.dispatchRawDelta(-pan.y)
                            side.dispatchRawDelta(-pan.x)
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        val width = maxWidth
        // Auf dem Tablet quer nicht riesig über die ganze Breite
        val base = if (maxWidth > maxHeight) minOf(maxWidth, maxHeight * 1.1f) else maxWidth
        Box(Modifier.fillMaxSize().horizontalScroll(side), contentAlignment = Alignment.TopCenter) {
            LazyColumn(Modifier.width(maxOf(width, base * zoom)).fillMaxHeight(), state = list, horizontalAlignment = Alignment.CenterHorizontally) {
                items(pages.count) { p ->
                    PageImage(pages, p, 2200, Modifier.width(base * zoom).aspectRatio(1f / pages.ratio(p).coerceIn(0.05f, 60f)), ContentScale.FillWidth, Alignment.TopCenter)
                }
            }
        }
    }
}

@Composable
private fun PageImage(pages: Pages, page: Int, width: Int, modifier: Modifier, scale: ContentScale, align: Alignment) {
    var bitmap by remember(page) { mutableStateOf<Bitmap?>(pages.ready(page)) }
    var error by remember(page) { mutableStateOf<String?>(null) }
    var attempt by remember(page) { mutableIntStateOf(0) }
    LaunchedEffect(page, attempt) {
        if (bitmap != null) return@LaunchedEffect
        error = null
        try {
            bitmap = pages.bitmap(page, width)
            if (bitmap == null) error = tr(R.string.image_unreadable)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = readError(e)
        }
    }
    val b = bitmap
    Box(modifier, contentAlignment = align) {
        when {
            b != null -> Image(remember(b) { b.asImageBitmap() }, tr(R.string.reader_page, page + 1, pages.count), Modifier.fillMaxSize(), alignment = align, contentScale = scale)
            error != null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(error.orEmpty(), Modifier.padding(16.dp))
                TextButton(onClick = { attempt++ }) { Text(tr(R.string.retry), color = Color.White) }
            }
            else -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
        }
    }
}
