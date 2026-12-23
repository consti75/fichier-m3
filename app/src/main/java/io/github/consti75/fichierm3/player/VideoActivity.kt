@file:androidx.annotation.OptIn(UnstableApi::class)

package io.github.consti75.fichierm3.player

import android.app.PictureInPictureParams
import android.app.PendingIntent
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon as AndroidIcon
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import io.github.consti75.fichierm3.AppSettings
import io.github.consti75.fichierm3.L
import io.github.consti75.fichierm3.AppActivity
import io.github.consti75.fichierm3.AppLock
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.ThemeMode
import io.github.consti75.fichierm3.tr
import io.github.consti75.fichierm3.ui.AppMenu
import io.github.consti75.fichierm3.ui.TouchPoint
import io.github.consti75.fichierm3.ui.ChipRow
import io.github.consti75.fichierm3.ui.FichierTheme
import io.github.consti75.fichierm3.ui.MenuTitle
import io.github.consti75.fichierm3.ui.PlayerMenu
import io.github.consti75.fichierm3.ui.SeekBar
import io.github.consti75.fichierm3.ui.speedLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale

/** Videos im Vollbild mit Gesten, Untertiteln und Bild-in-Bild. Gespielt wird über [PlayerHub]. */
class VideoActivity : ComponentActivity() {
    private lateinit var hub: PlayerHub
    private var inPip by mutableStateOf(false)
    private var keepSound = false
    private val pipSupported by lazy { packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) }

    private val pipButton = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = hub.toggle()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hub = PlayerHub.get(this)
        if (!hub.state.value.active) return finish() // z. B. nach einem Neustart des Prozesses
        L.ctx = this
        enableEdgeToEdge()
        window.attributes = window.attributes.apply {
            if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        ContextCompat.registerReceiver(this, pipButton, IntentFilter(ACTION_TOGGLE), ContextCompat.RECEIVER_NOT_EXPORTED)
        lifecycleScope.launch {
            hub.state.map { it.playing to it.active }.distinctUntilChanged().collect { (playing, active) ->
                if (!active && !keepSound) finish()
                if (playing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                updatePip()
            }
        }
        setContent {
            FichierTheme(AppSettings.get(this).current.copy(theme = ThemeMode.DARK)) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    VideoScreen(
                        hub, inPip, pipSupported,
                        onBack = { finish() },
                        onPip = ::enterPip,
                        onListen = { keepSound = true; hub.continueAsAudio(); finish() },
                        onRotate = ::rotate,
                    )
                }
            }
        }
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        TouchPoint.record(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        keepSound = false
    }

    private fun rotate() {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    // ---------- Bild-in-Bild ----------

    private fun pipParams(): PictureInPictureParams {
        val playing = hub.state.value.playing
        val size = hub.player().videoSize
        val ratio = if (size.width > 0 && size.height > 0) (size.width * size.pixelWidthHeightRatio / size.height).coerceIn(0.42f, 2.38f) else 16f / 9
        val toggle = PendingIntent.getBroadcast(this, 2, Intent(ACTION_TOGGLE).setPackage(packageName), PendingIntent.FLAG_IMMUTABLE)
        val label = tr(if (playing) R.string.pause else R.string.play)
        val icon = AndroidIcon.createWithResource(this, if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
        return PictureInPictureParams.Builder()
            .setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
            .setActions(listOf(RemoteAction(icon, label, label, toggle)))
            .apply { if (Build.VERSION.SDK_INT >= 31) setAutoEnterEnabled(playing) }
            .build()
    }

    private fun updatePip() {
        if (pipSupported && hub.state.value.active) runCatching { setPictureInPictureParams(pipParams()) }
    }

    private fun enterPip() {
        if (pipSupported) runCatching { enterPictureInPictureMode(pipParams()) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31 && hub.state.value.playing && !keepSound && !isFinishing) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
    }

    override fun onStart() {
        super.onStart()
        // Nach längerer Zeit im Hintergrund: erst entsperren.
        if (AppLock.locked && AppLock.active(this)) {
            startActivity(Intent(this, AppActivity::class.java))
            finish()
        }
    }

    override fun onStop() {
        super.onStop()
        // Bildschirm aus oder kleines Fenster geschlossen: Video anhalten.
        if (::hub.isInitialized && !keepSound && hub.state.value.video) hub.pause()
    }

    override fun onDestroy() {
        if (L.ctx === this) L.ctx = applicationContext
        runCatching { unregisterReceiver(pipButton) }
        if (isFinishing && !keepSound && hub.state.value.video) hub.stop()
        super.onDestroy()
    }

    private companion object {
        const val ACTION_TOGGLE = "io.github.consti75.fichierm3.PIP_TOGGLE"
    }
}

private val RESIZE = listOf(
    AspectRatioFrameLayout.RESIZE_MODE_FIT to R.string.video_fit,
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM to R.string.video_zoom,
    AspectRatioFrameLayout.RESIZE_MODE_FILL to R.string.video_stretch,
)

@Composable
private fun VideoScreen(
    hub: PlayerHub,
    inPip: Boolean,
    pipSupported: Boolean,
    onBack: () -> Unit,
    onPip: () -> Unit,
    onListen: () -> Unit,
    onRotate: () -> Unit,
) {
    val s by hub.state.collectAsState()
    if (!s.active) return
    var controls by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var resize by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var tracksMenu by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<String?>(null) }
    var touched by remember { mutableLongStateOf(0L) }

    LaunchedEffect(controls, touched, s.playing, menu, tracksMenu) {
        if (controls && s.playing && !menu && !tracksMenu) { delay(3500); controls = false }
    }
    LaunchedEffect(hint) { if (hint != null) { delay(900); hint = null } }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { c -> PlayerView(c).apply { useController = false; setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER) } },
            update = { it.player = hub.player(); it.resizeMode = RESIZE[resize].first },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        if (inPip) return@Box

        VideoGestures(hub, s, locked, onTap = { controls = !controls; touched++ }, onHint = { hint = it })

        if (s.buffering && s.error == null) CircularProgressIndicator(Modifier.align(Alignment.Center).size(64.dp), color = Color.White)
        hint?.let {
            Text(
                it,
                Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 64.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(16.dp)).padding(horizontal = 18.dp, vertical = 10.dp),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        s.error?.let { e ->
            Column(
                Modifier.align(Alignment.Center).padding(32.dp).background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(20.dp)).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(e)
                TextButton(onClick = hub::toggle) { Text(tr(R.string.retry)) }
            }
        }

        AnimatedVisibility(controls, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            if (locked) {
                Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
                    VideoButton(Icons.Outlined.Lock, R.string.video_unlock, Modifier.align(Alignment.CenterStart)) { locked = false; touched++ }
                }
                return@AnimatedVisibility
            }
            // Eigene Tipps nur auf den Knöpfen; dazwischen bleiben die Gesten aktiv.
            Box(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.45f)).safeDrawingPadding().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VideoButton(Icons.AutoMirrored.Outlined.ArrowBack, R.string.back, onClick = onBack)
                    Text(s.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    VideoButton(Icons.Outlined.Headphones, R.string.video_listen, onClick = onListen)
                    if (pipSupported) VideoButton(Icons.Outlined.PictureInPictureAlt, R.string.video_pip, onClick = onPip)
                    VideoButton(Icons.Outlined.MoreVert, R.string.more) { menu = true }
                }
                if (s.error == null) Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (s.queue.size > 1) VideoButton(Icons.Filled.SkipPrevious, R.string.player_previous) { hub.previous(); touched++ }
                    VideoButton(Icons.Outlined.Replay10, R.string.video_back10) { hub.skip(-PlayerHub.SEEK_MS); touched++ }
                    IconButton(
                        onClick = { hub.toggle(); touched++ },
                        modifier = Modifier.size(72.dp).background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(36.dp)),
                    ) {
                        if (!s.buffering) Icon(
                            if (s.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            tr(if (s.playing) R.string.pause else R.string.play),
                            Modifier.size(44.dp),
                        )
                    }
                    VideoButton(Icons.Outlined.Forward10, R.string.video_forward10) { hub.skip(PlayerHub.SEEK_MS); touched++ }
                    if (s.queue.size > 1) VideoButton(Icons.Filled.SkipNext, R.string.player_next) { hub.next(); touched++ }
                }
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.45f)).safeDrawingPadding().padding(horizontal = 16.dp),
                ) {
                    SeekBar(hub, s.duration)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        VideoButton(Icons.Outlined.LockOpen, R.string.video_lock) { locked = true }
                        VideoButton(Icons.Outlined.Subtitles, R.string.video_tracks) { tracksMenu = true }
                        Box(Modifier.weight(1f)) {
                            if (s.speed != 1f) Text(speedLabel(s.speed), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge)
                        }
                        VideoButton(Icons.Outlined.AspectRatio, R.string.video_size) {
                            resize = (resize + 1) % RESIZE.size
                            hint = tr(RESIZE[resize].second)
                            touched++
                        }
                        VideoButton(Icons.Outlined.ScreenRotation, R.string.video_rotate, onClick = onRotate)
                    }
                }
            }
        }
    }
    if (menu) PlayerMenu(hub, s, onDismiss = { menu = false }, onDownload = null)
    if (tracksMenu) TracksMenu(hub) { tracksMenu = false }
}

