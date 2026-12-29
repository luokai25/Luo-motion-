package com.luo.motion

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
    private var smoothX = 0f; private var smoothY = 0f; private var initialized = false
    private var pinchStart: Point? = null; private var pinchMoved = false
    private var previousTwoY: Float? = null; private var previousZoom: Float? = null
    private var lastAction = 0L; private var fistFrames = 0
    fun reset() { initialized = false; pinchStart = null; pinchMoved = false; previousTwoY = null; previousZoom = null; fistFrames = 0; lastAction = 0L }
    fun process(hands: List<List<Point>>, width: Int, height: Int, emit: (GestureCommand) -> Unit) {
        if (hands.isEmpty()) { pinchStart = null; previousTwoY = null; previousZoom = null; return }
        val now = android.os.SystemClock.uptimeMillis(); val hand = hands.first()
        if (hand.size < 21) return
        if (isFist(hand)) { fistFrames++; if (fistFrames == 3) emit(GestureCommand.Pause); pinchStart = null; return }
        fistFrames = 0
        if (hands.size >= 2 && hands[1].size >= 21) {
            val a = hand[8]; val b = hands[1][8]; val distance = hypot(a.x - b.x, a.y - b.y); val previous = previousZoom
            if (previous != null && kotlin.math.abs(distance - previous) > 0.035f && now - lastAction > 180) {
                val pa = Point((1f-a.x)*width, a.y*height); val pb = Point((1f-b.x)*width, b.y*height); val delta = if (distance > previous) 65f else -65f
                emit(GestureCommand.MultiSwipe(listOf(pa to Point((pa.x-delta).coerceIn(0f,width.toFloat()),pa.y), pb to Point((pb.x+delta).coerceIn(0f,width.toFloat()),pb.y)),220L)); lastAction=now
            }
            previousZoom=distance; pinchStart=null; return
        } else previousZoom=null
        val indexUp=hand[8].y < hand[6].y-0.025f; val middleUp=hand[12].y < hand[10].y-0.015f
        val ringUp=hand[16].y < hand[14].y-0.015f; val pinkyUp=hand[20].y < hand[18].y-0.015f
        val two=indexUp && middleUp && !ringUp && !pinkyUp; val one=indexUp && !middleUp && !ringUp && !pinkyUp
        val pinch=hypot(hand[4].x-hand[8].x,hand[4].y-hand[8].y)<0.055f
        val x=(1f-hand[8].x).coerceIn(0f,1f)*width; val y=hand[8].y.coerceIn(0f,1f)*height
        if (!initialized) { smoothX=x; smoothY=y; initialized=true }; smoothX+=(x-smoothX)*0.38f; smoothY+=(y-smoothY)*0.38f
        val current=Point(smoothX,smoothY)
        if (two) {
            val center=(hand[8].y+hand[12].y)/2f; val previous=previousTwoY
            if (previous!=null && kotlin.math.abs(center-previous)>0.018f && now-lastAction>140) {
                val direction=if(center<previous) -1f else 1f; val sy=height*0.5f; val ey=(sy+direction*150f).coerceIn(30f,height-30f)
                emit(GestureCommand.MultiSwipe(listOf(Point(smoothX-18f,sy) to Point(smoothX-18f,ey),Point(smoothX+18f,sy) to Point(smoothX+18f,ey)),240L)); lastAction=now
            }
            previousTwoY=center; pinchStart=null; return
        } else previousTwoY=null
        if (one) emit(GestureCommand.Cursor(smoothX,smoothY))
        if (pinch) {
            if (pinchStart==null) { pinchStart=current; pinchMoved=false } else if (hypot(current.x-pinchStart!!.x,current.y-pinchStart!!.y)>42f) pinchMoved=true
        } else {
            val start=pinchStart
            if (start!=null) {
                if(now-lastAction>100) { if(pinchMoved) emit(GestureCommand.Swipe(start.x,start.y,current.x,current.y,420L)) else emit(GestureCommand.Tap(start.x,start.y)); lastAction=now }
                pinchStart=null; pinchMoved=false
            }
        }
    }
    private fun isFist(hand: List<Point>) = listOf(8 to 6,12 to 10,16 to 14,20 to 18).count { (tip,joint)->hand[tip].y>hand[joint].y }>=3
}
