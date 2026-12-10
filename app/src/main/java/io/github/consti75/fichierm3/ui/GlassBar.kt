package io.github.consti75.fichierm3.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.roundToInt

/** Der Inhalt, den die schwebende Glas-Leiste verschwimmen lässt. Null = keine Unschärfe, nur getönte Fläche. */
val LocalGlassHaze = staticCompositionLocalOf<HazeState?> { null }

/** Platz über der System-Navigationsleiste, den die schwebende Glas-Leiste belegt. */
val LocalBottomBarSpace = staticCompositionLocalOf { 0.dp }

object GlassBarDefaults {
    val BarHeight = 64.dp
    val BarBottomMargin = 12.dp
    val ActionHeight = 52.dp
    val BarInset = 6.dp
    val SlotMaxWidth = 96.dp
    val LabelPadding = 4.dp
    val EdgeWidth = 1.dp

    /** Platz über der Navigationsleiste des Systems, den die schwebende Leiste belegt. */
    val BottomBarSpace = BarHeight + BarBottomMargin + 8.dp

    @Composable
    fun isDark(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

    /** Getönte Glasfläche (durchscheinend). */
    @Composable
    fun containerColor(selected: Boolean = false): Color {
        val dark = isDark()
        return if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (dark) 0.55f else 0.72f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (dark) 0.35f else 0.6f)
    }

    @Composable
    fun contentColor(selected: Boolean = false): Color =
        if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant

    /** Feiner Rand, der die Glasfläche vom Hintergrund abhebt. */
    @Composable
    fun borderColor(selected: Boolean = false): Color {
        val dark = isDark()
        return if (selected) MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.55f else 0.45f)
        else MaterialTheme.colorScheme.outline.copy(alpha = if (dark) 0.4f else 0.6f)
    }
}

/**
 * Füllt eine Fläche wie Glas: Ist [haze] da, verschwimmt der Inhalt darunter unter der Tönung [glass],
 * sonst wird die Tönung deckend auf den Hintergrund gelegt.
 */
@Composable
fun Modifier.glassFill(
    glass: Color,
    shape: Shape,
    haze: HazeState? = LocalGlassHaze.current,
): Modifier {
    val screen = MaterialTheme.colorScheme.background
    val solid = glass.compositeOver(screen)
    if (haze == null) return this.background(solid, shape)
    return this
        .clip(shape)
        .hazeEffect(haze) {
            backgroundColor = screen
            tints = listOf(HazeTint(solid.copy(alpha = 0.55f)))
            fallbackTint = HazeTint(solid)
            blurRadius = 24.dp
            noiseFactor = 0f
            inputScale = HazeInputScale.Auto
        }
}

/** Knöpfe geben beim Drücken leicht nach. */
@Composable
fun Modifier.pressScale(interactionSource: MutableInteractionSource, pressedScale: Float = 0.94f): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) pressedScale else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "pressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Immutable
class GlassPillItem(
    val icon: ImageVector,
    val label: String,
    val selected: Boolean,
    val badgeCount: Int = 0,
    val onClick: () -> Unit,
)

/**
 * Schwebende Glas-Navigationsleiste unten (wie in MEGA Untis): eine runde Pille über dem Inhalt,
 * darunter verschwimmt der Inhalt, die Auswahl gleitet von Knopf zu Knopf.
 */
