package io.github.consti75.fichierm3.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.consti75.fichierm3.MainViewModel
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.RemoteFile
import io.github.consti75.fichierm3.player.ImageCache
import io.github.consti75.fichierm3.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Bilder im Vollbild: wischen zum Blättern, Zoom mit zwei Fingern oder Doppeltipp. */
@Composable
fun ImageViewer(state: MainViewModel.ViewerState, onClose: () -> Unit, onDownload: (RemoteFile) -> Unit) {
    val context = LocalContext.current
    val pager = rememberPagerState(state.start) { state.images.size }
    var bars by remember { mutableStateOf(true) }
    BackHandler(onBack = onClose)

    // Nur das nächste Bild vorab laden: jedes Bild kostet eine 1fichier-Anfrage.
    LaunchedEffect(pager.settledPage) {
        delay(700)
        state.images.getOrNull(pager.settledPage + 1)?.takeIf { it.size < 20_000_000 }
            ?.let { runCatching { ImageCache.get(context).file(it) }.onFailure { e -> if (e is CancellationException) throw e } }
    }

    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), key = { state.images[it].url }, beyondViewportPageCount = 0) { page ->
                ZoomImage(state.images[page], active = page == pager.settledPage, onTap = { bars = !bars })
            }
            AnimatedVisibility(bars, enter = fadeIn(), exit = fadeOut()) {
                val file = state.images[pager.currentPage]
                Row(
                    Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.5f)).statusBarsPadding().padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.back)) }
                    Column(Modifier.weight(1f)) {
                        Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${pager.currentPage + 1} / ${state.images.size} · ${context.size(file.size)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f),
                        )
                    }
                    IconButton(onClick = { shareText(context, file.name, file.url) }) { Icon(Icons.Outlined.Share, tr(R.string.share_link)) }
                    IconButton(onClick = { onDownload(file) }) { Icon(Icons.Outlined.CloudDownload, tr(R.string.download)) }
                }
            }
        }
    }
}

@Composable
private fun ZoomImage(file: RemoteFile, active: Boolean, onTap: () -> Unit) {
    val context = LocalContext.current
    var bitmap by remember(file.url) { mutableStateOf<Bitmap?>(null) }
    var progress by remember(file.url) { mutableFloatStateOf(0f) }
    var error by remember(file.url) { mutableStateOf<String?>(null) }
    var attempt by remember(file.url) { mutableIntStateOf(0) }
    // Erst laden, wenn das Bild stehen bleibt – schnelles Blättern löst keine Anfragen aus.
    LaunchedEffect(file.url, active, attempt) {
        if (!active || bitmap != null) return@LaunchedEffect
        error = null
        try {
            bitmap = ImageCache.get(context).bitmap(file, 3000) { progress = it }
            if (bitmap == null) error = tr(R.string.image_unreadable)
        } catch (e: CancellationException) {
            throw e
        } catch (e: OutOfMemoryError) {
            error = tr(R.string.image_unreadable)
        } catch (e: Exception) {
            error = if (e is io.github.consti75.fichierm3.ApiException) e.message else tr(R.string.image_unreadable)
        }
    }

    Zoomable(file.url, active, onTap = { onTap() }) { zoom ->
        val b = bitmap
        when {
            b != null -> Image(
                remember(b) { b.asImageBitmap() },
                file.name,
                zoom,
                contentScale = ContentScale.Fit,
            )
            error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(error.orEmpty())
                TextButton(onClick = { attempt++ }) { Text(tr(R.string.retry), color = Color.White) }
            }
            progress > 0f -> CircularProgressIndicator(progress = { progress }, color = Color.White)
            else -> CircularProgressIndicator(color = Color.White)
        }
    }
}
