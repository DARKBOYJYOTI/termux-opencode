package com.darkboyjyoti.opencode.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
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
) {
    // Set by the hit Markdown child between the root's Initial and Main down passes.
    var markdownAtStart: Boolean? = null
}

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

// Compose's default Float spring visibilityThreshold (0.01 = ~10.8px on 1080px) snaps at the end.
// Keep the terminal snap below a subpixel so open/close never visibly jumps.
internal const val DRAWER_VISIBILITY_THRESHOLD = 0.00025f

internal fun drawerSpringSpec(open: Boolean): SpringSpec<Float> = spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = if (open) 340f else 360f,
    visibilityThreshold = DRAWER_VISIBILITY_THRESHOLD,
)

internal suspend fun PointerInputScope.detectDrawerGestures(controller: DrawerDragController) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        // A button or Back may have changed the target while waiting for this down.
        val startedOpen = controller.isOpen()
        if (!startedOpen && !controller.canOpen()) return@awaitEachGesture
        // Only the root sees additional pointers landing outside a Markdown child.
        controller.markdownAtStart = null
        awaitPointerEvent(PointerEventPass.Main)
        if (!startedOpen && controller.markdownAtStart == false) return@awaitEachGesture
        val pass = if (startedOpen || controller.markdownAtStart == true) {
            PointerEventPass.Initial
        } else {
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
                    distance += delta
                    val dx = distance.x
                    val dy = distance.y
                    if (abs(dy) > slop && abs(dy) >= abs(dx)) break
                    if ((startedOpen && dx > slop) || (!startedOpen && dx < -slop)) break
                    val firstDelta = drawerStartDelta(dx, dy, slop, startedOpen)
                    if (firstDelta == null) {
                        // A child may have claimed this move later in the Main pass.
                        awaitPointerEvent(PointerEventPass.Final)
                        if (change.isConsumed) break
                        continue
                    }
                    firstDelta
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
