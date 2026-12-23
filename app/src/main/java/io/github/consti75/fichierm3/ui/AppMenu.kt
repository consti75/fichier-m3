package io.github.consti75.fichierm3.ui

import android.os.Build
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.tr
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Wo zuletzt getippt wurde (Bildschirm-Koordinaten): Dort klappt [AppMenu] auf. */
object TouchPoint {
    var last: Offset? = null

    /** Aus `dispatchTouchEvent` der Activity aufrufen. */
    fun record(e: MotionEvent) {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) last = Offset(e.rawX, e.rawY)
    }
}

/**
 * Schwebendes Glas-Menü, das an der angetippten Stelle aufklappt. Schließt durch Tippen oder Wischen
 * daneben, durch Wischen nach unten und mit „Zurück“.
 *
 * Bewusst ein bildschirmfüllender [Dialog] ohne `ModalBottomSheet`/`Popup`: Deren Zieh- und
 * Positionslogik hat auf HyperOS bei hohen Menüs Tipps verschluckt. Hier bekommt immer der Inhalt
 * zuerst die Berührung; das Wegwischen nutzt nur, was beim Scrollen übrig bleibt.
 */
@Composable
internal fun AppMenu(onDismiss: () -> Unit, width: Dp = 320.dp, content: @Composable ColumnScope.() -> Unit) {
    val glass = LocalGlassEnabled.current
    val context = LocalContext.current
    val dismiss by rememberUpdatedState(onDismiss)
    val touch = remember { TouchPoint.last }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        val blur = glass && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true
        SideEffect {
            window?.setDimAmount(0f)
            if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (blur) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.attributes = window.attributes.apply { blurBehindRadius = 24 }
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                }
            }
        }

        var shown by remember { mutableStateOf(false) }
        SideEffect { shown = true }
        val open by animateFloatAsState(if (shown) 1f else 0f, tween(170), label = "menu")
        val pull = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        val closeAt = with(LocalDensity.current) { 72.dp.toPx() }
        val swipe = remember {
            object : NestedScrollConnection {
                var dragged = 0f

                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    // Erst das heruntergezogene Menü wieder hochschieben, dann scrollen
                    if (dragged <= 0f || available.y >= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                    val used = available.y.coerceAtLeast(-dragged)
                    move(used)
                    return Offset(0f, used)
                }

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                    move(available.y)
                    return Offset(0f, available.y)
                }

                private fun move(by: Float) {
                    dragged = (dragged + by).coerceAtLeast(0f)
                    val to = dragged
                    scope.launch { pull.snapTo(to) }
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    val far = dragged
                    if (far <= 0f) return Velocity.Zero
                    dragged = 0f
                    if (far >= closeAt || available.y > 1500f) dismiss() else scope.launch { pull.animateTo(0f, spring()) }
                    return available
                }
            }
        }

        val dark = GlassBarDefaults.isDark()
        val shape = RoundedCornerShape(26.dp)
        val alpha = if (blur) (if (dark) 0.80f else 0.86f) else 1f
        val shine = Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) 0.07f else 0.35f), Color.Transparent))
        val insets = WindowInsets.safeDrawing
        val anchor = remember { mutableStateOf(TransformOrigin.Center) }
        val placed = remember { intArrayOf(Int.MAX_VALUE) }

        Layout(
            content = {
                // Fläche hinter dem Menü: Tippen und auch Wischen daneben schließt
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer { this.alpha = open }
                        .background(Color.Black.copy(alpha = if (dark) 0.38f else 0.20f))
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown()
                                do {
                                    val e = awaitPointerEvent()
                                    e.changes.forEach { it.consume() }
                                } while (e.changes.any { it.pressed })
                                dismiss()
                            }
                        },
                )
                Box(
                    Modifier
                        .graphicsLayer {
                            val s = 0.86f + 0.14f * open
                            scaleX = s
                            scaleY = s
                            transformOrigin = anchor.value
                            translationY = pull.value
                            this.alpha = open * (1f - (pull.value / (closeAt * 4)).coerceIn(0f, 0.6f))
                        }
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = alpha))
                        .background(shine)
                        .border(GlassBarDefaults.EdgeWidth, GlassBarDefaults.borderColor(), shape)
                        // Tipps auf freie Stellen des Menüs gehen nicht an die Fläche dahinter
                        .pointerInput(Unit) { awaitEachGesture { awaitFirstDown() } }
                        .nestedScroll(swipe),
                ) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp), content = content)
                }
            },
        ) { parts, constraints ->
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val edge = 12.dp.roundToPx()
            val left = insets.getLeft(this, layoutDirection) + edge
            val right = w - insets.getRight(this, layoutDirection) - edge
            val top = insets.getTop(this) + edge
            val bottom = h - insets.getBottom(this) - edge
            val scrim = parts[0].measure(constraints)
            val menuWidth = width.roundToPx().coerceAtMost((right - left).coerceAtLeast(0))
            val menu = parts[1].measure(Constraints(menuWidth, menuWidth, 0, (bottom - top).coerceAtLeast(0)))
            // Fenster kann versetzt sein (geteilter Bildschirm): Bildschirm- in Fenster-Koordinaten umrechnen
            val at = touch?.let { t -> IntArray(2).also(view::getLocationOnScreen).let { Offset(t.x - it[0], t.y - it[1]) } }
                ?.takeIf { it.x in 0f..w.toFloat() && it.y in 0f..h.toFloat() }
            val over = 20.dp.roundToPx()
            val x = when {
                at == null -> (w - menu.width) / 2
                at.x > w / 2f -> at.x.roundToInt() + over - menu.width
                else -> at.x.roundToInt() - over
            }.coerceIn(left, (right - menu.width).coerceAtLeast(left))
            val wanted = if (at == null) (h - menu.height) / 2 else at.y.roundToInt() - over
            // Beim Wechsel auf eine kürzere Seite nicht wieder nach unten springen
            val y = minOf(wanted.coerceIn(top, (bottom - menu.height).coerceAtLeast(top)), placed[0]).coerceAtLeast(top)
            placed[0] = y
            layout(w, h) {
                if (at != null && menu.width > 0 && menu.height > 0) {
                    anchor.value = TransformOrigin(((at.x - x) / menu.width).coerceIn(0f, 1f), ((at.y - y) / menu.height).coerceIn(0f, 1f))
                }
                scrim.place(0, 0)
                menu.place(x, y)
            }
        }
    }
}

