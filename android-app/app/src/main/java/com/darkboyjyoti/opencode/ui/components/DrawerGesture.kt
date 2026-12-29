package com.darkboyjyoti.opencode.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import kotlin.math.abs

internal class DrawerDragController(
    val isOpen: () -> Boolean,
    val canOpen: () -> Boolean,
    val onDragDelta: (Float) -> Unit,
    val onDragEnd: (velocity: Float?) -> Unit,
)

internal val LocalDrawerDrag = compositionLocalOf<DrawerDragController?> { null }

internal fun drawerStartDelta(dx: Float, dy: Float, slop: Float, startedOpen: Boolean): Float? =
    when {
        startedOpen && dx < -slop && -dx > abs(dy) * 1.6f -> dx + slop
        !startedOpen && dx > slop && dx > abs(dy) * 2f -> dx - slop
        else -> null
    }

internal fun shouldOpenDrawer(progress: Float, velocity: Float, flingThreshold: Float): Boolean =
    when {
        velocity >= flingThreshold -> true
        velocity <= -flingThreshold -> false
        else -> progress >= 0.5f
    }

internal suspend fun PointerInputScope.detectDrawerGestures(
    controller: DrawerDragController,
    horizontalScroll: ScrollState? = null,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        // A button or Back may have changed the target while waiting for this down.
        val startedOpen = controller.isOpen()
        if (!startedOpen && !controller.canOpen()) return@awaitEachGesture
        if (horizontalScroll != null && (startedOpen || horizontalScroll.value != 0)) {
            return@awaitEachGesture
        }

        // Let scrollable children claim motion first, except at a Markdown start edge
        // or when closing over clickable session rows.
        val pass = if (startedOpen || horizontalScroll != null) {
            PointerEventPass.Initial
        } else {
            awaitPointerEvent(PointerEventPass.Main)
            PointerEventPass.Main
        }
        val slop = viewConfiguration.touchSlop
        val tracker = VelocityTracker()
        tracker.addPointerInputChange(down)
        var distance = Offset.Zero
        var dragging = false
        var releaseVelocity: Float? = null
        try {
            while (true) {
                val change = awaitPointerEvent(pass).changes.singleOrNull() ?: break
                if (change.id != down.id || change.isConsumed) break
                tracker.addPointerInputChange(change)
                if (!change.pressed) {
                    if (dragging) {
                        releaseVelocity = tracker.calculateVelocity().x
                        change.consume()
                    }
                    break
                }
                // Both positions use the same transform, even while the chat slides.
                val delta = change.position - change.previousPosition
                val movement = if (dragging) {
                    delta.x
                } else {
                    if (!startedOpen && !controller.canOpen()) break
                    if (horizontalScroll != null && horizontalScroll.value != 0) break
                    distance += delta
                    val dx = distance.x
                    val dy = distance.y
                    if (abs(dy) > slop && abs(dy) >= abs(dx)) break
                    if ((startedOpen && dx > slop) || (!startedOpen && dx < -slop)) break
                    drawerStartDelta(dx, dy, slop, startedOpen) ?: continue
                }
                dragging = true
                change.consume()
                controller.onDragDelta(movement)
            }
        } finally {
            // A cancelled or multi-touch gesture has no release velocity.
            if (dragging) controller.onDragEnd(releaseVelocity)
        }
    }
}
