package io.github.consti75.fichierm3.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.consti75.fichierm3.ApiException
import io.github.consti75.fichierm3.MainViewModel
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.RemoteFile
import io.github.consti75.fichierm3.reader.Book
import io.github.consti75.fichierm3.reader.ReadException
import io.github.consti75.fichierm3.reader.ReadKind
import io.github.consti75.fichierm3.reader.ReadSource
import io.github.consti75.fichierm3.reader.ReaderState
import io.github.consti75.fichierm3.reader.openComic
import io.github.consti75.fichierm3.reader.openImages
import io.github.consti75.fichierm3.reader.openPdf
import io.github.consti75.fichierm3.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable

/** Was die Leser nach außen auslösen. */
internal class ReaderActions(
    val onClose: () -> Unit,
    val onNext: (RemoteFile) -> Unit,
    val onOpen: (ReaderState) -> Unit,
    /** Nur bei Dateien auf dem Server. */
    val onDownload: (() -> Unit)?,
    val onExternal: (() -> Unit)?,
)

/** Zeigt, was gerade gelesen wird (über allem anderen). */
@Composable
internal fun ReaderHost(model: MainViewModel) {
    val state = model.readers.lastOrNull() ?: return
    val context = LocalContext.current
    val actions = remember(state) {
        ReaderActions(
            onClose = { model.closeReader(state) },
            onNext = { f -> ReaderState.of(f, state.siblings)?.let { model.closeReader(state); model.readers.add(it) } },
            onOpen = { model.readers.add(it) },
            onDownload = (state.source as? ReadSource.Remote)?.let { s -> { model.downloadFiles(listOf(s.file)); toast(context, tr(R.string.reader_downloading)) } },
            onExternal = { openExternally(context, state.source) },
        )
    }
    key(state) {
        // Fängt Berührungen ab, damit darunter nichts reagiert
        Surface(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }, color = MaterialTheme.colorScheme.background) {
            when {
                state.kind == ReadKind.ARCHIVE -> ArchiveScreen(state, actions)
                state.kind == ReadKind.TEXT -> TextReader(state, actions)
                state.kind == ReadKind.BOOK -> Loaded(state, actions, { p -> state.source.file(context, p).let { f -> withContext(Dispatchers.IO) { Book(f) } } }) { BookReader(state, it, actions) }
                state.images != null -> Loaded(state, actions, { openImages(context, state.source, state.images, state.start ?: 0) }) { PageReader(state, it, actions) }
                state.kind == ReadKind.PDF -> Loaded(state, actions, { openPdf(context, state.source, it) }) { PageReader(state, it, actions) }
                else -> Loaded(state, actions, { openComic(context, state.source, it) }) { PageReader(state, it, actions) }
            }
        }
    }
}

internal fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

internal fun openExternally(context: Context, source: ReadSource) {
    try {
        val intent = source.viewIntent(context) ?: throw ActivityNotFoundException()
        context.startActivity(Intent.createChooser(intent, tr(R.string.open_with)))
    } catch (_: ActivityNotFoundException) {
        toast(context, tr(R.string.no_app))
    }
}

/** Verständlicher Grund, warum etwas nicht geht. */
internal fun readError(e: Throwable): String = when {
    e is ReadException -> tr(
        when (e.reason) {
            ReadException.Reason.UNREADABLE -> R.string.reader_unreadable
            ReadException.Reason.LOCKED -> R.string.reader_locked
            ReadException.Reason.DRM -> R.string.reader_drm
            ReadException.Reason.EMPTY -> R.string.reader_empty
            ReadException.Reason.TOO_BIG -> R.string.reader_too_big
        },
    )
    e is ApiException -> e.message ?: tr(R.string.reader_unreadable)
    e is java.net.UnknownHostException || e is java.net.ConnectException -> tr(R.string.err_offline)
    else -> tr(R.string.reader_unreadable)
}

/** Datei laden, dabei Fortschritt zeigen; bei Fehlern den Grund und was man stattdessen tun kann. */
@Composable
internal fun <T : Any> Loaded(state: ReaderState, actions: ReaderActions, load: suspend ((Float) -> Unit) -> T, content: @Composable (T) -> Unit) {
    val context = LocalContext.current
    var value by remember { mutableStateOf<T?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        error = null
        progress = 0f
        try {
            value = load { progress = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = readError(e)
        } catch (e: OutOfMemoryError) {
            error = tr(R.string.reader_too_big)
        }
    }
    // Einmal lesen und festhalten: Beim Aufräumen steht in `value` schon das Neue, und das darf nicht geschlossen werden
    val loaded = value
    DisposableEffect(loaded) { onDispose { (loaded as? Closeable)?.close() } }

    if (loaded != null) return content(loaded)
    BackHandler(onBack = actions.onClose)
    Box(Modifier.fillMaxSize()) {
        IconButton(onClick = actions.onClose, Modifier.statusBarsPadding().padding(4.dp)) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.back)) }
        Column(
            Modifier.align(Alignment.Center).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(state.title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            if (error != null) {
                Text(error.orEmpty(), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { attempt++ }) { Text(tr(R.string.retry)) }
                actions.onExternal?.let { TextButton(onClick = it) { Text(tr(R.string.reader_external)) } }
                actions.onDownload?.let { TextButton(onClick = it) { Text(tr(R.string.download)) } }
            } else {
                if (progress > 0f) CircularProgressIndicator(progress = { progress }) else CircularProgressIndicator()
                if (state.found > 0) Text(tr(R.string.archive_count, state.found), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else if (state.source is ReadSource.Remote && state.source.size > 0) Text(
                    if (progress > 0f) "${(progress * 100).toInt()} % · ${context.size(state.source.size)}" else context.size(state.source.size),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Lange Texte: Der Bildschirm soll beim Lesen nicht ausgehen. */
@Composable
internal fun KeepAwake() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/** Beim Lesen: Bildschirm bleibt an, auf Wunsch ohne Status- und Navigationsleiste. */
@Composable
internal fun ReadingWindow(hideBars: Boolean) {
    KeepAwake()
    val view = LocalView.current
    val window = remember(view) { generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()?.window }
    DisposableEffect(window) {
        val control = window?.let { WindowCompat.getInsetsController(it, view) }
        val light = control?.isAppearanceLightStatusBars
        control?.isAppearanceLightStatusBars = false
        onDispose {
            control?.show(WindowInsetsCompat.Type.systemBars())
            if (light != null) control.isAppearanceLightStatusBars = light
        }
    }
    LaunchedEffect(hideBars) {
        val control = window?.let { WindowCompat.getInsetsController(it, view) } ?: return@LaunchedEffect
        control.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hideBars) control.hide(WindowInsetsCompat.Type.systemBars()) else control.show(WindowInsetsCompat.Type.systemBars())
    }
}
