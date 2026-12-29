package com.luo.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GestureInterpreterTest {
    @Before fun reset() = GestureInterpreter.reset()

    @Test fun indexFingerPointingMovesCursorInsteadOfPausing() {
        val commands = mutableListOf<GestureCommand>()
        GestureInterpreter.process(listOf(pointingHandAt(0.50f)), 1080, 2400, 500L) { commands += it }
        assertTrue(commands.any { it is GestureCommand.Cursor })
        assertTrue(commands.none { it is GestureCommand.Pause })
    }

    @Test fun thumbIndexPinchAndReleaseEmitsTap() {
        val commands = mutableListOf<GestureCommand>()
        val pinched = handBase().toMutableList().apply {
            this[8] = Point(0.50f, 0.20f)
            this[6] = Point(0.50f, 0.38f)
            this[4] = Point(0.51f, 0.22f)
        }
        GestureInterpreter.process(listOf(pinched), 1080, 2400, 500L) { commands += it }
        GestureInterpreter.process(listOf(pinched), 1080, 2400, 520L) { commands += it }
        val released = pinched.toMutableList().apply { this[4] = Point(0.25f, 0.50f) }
        GestureInterpreter.process(listOf(released), 1080, 2400, 600L) { commands += it }
        assertEquals(1, commands.count { it is GestureCommand.Tap })
    }

    @Test fun movingPinchAndReleaseEmitsSwipeInsteadOfTap() {
        val commands = mutableListOf<GestureCommand>()
        val first = handBase().toMutableList().apply {
            this[8] = Point(0.50f, 0.20f)
            this[6] = Point(0.50f, 0.38f)
            this[4] = Point(0.51f, 0.22f)
        }
        GestureInterpreter.process(listOf(first), 1080, 2400, 500L) { commands += it }
        val moved = first.map { Point(it.x - 0.10f, it.y) }.toMutableList().apply {
            this[4] = Point(0.41f, 0.22f)
            this[8] = Point(0.40f, 0.20f)
        }
        GestureInterpreter.process(listOf(moved), 1080, 2400, 540L) { commands += it }
        val released = moved.toMutableList().apply { this[4] = Point(0.20f, 0.50f) }
        GestureInterpreter.process(listOf(released), 1080, 2400, 620L) { commands += it }
        assertEquals(1, commands.count { it is GestureCommand.Swipe })
        assertEquals(0, commands.count { it is GestureCommand.Tap })
    }

    @Test fun losingHandDuringPinchDoesNotCreateAccidentalTap() {
        val commands = mutableListOf<GestureCommand>()
        val pinched = handBase().toMutableList().apply {
            this[8] = Point(0.50f, 0.20f)
            this[6] = Point(0.50f, 0.38f)
            this[4] = Point(0.51f, 0.22f)
        }
        GestureInterpreter.process(listOf(pinched), 1080, 2400, 500L) { commands += it }
        GestureInterpreter.process(emptyList(), 1080, 2400, 540L) { commands += it }
        val released = pinched.toMutableList().apply { this[4] = Point(0.25f, 0.50f) }
        GestureInterpreter.process(listOf(released), 1080, 2400, 600L) { commands += it }
        assertEquals(0, commands.count { it is GestureCommand.Tap })
    }

    @Test fun malformedLandmarkFrameIsIgnoredSafely() {
        val commands = mutableListOf<GestureCommand>()
        GestureInterpreter.process(listOf(List(10) { Point(0.5f, 0.5f) }), 1080, 2400, 500L) { commands += it }
        assertTrue(commands.isEmpty())
    }

    @Test fun closedFistPausesAfterThreeFrames() {
        val commands = mutableListOf<GestureCommand>()
        val fist = closedFist()
        GestureInterpreter.process(listOf(fist), 1080, 2400, 500L) { commands += it }
        GestureInterpreter.process(listOf(fist), 1080, 2400, 520L) { commands += it }
        GestureInterpreter.process(listOf(fist), 1080, 2400, 540L) { commands += it }
        assertEquals(1, commands.count { it is GestureCommand.Pause })
    }

    @Test fun twoFingerMovementEmitsScrollAtFingerPosition() {
        val commands = mutableListOf<GestureCommand>()
        GestureInterpreter.process(listOf(twoFingerHand(0.50f)), 1000, 2000, 500L) { commands += it }
        GestureInterpreter.process(listOf(twoFingerHand(0.57f)), 1000, 2000, 700L) { commands += it }
        val scroll = commands.filterIsInstance<GestureCommand.MultiSwipe>().single()
        assertTrue(scroll.paths.all { (start, end) -> end.y > start.y })
        assertTrue(scroll.paths.all { (start, _) -> start.y > 500f && start.y < 1500f })
    }

    @Test fun scrollGesturesAreDebouncedBeyondTheirDispatchDuration() {
        val commands = mutableListOf<GestureCommand>()
        GestureInterpreter.process(listOf(twoFingerHand(0.50f)), 1000, 2000, 500L) { commands += it }
        GestureInterpreter.process(listOf(twoFingerHand(0.57f)), 1000, 2000, 700L) { commands += it }
        GestureInterpreter.process(listOf(twoFingerHand(0.64f)), 1000, 2000, 800L) { commands += it }
        assertEquals(1, commands.count { it is GestureCommand.MultiSwipe })
        GestureInterpreter.process(listOf(twoFingerHand(0.64f)), 1000, 2000, 1000L) { commands += it }
        assertEquals(2, commands.count { it is GestureCommand.MultiSwipe })
    }

    @Test fun twoHandsMovingApartEmitsZoomGesture() {
        val commands = mutableListOf<GestureCommand>()
        GestureInterpreter.process(listOf(pointingHandAt(0.35f), pointingHandAt(0.65f)), 1000, 2000, 500L) { commands += it }
        GestureInterpreter.process(listOf(pointingHandAt(0.25f), pointingHandAt(0.75f)), 1000, 2000, 750L) { commands += it }
        val zoom = commands.filterIsInstance<GestureCommand.MultiSwipe>().single()
        val centerX = 500f
        assertTrue(zoom.paths.all { (start, end) -> kotlin.math.abs(end.x - centerX) > kotlin.math.abs(start.x - centerX) })
    }

    private fun pointingHandAt(x: Float): List<Point> = handBase().toMutableList().apply {
        this[8] = Point(x, 0.20f)
        this[6] = Point(x, 0.38f)
    }

    private fun twoFingerHand(indexY: Float): List<Point> = handBase().toMutableList().apply {
        this[8] = Point(0.48f, indexY)
        this[6] = Point(0.48f, indexY + 0.15f)
        this[12] = Point(0.55f, indexY)
        this[10] = Point(0.55f, indexY + 0.15f)
    }

    private fun closedFist(): List<Point> = handBase().toMutableList().apply {
        this[8] = Point(0.50f, 0.55f); this[6] = Point(0.50f, 0.40f)
        this[12] = Point(0.55f, 0.55f); this[10] = Point(0.55f, 0.40f)
        this[16] = Point(0.60f, 0.55f); this[14] = Point(0.60f, 0.40f)
        this[20] = Point(0.65f, 0.55f); this[18] = Point(0.65f, 0.40f)
    }

    private fun handBase(): List<Point> = List(21) { Point(0.50f, 0.50f) }.toMutableList().apply {
        this[0] = Point(0.50f, 0.80f)
        this[4] = Point(0.30f, 0.50f)
        this[6] = Point(0.50f, 0.40f); this[8] = Point(0.50f, 0.55f)
        this[10] = Point(0.55f, 0.40f); this[12] = Point(0.55f, 0.55f)
        this[14] = Point(0.60f, 0.40f); this[16] = Point(0.60f, 0.55f)
        this[18] = Point(0.65f, 0.40f); this[20] = Point(0.65f, 0.55f)
    }
}
