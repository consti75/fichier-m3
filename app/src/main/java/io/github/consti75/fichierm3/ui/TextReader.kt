package io.github.consti75.fichierm3.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.reader.ReadMarks
import io.github.consti75.fichierm3.reader.ReaderState
import io.github.consti75.fichierm3.reader.decodeText
import io.github.consti75.fichierm3.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.os.ParcelFileDescriptor

private const val TEXT_LIMIT = 3_000_000
/** Längere Zeilen (z. B. gepacktes JSON) werden geteilt, sonst dauert die Anzeige ewig. */
private const val LINE_LIMIT = 2_000
private val PROSE = setOf("txt", "text", "md", "markdown", "")

internal class TextContent(val lines: List<String>, val cut: Boolean)

internal fun splitLines(text: String): List<String> = text.split('\n').flatMap { l -> if (l.length <= LINE_LIMIT) listOf(l) else l.chunked(LINE_LIMIT) }

/** Textdateien, Untertitel, Protokolle, Quellcode … */
@Composable
internal fun TextReader(state: ReaderState, actions: ReaderActions) {
    val context = LocalContext.current
    Loaded(state, actions, {
        withContext(Dispatchers.IO) {
            val bytes = state.source.descriptor(context).let { fd ->
                ParcelFileDescriptor.AutoCloseInputStream(fd).use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(64 * 1024)
                    while (out.size() <= TEXT_LIMIT) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                    }
                    out.toByteArray()
                }
            }
            val cut = bytes.size > TEXT_LIMIT
            TextContent(splitLines(decodeText(if (cut) bytes.copyOf(TEXT_LIMIT) else bytes, state.source.extension, cut)), cut)
        }
    }) { TextPage(state, it, actions) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TextPage(state: ReaderState, text: TextContent, actions: ReaderActions) {
    val context = LocalContext.current
    val marks = remember { ReadMarks.get(context) }
    val ext = state.source.extension
    var wrap by remember { mutableStateOf(ext != "nfo" && ext != "diz") }
    var size by remember { mutableIntStateOf(marks.textSize) }
    var menu by remember { mutableStateOf(false) }
    val haze = rememberGlassHaze()
    BackHandler(onBack = actions.onClose)
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                modifier = Modifier.glassTopBar(haze),
                colors = glassTopBarColors(),
                navigationIcon = { IconButton(onClick = actions.onClose) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.back)) } },
                title = { Text(state.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = { IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.Tune, tr(R.string.reader_mode)) } },
            )
        },
    ) { padding ->
        val style = TextStyle(
            fontSize = (15 * size / 100f).sp,
            lineHeight = ((if (ext in PROSE) 23 else if (wrap) 20 else 17) * size / 100f).sp,
            fontFamily = if (ext in PROSE) FontFamily.Default else FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Box(Modifier.fillMaxSize().glassSource(haze).then(if (wrap) Modifier else Modifier.horizontalScroll(rememberScrollState()))) {
            SelectionContainer {
                LazyColumn(
                    if (wrap) Modifier.fillMaxWidth() else Modifier,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 32.dp),
                ) {
                    if (text.cut) item { Text(tr(R.string.reader_cut), Modifier.padding(bottom = 12.dp), color = MaterialTheme.colorScheme.primary) }
                    items(text.lines) { Text(it, style = style, softWrap = wrap) }
                    item { Box(Modifier.navigationBarsPadding()) }
                }
            }
        }
    }
    if (menu) AppMenu(onDismiss = { menu = false }) {
        TextSizeRow(size) { size = it; marks.textSize = it }
        MenuSwitch(tr(R.string.reader_wrap), null, wrap) { wrap = it }
        FileItems(actions) { menu = false }
    }
}
