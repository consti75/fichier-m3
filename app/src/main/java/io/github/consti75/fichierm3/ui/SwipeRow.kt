package io.github.consti75.fichierm3.ui

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.SwipeAction
import kotlin.math.abs
import kotlin.math.roundToInt

val SwipeAction.label: Int
    get() = when (this) {
        SwipeAction.NONE -> R.string.swipe_none
        SwipeAction.FAVORITE -> R.string.favorite
        SwipeAction.DOWNLOAD -> R.string.download
        SwipeAction.SHARE -> R.string.share_link
        SwipeAction.SELECT -> R.string.swipe_select
        SwipeAction.DELETE -> R.string.delete
    }

private val SwipeAction.icon: ImageVector
    get() = when (this) {
        SwipeAction.FAVORITE -> Icons.Outlined.StarOutline
        SwipeAction.DOWNLOAD -> Icons.Outlined.CloudDownload
        SwipeAction.SHARE -> Icons.Outlined.Share
        SwipeAction.DELETE -> Icons.Outlined.Delete
        else -> Icons.Outlined.CheckCircle
    }

/**
 * Zeile nach rechts oder links wischen löst eine Aktion aus und federt zurück.
 * Nur waagerechtes Ziehen, Scrollen und Tippen bleiben unberührt.
 */
@Composable
fun SwipeRow(right: SwipeAction, left: SwipeAction, onAction: (SwipeAction) -> Unit, content: @Composable () -> Unit) {
    if (right == SwipeAction.NONE && left == SwipeAction.NONE) return content()
    // Die Verschiebung wird sofort gesetzt, nicht erst in einer Coroutine: Sonst konnte eine noch wartende
    // Bewegung das Zurückfedern nach dem Loslassen abbrechen – die Zeile blieb hängen, die Aktion fiel aus.
    var offset by remember { mutableFloatStateOf(0f) }
    val haptic = LocalHapticFeedback.current
    val action by rememberUpdatedState(onAction)
    val trigger = with(LocalDensity.current) { 88.dp.toPx() }
    val max = trigger * 1.35f
    val min = if (left == SwipeAction.NONE) 0f else -max
    val top = if (right == SwipeAction.NONE) 0f else max
    val state = rememberDraggableState { d ->
        val next = (offset + d).coerceIn(min, top)
        if (abs(offset) < trigger && abs(next) >= trigger) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        offset = next
    }
    Box(
        Modifier.draggable(
            state, Orientation.Horizontal,
            onDragStopped = {
                val x = offset
                // Erst die Aktion, dann die Bewegung: Eine neue Berührung darf sie nicht mehr verhindern.
                if (x >= trigger) action(right) else if (x <= -trigger) action(left)
                state.drag { animate(x, 0f) { v, _ -> offset = v } }
            },
        ),
    ) {
        val x = offset
        if (x != 0f) {
            val a = if (x > 0) right else left
            val color = if (a == SwipeAction.DELETE) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
            val strength = (abs(x) / trigger).coerceIn(0f, 1f)
            Box(
                Modifier.matchParentSize().background(color.copy(alpha = 0.25f + 0.55f * strength)).padding(horizontal = 28.dp),
                contentAlignment = if (x > 0) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(
                    a.icon, null,
                    tint = if (a == SwipeAction.DELETE) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        Box(Modifier.offset { IntOffset(offset.roundToInt(), 0) }) { content() }
    }
}
