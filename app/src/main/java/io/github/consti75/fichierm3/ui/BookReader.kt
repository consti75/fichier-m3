package io.github.consti75.fichierm3.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Toc
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.reader.Book
import io.github.consti75.fichierm3.reader.ReadMarks
import io.github.consti75.fichierm3.reader.ReaderState
import io.github.consti75.fichierm3.tr
import java.io.ByteArrayInputStream

private const val HOST = "book.invalid"

private fun Color.css() = "#%06x".format(toArgb() and 0xFFFFFF)

/** Gestaltung der Kapitel: Schrift und Farben der App, Bilder nie breiter als der Bildschirm. */
internal fun bookCss(background: Color, text: Color, link: Color): String {
    val dark = background.luminance() < 0.5f
    return "html,body{background:${background.css()}!important;color:${text.css()};margin:0!important;}" +
        "body{padding:12px 20px 48px!important;max-width:42em;margin:0 auto!important;line-height:1.6;overflow-wrap:break-word;}" +
        "p:has(>img:only-child){text-indent:0!important;}img,svg,video{max-width:100%!important;height:auto;}pre{white-space:pre-wrap;}table{max-width:100%;}a{color:${link.css()}!important;}" +
        // Bücher mit fester schwarzer Schrift sind im Dunkeln sonst nicht zu lesen
        "body *:not(img):not(svg):not(svg *){background-color:transparent!important;}" +
        if (dark) "body *:not(a):not(img):not(svg):not(svg *){color:inherit!important;}" else ""
}

/** E-Books (EPUB). Die Kapitel sind HTML; gezeigt werden sie ohne JavaScript und ohne Internet, nur aus der Datei. */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun BookReader(state: ReaderState, book: Book, actions: ReaderActions) {
    val context = LocalContext.current
    val marks = remember { ReadMarks.get(context) }
    val key = state.source.key
    val place = remember { marks.place(key)?.split(':').orEmpty() }
    var chapter by remember { mutableIntStateOf((place.getOrNull(0)?.toIntOrNull() ?: 0).coerceIn(0, book.chapters.lastIndex)) }
    /** Wohin im Kapitel: Anteil (0…1) oder Sprungmarke. */
    var target by remember { mutableStateOf<Any>(place.getOrNull(1)?.toFloatOrNull() ?: 0f) }
    var visit by remember { mutableIntStateOf(0) }
    var size by remember { mutableIntStateOf(marks.textSize) }
    var menu by remember { mutableStateOf(false) }
    var contents by remember { mutableStateOf(false) }
    var web by remember { mutableStateOf<WebView?>(null) }

    fun go(to: Int, at: Any = 0f) {
        if (to !in book.chapters.indices) return
        chapter = to
        target = at
        visit++
        marks.setPlace(key, "$to:${at as? Float ?: 0f}")
    }

    KeepAwake()
    BackHandler { if (contents) contents = false else actions.onClose() }
    val colors = MaterialTheme.colorScheme
    val css = remember(colors) { bookCss(colors.background, colors.onBackground, colors.primary) }
    val haze = rememberGlassHaze()

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                modifier = Modifier.glassTopBar(haze),
                colors = glassTopBarColors(),
                navigationIcon = { IconButton(onClick = actions.onClose) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.back)) } },
                title = { Text(book.title.ifEmpty { state.title }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    if (book.contents.isNotEmpty()) IconButton(onClick = { contents = true }) { Icon(Icons.AutoMirrored.Outlined.Toc, tr(R.string.reader_contents)) }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.Tune, tr(R.string.reader_mode)) }
                },
            )
        },
        bottomBar = {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { go(chapter - 1) }, enabled = chapter > 0) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, tr(R.string.reader_chapter_back)) }
                Text(
                    listOfNotNull(book.titleOf(chapter), "${chapter + 1} / ${book.chapters.size}").joinToString(" · "),
                    Modifier.weight(1f).then(if (book.contents.isNotEmpty()) Modifier.clickable { contents = true } else Modifier),
                    textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                )
                IconButton(onClick = { go(chapter + 1) }, enabled = chapter < book.chapters.lastIndex) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, tr(R.string.reader_chapter_next)) }
            }
        },
    ) { padding ->
        AndroidView(
            modifier = Modifier.fillMaxSize().padding(padding),
            factory = { c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    setBackgroundColor(colors.background.toArgb())
                    webViewClient = object : WebViewClient() {
                        // Alles kommt aus dem Buch; andere Adressen bekommen nichts, damit kein Buch heimlich nach Hause funkt
                        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                            val path = request.url.path.orEmpty().trimStart('/')
                            val r = if (request.url.host != HOST) null else runCatching {
                                if (request.isForMainFrame) book.chapter(path, css) else book.resource(path)
                            }.getOrNull()
                            return if (r != null) WebResourceResponse(r.type, if (r.type.startsWith("text/") || r.type.contains("xml")) "UTF-8" else null, r.data)
                            else WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                        }

                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            if (request.url.host == HOST) {
                                go(book.chapterOf(request.url.path.orEmpty().trimStart('/')), request.url.fragment.orEmpty())
                            } else if (request.url.scheme in setOf("http", "https", "mailto")) {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, request.url))
                                } catch (_: ActivityNotFoundException) {
                                    toast(context, tr(R.string.no_app))
                                }
                            }
                            return true
                        }

                        override fun onPageFinished(view: WebView, url: String) {
                            val at = target as? Float ?: return
                            if (at > 0f) restore(view, at, 12)
                        }
                    }
                    setOnScrollChangeListener { v, _, y, _, _ ->
                        val height = (v as WebView).contentHeight * resources.displayMetrics.density
                        if (height > 0) marks.setPlace(key, "$chapter:%.4f".format(java.util.Locale.ROOT, (y / height).coerceIn(0f, 1f)))
                    }
                    web = this
                }
            },
            onRelease = { it.destroy() },
        )
    }
    LaunchedEffect(web, visit, css) {
        web?.loadUrl(Uri.Builder().scheme("https").authority(HOST).path(book.chapters[chapter]).fragment((target as? String)?.ifEmpty { null }).build().toString())
    }
    LaunchedEffect(web, size) { web?.settings?.textZoom = size }

    if (contents) Contents(book, chapter, onClose = { contents = false }) { contents = false; go(it.chapter, it.mark.ifEmpty { 0f }) }
    if (menu) AppMenu(onDismiss = { menu = false }) {
        TextSizeRow(size) { size = it; marks.textSize = it }
        FileItems(actions) { menu = false }
    }
}