@Composable
private fun VideoButton(icon: ImageVector, label: Int, modifier: Modifier = Modifier, onClick: () -> Unit) =
    IconButton(onClick = onClick, modifier = modifier) { Icon(icon, tr(label), Modifier.size(28.dp)) }

/** Tippen: Leisten. Doppeltipp: ±10 s. Halten: 2×. Wischen links Helligkeit, rechts Lautstärke. */
@Composable
private fun VideoGestures(hub: PlayerHub, s: PlayerState, locked: Boolean, onTap: () -> Unit, onHint: (String) -> Unit) {
    val activity = androidx.activity.compose.LocalActivity.current
    val audio = remember { activity?.getSystemService(AudioManager::class.java) }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(locked) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { at ->
                        if (locked) return@detectTapGestures
                        when {
                            at.x < size.width / 3f -> { hub.skip(-PlayerHub.SEEK_MS); onHint("−10 s") }
                            at.x > size.width * 2 / 3f -> { hub.skip(PlayerHub.SEEK_MS); onHint("+10 s") }
                            else -> hub.toggle()
                        }
                    },
                    onPress = {
                        if (locked) return@detectTapGestures
                        val before = hub.state.value.speed
                        val fast = kotlinx.coroutines.coroutineScope {
                            var on = false
                            val job = launch { delay(500); if (hub.state.value.playing) { on = true; hub.setSpeed(2f); onHint("2×") } }
                            tryAwaitRelease()
                            job.cancel()
                            on
                        }
                        if (fast) hub.setSpeed(before)
                    },
                )
            }
            .pointerInput(locked) {
                if (locked || activity == null || audio == null) return@pointerInput
                var left = false
                var value = 0f
                detectVerticalDragGestures(
                    onDragStart = { at ->
                        left = at.x < size.width / 2f
                        value = if (left) {
                            activity.window.attributes.screenBrightness.takeIf { it >= 0 }
                                ?: (android.provider.Settings.System.getInt(activity.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS, 128) / 255f).coerceIn(0f, 1f)
                        } else audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    },
                ) { change, d ->
                    change.consume()
                    value = (value - d / (size.height * 0.7f)).coerceIn(0f, 1f)
                    val percent = "${(value * 100).toInt()} %"
                    if (left) {
                        activity.window.attributes = activity.window.attributes.apply { screenBrightness = value.coerceAtLeast(0.01f) }
                        onHint(tr(R.string.video_brightness) + " " + percent)
                    } else {
                        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(value * max), 0) }
                        onHint(tr(R.string.video_volume) + " " + percent)
                    }
                }
            },
    )
}

