package com.darkboyjyoti.opencode.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.IntSize
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerPointerTest {
    @Test fun aScrollClaimedByAChildCannotTurnIntoAClose() {
        val input = DrawerInput(open = true)
        input.down()
        input.move(-12f, 9f, consumedByChild = true)
        input.move(-40f, 10f)
        input.up()
        input.replay()
        assertTrue(input.deltas.isEmpty())
        assertTrue(input.releases.isEmpty())
    }

    @Test fun secondPointerCancelsWithoutFlinging() {
        val input = DrawerInput(open = false)
        input.down()
        input.move(25f, 0f)
        input.secondPointer()
        input.replay()
        assertEquals(listOf(15f), input.deltas)
        assertEquals(listOf<Float?>(null), input.releases)
    }

    @Test fun targetChangedWhileWaitingForDownClosesOnFirstSwipe() {
        val input = DrawerInput(open = false)
        input.down { input.open = true }
        input.move(-25f, 0f)
        input.up()
        input.replay()
        assertEquals(listOf(-15f), input.deltas)
        assertEquals(1, input.releases.size)
    }

    @Test fun onlyTheMarkdownStartEdgeMayPreemptHorizontalScroll() {
        for (atStart in listOf(true, false)) {
            val input = DrawerInput(open = false)
            input.down()
            input.move(25f, 0f, consumedByChild = true)
            input.up()
            input.replay(markdownAtStart = atStart)
            assertEquals(if (atStart) listOf(15f) else emptyList<Float>(), input.deltas)
        }
    }
}

// Deliver the same changes through all passes so consumption is visible to later handlers.
private class DrawerInput(var open: Boolean) : PointerInputScope, AwaitPointerEventScope {
    override val size = IntSize(360, 720)
    override val extendedTouchPadding = Size.Zero
    override val density = 1f
    override val fontScale = 1f
    override val viewConfiguration = object : ViewConfiguration {
        override val touchSlop = 10f
        override val longPressTimeoutMillis = 500L
        override val doubleTapTimeoutMillis = 300L
        override val doubleTapMinTimeMillis = 40L
    }
    override var currentEvent = PointerEvent(emptyList())
    private val events = ArrayDeque<Pair<PointerEventPass, () -> Unit>>()
    private var position = Offset.Zero
    private var time = 0L
    private var childDown: () -> Unit = {}
    val deltas = mutableListOf<Float>()
    val releases = mutableListOf<Float?>()

    fun down(before: () -> Unit = {}) = enqueue(Offset.Zero, wasDown = false, before = before)
    fun move(x: Float, y: Float, consumedByChild: Boolean = false) =
        enqueue(Offset(x, y), consumedByChild = consumedByChild)
    fun up() = enqueue(position, pressed = false)
    fun secondPointer() = enqueue(position, extraPointer = true)

    private fun enqueue(
        next: Offset,
        wasDown: Boolean = true,
        pressed: Boolean = true,
        consumedByChild: Boolean = false,
        extraPointer: Boolean = false,
        before: () -> Unit = {},
    ) {
        time += 16L
        fun change(id: Long, previous: Boolean) = PointerInputChange(
            id = PointerId(id), uptimeMillis = time, position = next, pressed = pressed,
            previousUptimeMillis = time - 16L, previousPosition = position,
            previousPressed = previous, isInitiallyConsumed = false,
        )
        val changes = mutableListOf(change(1L, wasDown))
        if (extraPointer) changes.add(change(2L, false))
        position = next
        events.add(PointerEventPass.Initial to {
            before()
            currentEvent = PointerEvent(changes)
        })
        events.add(PointerEventPass.Main to {
            if (!wasDown) childDown()
            if (consumedByChild && !changes.first().isConsumed) changes.first().consume()
        })
        events.add(PointerEventPass.Final to {})
    }

    private class EndOfInput : RuntimeException()

    override suspend fun awaitPointerEvent(pass: PointerEventPass): PointerEvent {
        while (true) {
            val (phase, dispatch) = events.removeFirstOrNull() ?: throw EndOfInput()
            dispatch()
            if (phase == pass) return currentEvent
        }
    }

    override suspend fun <R> awaitPointerEventScope(block: suspend AwaitPointerEventScope.() -> R): R =
        block(this)

    fun replay(markdownAtStart: Boolean? = null) {
        val input: PointerInputScope = this@DrawerInput
        val controller = DrawerDragController({ open }, { true }, { deltas.add(it) }, { releases.add(it) })
        childDown = { controller.markdownAtStart = markdownAtStart }
        // The restricted event scope requires an empty coroutine context.
        var outcome: Result<Unit>? = null
        val replay = suspend {
            try {
                input.detectDrawerGestures(controller)
            } catch (_: EndOfInput) {
                // The production detector waits indefinitely for the next gesture.
            }
        }
        replay.startCoroutine(Continuation(EmptyCoroutineContext) { outcome = it })
        checkNotNull(outcome).getOrThrow()
    }
}