/** Ein Menüpunkt. [subtitle] nur, wo der Titel allein nicht reicht. */
@Composable
internal fun MenuItem(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    destructive: Boolean = false,
    opensPage: Boolean = false,
    onClick: () -> Unit,
) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 46.dp).padding(horizontal = 18.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = if (destructive) color else MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = color)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (opensPage) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun MenuDivider() = HorizontalDivider(
    Modifier.padding(horizontal = 18.dp, vertical = 5.dp),
    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
)

/** Die häufigsten Aktionen nebeneinander als kleine Kacheln. */
@Composable
internal fun MenuTiles(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)

@Composable
internal fun RowScope.MenuTile(icon: ImageVector, title: String, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 3.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            title,
            Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp),
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
            maxLines = 1,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Kopf des Menüs: Symbol, Name, Angaben. */
@Composable
internal fun MenuHeader(title: String, subtitle: String?, icon: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        icon()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrEmpty()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Menü mit einer zweiten Seite („Mehr“), die seitlich hereingleitet. */
@Composable
internal fun MenuPages(main: @Composable ColumnScope.(openMore: () -> Unit) -> Unit, more: @Composable ColumnScope.() -> Unit) {
    var second by remember { mutableStateOf(false) }
    AnimatedContent(
        second,
        transitionSpec = {
            val dir = if (targetState) 1 else -1
            (slideInHorizontally(tween(200)) { it / 3 * dir } + fadeIn(tween(200))) togetherWith
                (slideOutHorizontally(tween(160)) { -it / 3 * dir } + fadeOut(tween(120)))
        },
        label = "menuPage",
    ) { page ->
        Column(Modifier.fillMaxWidth()) {
            if (page) {
                Row(
                    Modifier.fillMaxWidth().clickable { second = false }.heightIn(min = 46.dp).padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.back), Modifier.size(22.dp))
                    Text(tr(R.string.more), style = MaterialTheme.typography.titleSmall)
                }
                MenuDivider()
                more()
            } else {
                main { second = true }
            }
        }
    }
}