/** Tonspur und Untertitel wählen. */
@Composable
private fun TracksMenu(hub: PlayerHub, onDismiss: () -> Unit) {
    val player = hub.player()
    var tracks by remember { mutableStateOf(player.currentTracks) }
    DisposableEffect(player) {
        val l = object : Player.Listener { override fun onTracksChanged(t: Tracks) { tracks = t } }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    AppMenu(onDismiss, width = 340.dp) {
        for ((type, title) in listOf(C.TRACK_TYPE_TEXT to R.string.video_subtitles, C.TRACK_TYPE_AUDIO to R.string.video_audio)) {
            val groups = tracks.groups.filter { it.type == type }
            MenuTitle(tr(title))
            ChipRow {
                if (type == C.TRACK_TYPE_TEXT) {
                    FilterChip(groups.none { it.isSelected }, onClick = { hub.selectTrack(null, type) }, label = { Text(tr(R.string.off)) })
                }
                var n = 0
                groups.forEach { g ->
                    for (i in 0 until g.length) {
                        n++
                        val f = g.getTrackFormat(i)
                        val lang = f.language?.takeIf { it != "und" }?.let { Locale.forLanguageTag(it).displayLanguage }
                        val name = listOfNotNull(lang, f.label?.takeIf { it != lang }).joinToString(" · ").ifEmpty { "$n" }
                        FilterChip(
                            g.isTrackSelected(i),
                            onClick = { hub.selectTrack(TrackSelectionOverride(g.mediaTrackGroup, i), type) },
                            enabled = g.isTrackSupported(i),
                            label = { Text(name) },
                        )
                    }
                }
            }
        }
    }
}
