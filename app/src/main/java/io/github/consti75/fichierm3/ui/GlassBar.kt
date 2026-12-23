package io.github.consti75.fichierm3.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.roundToInt

/*
 * Glas-Design (wie in MEGA Untis): durchscheinende, leicht getönte Flächen mit feinem Rand.
 * Ist „Glas-Unschärfe“ an, verschwimmt der Inhalt unter Leisten (unten und oben) wirklich.
 */

/** Der Inhalt, den die schwebende Glas-Leiste verschwimmen lässt. Null = keine Unschärfe, nur getönte Fläche. */
val LocalGlassHaze = staticCompositionLocalOf<HazeState?> { null }

/** Einstellung „Glas-Unschärfe“: an = echte Unschärfe unter Leisten und Menüs. */
val LocalGlassEnabled = staticCompositionLocalOf { true }

/** Sparsame Unschärfe: gröber berechnet, der „Neu“-Knopf bleibt ohne. */
val LocalGlassSaver = staticCompositionLocalOf { false }

/** Platz über der System-Navigationsleiste, den die schwebende Glas-Leiste belegt. */
val LocalBottomBarSpace = staticCompositionLocalOf { 0.dp }

object GlassBarDefaults {
    val BarHeight = 64.dp
    val BarBottomMargin = 12.dp
    val ActionHeight = 52.dp
    val BarInset = 6.dp
    val SlotWidth = 104.dp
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

// ---------- Unschärfe-Quellen ----------

/** Eigene Unschärfe-Quelle für eine Seite (z. B. für die Leiste oben). Null, wenn „Glas-Unschärfe“ aus ist. */
@Composable
fun rememberGlassHaze(): HazeState? {
    val state = rememberHazeState()
    return if (LocalGlassEnabled.current) state else null
}

/** Markiert den Inhalt, der unter Glasflächen verschwimmen soll. */
fun Modifier.glassSource(haze: HazeState?): Modifier = if (haze != null) this.hazeSource(haze) else this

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
    val saver = LocalGlassSaver.current
    if (haze == null) return this.background(solid, shape)
    return this
        .clip(shape)
        .hazeEffect(haze) {
            backgroundColor = screen
            tints = listOf(HazeTint(solid.copy(alpha = 0.55f)))
            fallbackTint = HazeTint(solid)
            blurRadius = if (saver) 16.dp else 24.dp
            noiseFactor = 0f
            inputScale = if (saver) HazeInputScale.Fixed(0.25f) else HazeInputScale.Auto
        }
}

// ---------- Glasflächen ----------

/** Leiste oben aus Glas: der Inhalt scrollt darunter durch und verschwimmt, unten ein feiner Rand. */
@Composable
fun Modifier.glassTopBar(haze: HazeState?): Modifier {
    val edge = GlassBarDefaults.borderColor().copy(alpha = 0.35f)
    val tint = MaterialTheme.colorScheme.surface.copy(alpha = if (GlassBarDefaults.isDark()) 0.45f else 0.6f)
    return this
        .glassFill(tint, RectangleShape, haze)
        .drawWithContent {
            drawContent()
            val y = size.height - 0.5.dp.toPx()
            drawLine(edge, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }
}

/** Farben für TopAppBars auf einer Glas-Leiste: durchsichtig, die Glasfläche liefert [glassTopBar]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun glassTopBarColors(container: Color = Color.Transparent): TopAppBarColors =
    TopAppBarDefaults.topAppBarColors(containerColor = container, scrolledContainerColor = container)

/**
 * Glas-Karte (ohne Unschärfe, darunter liegt nur der Hintergrund): leicht getönt, oben ein Lichtschimmer,
 * feiner Rand. [tint] färbt die Fläche (z. B. primaryContainer), sonst neutral.
 */
@Composable
fun Modifier.glassPanel(shape: Shape = MaterialTheme.shapes.large, tint: Color? = null, selected: Boolean = false): Modifier {
    val dark = GlassBarDefaults.isDark()
    val base = when {
        selected -> MaterialTheme.colorScheme.secondaryContainer
        tint != null -> tint
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fill = base.copy(alpha = if (dark) 0.34f else 0.55f)
    val shine = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = if (dark) 0.07f else 0.35f), Color.Transparent),
    )
    val edge = if (selected) GlassBarDefaults.borderColor(selected = true)
    else GlassBarDefaults.borderColor().copy(alpha = if (dark) 0.35f else 0.45f)
    return this
        .clip(shape)
        .background(fill)
        .background(shine)
        .border(GlassBarDefaults.EdgeWidth, edge, shape)
}