@Composable
fun GlassPillBar(
    items: List<GlassPillItem>,
    modifier: Modifier = Modifier,
    showLabels: Boolean = true,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(start = 16.dp, end = 16.dp, bottom = GlassBarDefaults.BarBottomMargin),
        contentAlignment = Alignment.Center,
    ) {
        val shape = CircleShape
        Box(
            modifier = Modifier
                .widthIn(max = GlassBarDefaults.BarInset * 2 + GlassBarDefaults.SlotMaxWidth * items.size)
                .fillMaxWidth()
                .height(GlassBarDefaults.BarHeight)
                .glassFill(GlassBarDefaults.containerColor(), shape)
                .border(GlassBarDefaults.EdgeWidth, GlassBarDefaults.borderColor(), shape),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = GlassBarDefaults.BarInset),
            ) {
                // Wo jeder Knopf liegt, damit die Auswahl dorthin gleiten kann
                val slots = remember { mutableStateMapOf<Int, IntRange>() }
                val weights = if (showLabels) pillLabelWeights(items.map { it.label }, maxWidth) else items.map { 1f }

                SelectionIndicator(
                    span = slots[items.indexOfFirst { it.selected }],
                    modifier = Modifier.align(AbsoluteAlignment.CenterLeft),
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEachIndexed { index, item ->
                        PillAction(
                            item = item,
                            weight = weights[index],
                            showLabel = showLabels,
                            modifier = Modifier.onPlaced { coordinates ->
                                val left = coordinates.positionInParent().x.roundToInt()
                                slots[index] = left until left + coordinates.size.width
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionIndicator(span: IntRange?, modifier: Modifier = Modifier) {
    span ?: return
    val animation = spring<Int>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
    val left by animateIntAsState(span.first, animation, label = "pillIndicatorLeft")
    val width by animateIntAsState(span.last + 1 - span.first, animation, label = "pillIndicatorWidth")
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .absoluteOffset { IntOffset(left, 0) }
            .width(with(density) { width.toDp() })
            .height(GlassBarDefaults.ActionHeight)
            .background(GlassBarDefaults.containerColor(selected = true), CircleShape)
            .border(GlassBarDefaults.EdgeWidth, GlassBarDefaults.borderColor(selected = true), CircleShape),
    )
}

@Composable
private fun RowScope.PillAction(
    item: GlassPillItem,
    weight: Float,
    showLabel: Boolean,
    modifier: Modifier = Modifier,
) {
    val contentColor by animateColorAsState(GlassBarDefaults.contentColor(item.selected), label = "pillContent")
    val interactionSource = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current

    Column(
        modifier = modifier
            .weight(weight)
            .height(GlassBarDefaults.ActionHeight)
            .pressScale(interactionSource)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Tab,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    item.onClick()
                },
            )
            .semantics { selected = item.selected },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val iconSize = if (showLabel) 22.dp else 28.dp
        val iconContent: @Composable () -> Unit = {
            Icon(
                imageVector = item.icon,
                // ohne Beschriftung liest die Bedienungshilfe den Namen am Symbol vor
                contentDescription = if (showLabel) null else item.label,
                tint = contentColor,
                modifier = Modifier.size(iconSize),
            )
        }
        if (item.badgeCount > 0) {
            BadgedBox(badge = { Badge { Text("${item.badgeCount}") } }) { iconContent() }
        } else {
            iconContent()
        }
        if (showLabel) {
            val style = MaterialTheme.typography.labelSmall
            BasicText(
                text = item.label,
                style = style.copy(color = contentColor),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 8.sp,
                    maxFontSize = style.fontSize,
                    stepSize = 0.5.sp,
                ),
                modifier = Modifier.padding(horizontal = GlassBarDefaults.LabelPadding),
            )
        }
    }
}

/**
 * Breitenanteile der Knöpfe: gleich breit, solange jede Beschriftung in ihren Anteil passt,
 * sonst nach Länge der Beschriftung (der übrige Platz wird gleichmäßig verteilt), damit lange
 * Wörter wie „Übertragungen“ nicht abgeschnitten werden.
 */
@Composable
private fun pillLabelWeights(labels: List<String>, width: Dp): List<Float> {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall
    val density = LocalDensity.current
    val labelWidths = remember(labels, style, density) {
        labels.map { label ->
            with(density) { measurer.measure(label, style, maxLines = 1).size.width.toDp() }
        }
    }
    return remember(labelWidths, width) {
        if (labels.isEmpty()) return@remember emptyList()
        val needed = labelWidths.map { it + GlassBarDefaults.LabelPadding * 2 + 4.dp }
        val total = needed.fold(0.dp) { sum, w -> sum + w }
        when {
            needed.all { it <= width / labels.size } -> labels.map { 1f }
            total <= width -> needed.map { (it + (width - total) / labels.size).value }
            else -> needed.map { it.value }
        }
    }
}
