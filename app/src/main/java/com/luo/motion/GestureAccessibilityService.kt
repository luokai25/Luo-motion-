package com.luo.motion

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import kotlin.math.roundToInt
import java.lang.ref.WeakReference

class GestureAccessibilityService : AccessibilityService() {
    private var wm: WindowManager? = null
    private var cursor: FrameLayout? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var screenWidth = 1
    private var screenHeight = 1

    override fun onServiceConnected() {
        super.onServiceConnected()
        currentReference = WeakReference(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        screenWidth = resources.displayMetrics.widthPixels
        screenHeight = resources.displayMetrics.heightPixels
        val view = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(235, 225, 232, 240))
                setStroke(dp(2), Color.DKGRAY)
            }
        }
        val params = WindowManager.LayoutParams(
            dp(18), dp(18), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        try { wm?.addView(view, params); cursor = view } catch (_: Exception) { }
    }

    fun showCursor(x: Float, y: Float, visible: Boolean) {
        val view = cursor ?: return
        view.post {
            view.visibility = if (visible) android.view.View.VISIBLE else android.view.View.INVISIBLE
            if (visible) {
                val params = view.layoutParams as? WindowManager.LayoutParams ?: return@post
                params.x = x.roundToInt().coerceIn(0, screenWidth - dp(18))
                params.y = y.roundToInt().coerceIn(0, screenHeight - dp(18))
                try { wm?.updateViewLayout(view, params) } catch (_: Exception) { }
            }
        }
    }

    private fun dispatchTrackedGesture(label: String, gesture: GestureDescription) {
        try {
            val accepted = dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription) {
                    MotionService.reportGestureStatus("$label completed")
                }

                override fun onCancelled(gestureDescription: GestureDescription) {
                    MotionService.reportGestureStatus("$label cancelled by Android")
                }
            }, mainHandler)
            if (!accepted) MotionService.reportGestureStatus("$label rejected by Android")
            else MotionService.reportGestureStatus("$label dispatched")
        } catch (error: Exception) {
            MotionService.reportGestureStatus("$label failed: ${error.javaClass.simpleName}")
        }
    }

    fun tap(x: Float, y: Float) {
        mainHandler.post {
            val path = Path().apply { moveTo(x, y); lineTo(x + 1f, y + 1f) }
            dispatchTrackedGesture("Tap", GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 70)).build())
        }
    }

    fun swipe(sx: Float, sy: Float, ex: Float, ey: Float, duration: Long) {
        mainHandler.post {
            val path = Path().apply { moveTo(sx, sy); lineTo(ex, ey) }
            dispatchTrackedGesture("Swipe", GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, duration.coerceIn(100, 800))).build())
        }
    }

    fun multiSwipe(paths: List<Pair<Point, Point>>, duration: Long) {
        mainHandler.post {
            val builder = GestureDescription.Builder()
            paths.forEach { (start, end) ->
                val path = Path().apply { moveTo(start.x, start.y); lineTo(end.x, end.y) }
                builder.addStroke(GestureDescription.StrokeDescription(path, 0, duration.coerceIn(100, 800)))
            }
            dispatchTrackedGesture("Multi-touch", builder.build())
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (current === this) currentReference = null
        try { cursor?.let { wm?.removeView(it) } } catch (_: Exception) { }
        cursor = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var currentReference: WeakReference<GestureAccessibilityService>? = null
        val current: GestureAccessibilityService? get() = currentReference?.get()

        fun isEnabled(context: Context): Boolean {
            val expected = context.packageName + "/" + GestureAccessibilityService::class.java.name
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
        }
    }
}