/** Die Höhe steht erst kurz nach dem Laden fest: ein paar Mal versuchen. */
private fun restore(view: WebView, at: Float, tries: Int) {
    val height = view.contentHeight * view.resources.displayMetrics.density
    if (height > view.height) view.scrollTo(0, (height * at).toInt())
    else if (tries > 0) view.postDelayed({ restore(view, at, tries - 1) }, 80)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Contents(book: Book, chapter: Int, onClose: () -> Unit, onPick: (Book.Entry) -> Unit) {
    val here = remember { book.contents.indexOfLast { it.chapter <= chapter } }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                colors = glassTopBarColors(),
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.back)) } },
                title = { Text(tr(R.string.reader_contents)) },
            )
            LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), state = rememberLazyListState((here - 3).coerceAtLeast(0))) {
                itemsIndexed(book.contents) { i, e ->
                    Text(
                        e.title,
                        Modifier.fillMaxWidth().clickable { onPick(e) }.padding(start = (20 + 18 * e.level).dp, end = 20.dp, top = 13.dp, bottom = 13.dp),
                        color = if (i == here) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                        fontWeight = if (i == here || e.level == 0) FontWeight.Medium else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

/** Schrift kleiner und größer. */
@Composable
internal fun TextSizeRow(size: Int, onSize: (Int) -> Unit) {
    MenuTitle(tr(R.string.lyrics_size))
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { onSize((size - 10).coerceAtLeast(60)) }, enabled = size > 60) { Text("A−") }
        Text("$size %", Modifier.weight(1f), textAlign = TextAlign.Center)
        OutlinedButton(onClick = { onSize((size + 10).coerceAtMost(220)) }, enabled = size < 220) { Text("A+", style = MaterialTheme.typography.titleMedium) }
    }
}