/** Gruppe von Einstellungen/Einträgen auf einer gemeinsamen Glas-Karte (wie in MEGA Untis). */
@Composable
fun GlassGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    if (LocalSettingsFilter.current != null) return Column(modifier.fillMaxWidth(), content = content)
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .glassPanel(RoundedCornerShape(24.dp))
            .padding(vertical = 4.dp),
        content = content,
    )
}

/** Feine Trennlinie innerhalb einer [GlassGroup]. */
@Composable
fun GlassDivider() {
    if (LocalSettingsFilter.current != null) return
    HorizontalDivider(
        color = GlassBarDefaults.borderColor().copy(alpha = 0.25f),
        modifier = Modifier.padding(start = 56.dp, end = 16.dp),
    )
}

/** Runder Glas-Knopf (statt des normalen „Neu“-Knopfs), verschwimmt den Inhalt dahinter. */
@Composable
fun GlassFab(icon: ImageVector, text: String, haze: HazeState?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = CircleShape
    val content = MaterialTheme.colorScheme.onPrimaryContainer
    Row(
        modifier
            .pressScale(interaction)
            .height(56.dp)
            .glassFill(GlassBarDefaults.containerColor(selected = true), shape, haze.takeUnless { LocalGlassSaver.current })
            .border(GlassBarDefaults.EdgeWidth, GlassBarDefaults.borderColor(selected = true), shape)
            .clip(shape)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, tint = content)
        Text(text, style = MaterialTheme.typography.labelLarge, color = content)
    }
}

/**
 * Hintergrund der App: sanfte Farbflecken in den Theme-Farben, damit die Glasflächen
 * davor sichtbar durchscheinen.
 */
@Composable
fun GlassBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val dark = GlassBarDefaults.isDark()
    // Bei echtem Schwarz bleibt der Hintergrund auch wirklich schwarz.
    if (MaterialTheme.colorScheme.background == Color.Black) return Box(modifier.background(Color.Black), content = content)
    val primary = MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.16f else 0.12f)
    val tertiary = MaterialTheme.colorScheme.tertiary.copy(alpha = if (dark) 0.12f else 0.09f)
    Box(
        modifier
            .background(MaterialTheme.colorScheme.background)
            .drawWithCache {
                // Verläufe nur bei neuer Größe berechnen, nicht bei jedem Bild
                val r = (size.maxDimension * 0.65f).coerceAtLeast(1f)
                val end = Offset(size.width, size.height)
                val first = Brush.radialGradient(listOf(primary, Color.Transparent), center = Offset.Zero, radius = r)
                val second = Brush.radialGradient(listOf(tertiary, Color.Transparent), center = end, radius = r)
                onDrawBehind {
                    drawCircle(first, radius = r, center = Offset.Zero)
                    drawCircle(second, radius = r, center = end)
                }
            },
        content = content,
    )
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

// ---------- Schwebende Navigationsleiste ----------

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
 * Alle Knöpfe sind gleich breit, Symbol und Text stehen genau in ihrer Mitte.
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
                .widthIn(max = GlassBarDefaults.BarInset * 2 + GlassBarDefaults.SlotWidth * items.size)
                .fillMaxWidth()
                .height(GlassBarDefaults.BarHeight)
                .glassFill(GlassBarDefaults.containerColor(), shape)
                .border(GlassBarDefaults.EdgeWidth, GlassBarDefaults.borderColor(), shape)
                .padding(horizontal = GlassBarDefaults.BarInset),
            contentAlignment = Alignment.CenterStart,
        ) {
            // Wo jeder Knopf liegt, damit die Auswahl dorthin gleiten kann
            val slots = remember { mutableStateMapOf<Int, IntRange>() }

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
    showLabel: Boolean,
    modifier: Modifier = Modifier,
) {
    val contentColor by animateColorAsState(GlassBarDefaults.contentColor(item.selected), label = "pillContent")
    // Ohne Beschriftung werden die Symbole deutlich größer (22 dp → 30 dp)
    val iconSize by animateDpAsState(if (showLabel) 22.dp else 30.dp, label = "pillIconSize")
    val interactionSource = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current

    Column(
        modifier = modifier
            .weight(1f)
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
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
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
            // Lange Namen (z. B. „Übertragungen“) werden etwas kleiner statt abgeschnitten
            BasicText(
                text = item.label,
                style = style.copy(color = contentColor, textAlign = TextAlign.Center),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 8.sp,
                    maxFontSize = style.fontSize,
                    stepSize = 0.5.sp,
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = GlassBarDefaults.LabelPadding),
            )
        }
    }
}
