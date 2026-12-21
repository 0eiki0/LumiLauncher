package com.minimal.launcher.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Gemeinsame Gesten für App- und Ordner-Symbole:
 * Tippen -> [onTap], lange drücken und loslassen -> [onMenu],
 * lange drücken und ziehen -> [onDragStart]/[onDragMove]/[onDragEnd] (Positionen in Bildschirmkoordinaten).
 */
@Composable
fun Modifier.itemGestures(
    key: Any?,
    onTap: () -> Unit,
    onMenu: () -> Unit,
    onDragStart: ((Offset) -> Unit)? = null,
    onDragMove: (Offset) -> Unit = {},
    onDragEnd: () -> Unit = {},
    onDragCancel: () -> Unit = {},
): Modifier {
    val haptics = LocalHapticFeedback.current
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val tap by rememberUpdatedState(onTap)
    val menu by rememberUpdatedState(onMenu)
    val start by rememberUpdatedState(onDragStart)
    val move by rememberUpdatedState(onDragMove)
    val end by rememberUpdatedState(onDragEnd)
    val cancel by rememberUpdatedState(onDragCancel)

    return this
        // onPlaced statt onGloballyPositioned: Letzteres liefe beim Wischen für jedes Icon in jedem Bild
        .onPlaced { coords[0] = it }
        .pointerInput(key) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                // 1 = Tippen, 0 = abgebrochen (z. B. Wischen), null = langes Drücken
                val press = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    var result = 0
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUpIgnoreConsumed()) {
                            if (!change.isConsumed) { change.consume(); result = 1 }
                            break
                        }
                        if (change.isConsumed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                    }
                    result
                }
                when (press) {
                    1 -> tap()
                    0 -> Unit
                    else -> {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        val origin = coords[0]?.takeIf { it.isAttached }?.localToRoot(down.position) ?: Offset.Zero
                        var total = Offset.Zero
                        var dragging = false
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (change.changedToUpIgnoreConsumed()) { change.consume(); break }
                                total += change.positionChange()
                                change.consume()
                                val startDrag = start
                                if (!dragging && startDrag != null && total.getDistance() > viewConfiguration.touchSlop) {
                                    dragging = true
                                    startDrag(origin + total)
                                }
                                if (dragging) move(origin + total)
                            }
                            if (dragging) end() else menu()
                            dragging = false
                        } finally {
                            if (dragging) cancel()
                        }
                    }
                }
            }
        }
}

/**
 * Schluckt alle Berührungen, damit sie nicht an die Ebene darunter gehen.
 * Anders als `clickable {}` fasst es die Semantik der Kinder nicht zu einem Knoten zusammen.
 */
fun Modifier.consumeTouches(onTap: (() -> Unit)? = null): Modifier = pointerInput(onTap) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var moved = false
        while (true) {
            val e = awaitPointerEvent()
            if (e.changes.any { it.isConsumed }) moved = true
            if (e.changes.none { it.pressed }) {
                if (!moved && e.changes.none { it.isConsumed }) onTap?.invoke()
                break
            }
        }
    }
}
