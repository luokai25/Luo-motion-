package com.luo.motion

import kotlin.math.abs
import kotlin.math.hypot

data class Point(val x: Float, val y: Float)

sealed interface GestureCommand {
    data class Cursor(val x: Float, val y: Float) : GestureCommand
    data class Tap(val x: Float, val y: Float) : GestureCommand
    data class Swipe(val startX: Float, val startY: Float, val endX: Float, val endY: Float, val duration: Long = 260L) : GestureCommand
    data class MultiSwipe(val paths: List<Pair<Point, Point>>, val duration: Long = 260L) : GestureCommand
    data object Pause : GestureCommand
}

object GestureInterpreter {
    private var smoothX = 0f
    private var smoothY = 0f
    private var initialized = false
    private var pinchStart: Point? = null
    private var pinchLastPoint: Point? = null
    private var pinchWristAnchor: Point? = null
    private var pinchMoved = false
    private var previousTwoY: Float? = null
    private var previousZoom: Float? = null
    private var lastAction = 0L
    private var fistFrames = 0

    fun reset() {
        initialized = false
        pinchStart = null
        pinchLastPoint = null
        pinchWristAnchor = null
        pinchMoved = false
        previousTwoY = null
        previousZoom = null
        fistFrames = 0
        lastAction = 0L
    }

    fun process(
        hands: List<List<Point>>,
        width: Int,
        height: Int,
        nowMillis: Long = android.os.SystemClock.uptimeMillis(),
        emit: (GestureCommand) -> Unit
    ) {
        if (hands.isEmpty()) {
            pinchStart = null
            pinchLastPoint = null
            pinchWristAnchor = null
            previousTwoY = null
            previousZoom = null
            fistFrames = 0
            return
        }

        val hand = hands.first()
        if (hand.size < 21 || width <= 0 || height <= 0) return
        val now = nowMillis

        if (isFist(hand)) {
            fistFrames++
            if (fistFrames == 3) emit(GestureCommand.Pause)
            pinchStart = null
            pinchLastPoint = null
            pinchWristAnchor = null
            previousTwoY = null
            previousZoom = null
            return
        }
        fistFrames = 0

        if (hands.size >= 2 && hands[1].size >= 21) {
            val a = hand[8]
            val b = hands[1][8]
            val distance = hypot(a.x - b.x, a.y - b.y)
            val anchorDistance = previousZoom
            if (anchorDistance == null) {
                previousZoom = distance
            } else if (abs(distance - anchorDistance) > 0.06f && now - lastAction > 240) {
                val pa = Point((1f - a.x) * width, a.y * height)
                val pb = Point((1f - b.x) * width, b.y * height)
                val delta = if (distance > anchorDistance) 65f else -65f
                val centerX = (pa.x + pb.x) / 2f
                val directionA = if (pa.x >= centerX) 1f else -1f
                val directionB = -directionA
                emit(
                    GestureCommand.MultiSwipe(
                        listOf(
                            pa to Point((pa.x + directionA * delta).coerceIn(0f, width.toFloat()), pa.y),
                            pb to Point((pb.x + directionB * delta).coerceIn(0f, width.toFloat()), pb.y)
                        ),
                        220L
                    )
                )
                previousZoom = distance
                lastAction = now
            }
            pinchStart = null
            pinchLastPoint = null
            pinchWristAnchor = null
            previousTwoY = null
            return
        } else {
            previousZoom = null
        }

        val indexUp = hand[8].y < hand[6].y - 0.025f
        val middleUp = hand[12].y < hand[10].y - 0.015f
        val ringUp = hand[16].y < hand[14].y - 0.015f
        val pinkyUp = hand[20].y < hand[18].y - 0.015f
        // Scale pinch distance to the users palm so the gesture works at different camera distances.
        val palmScale = hypot(hand[0].x - hand[9].x, hand[0].y - hand[9].y).coerceAtLeast(0.08f)
        val pinchDistance = hypot(hand[4].x - hand[8].x, hand[4].y - hand[8].y)
        val pinch = pinchDistance / palmScale < 0.38f
        val two = indexUp && middleUp && !ringUp
        val one = indexUp && !middleUp

        val x = (1f - hand[8].x).coerceIn(0f, 1f) * width
        val y = hand[8].y.coerceIn(0f, 1f) * height
        if (!initialized) {
            smoothX = x
            smoothY = y
            initialized = true
        }
        smoothX += (x - smoothX) * 0.38f
        smoothY += (y - smoothY) * 0.38f

        if (two) {
            val centerY = (hand[8].y + hand[12].y) / 2f
            val centerX = (1f - (hand[8].x + hand[12].x) / 2f) * width
            val previous = previousTwoY
            if (previous == null) {
                previousTwoY = centerY
            } else {
                val deltaY = (centerY - previous) * height
                if (abs(deltaY) > 28f && now - lastAction > 260) {
                    val startY = (centerY * height).coerceIn(30f, height - 30f)
                    val endY = (startY + deltaY.coerceIn(-180f, 180f)).coerceIn(30f, height - 30f)
                    emit(
                        GestureCommand.MultiSwipe(
                            listOf(
                                Point(centerX - 18f, startY) to Point(centerX - 18f, endY),
                                Point(centerX + 18f, startY) to Point(centerX + 18f, endY)
                            ),
                            240L
                        )
                    )
                    previousTwoY = centerY
                    lastAction = now
                }
            }
            pinchStart = null
            pinchLastPoint = null
            pinchWristAnchor = null
            return
        } else {
            previousTwoY = null
        }

        if (one) emit(GestureCommand.Cursor(smoothX, smoothY))

        if (pinch) {
            val pinchPoint = Point(
                (1f - (hand[4].x + hand[8].x) / 2f).coerceIn(0f, 1f) * width,
                ((hand[4].y + hand[8].y) / 2f).coerceIn(0f, 1f) * height
            )
            val wristPoint = Point((1f - hand[0].x) * width, hand[0].y * height)
            if (pinchStart == null) {
                pinchStart = pinchPoint
                pinchLastPoint = pinchPoint
                pinchWristAnchor = wristPoint
                pinchMoved = false
            } else {
                val anchor = pinchWristAnchor
                if (anchor != null && hypot(wristPoint.x - anchor.x, wristPoint.y - anchor.y) > 42f) {
                    pinchMoved = true
                }
                pinchLastPoint = pinchPoint
            }
        } else {
            val start = pinchStart
            if (start != null && now - lastAction > 100) {
                val end = pinchLastPoint ?: start
                if (pinchMoved) {
                    emit(GestureCommand.Swipe(start.x, start.y, end.x, end.y, 420L))
                } else {
                    emit(GestureCommand.Tap(start.x, start.y))
                }
                lastAction = now
            }
            pinchStart = null
            pinchLastPoint = null
            pinchWristAnchor = null
            pinchMoved = false
        }
    }

    private fun isFist(hand: List<Point>): Boolean =
        listOf(8 to 6, 12 to 10, 16 to 14, 20 to 18).all { (tip, joint) -> hand[tip].y > hand[joint].y }
}
