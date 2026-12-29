package com.luo.motion

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.graphics.createBitmap
import androidx.lifecycle.LifecycleService
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class MotionService : LifecycleService() {
    private var cameraProvider: ProcessCameraProvider? = null
    private var handLandmarker: HandLandmarker? = null
    private lateinit var analyzerExecutor: ExecutorService
    private val processing = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val startupWatchdog = Runnable {
        if (isRunning && (trackingStatus.startsWith("Preparing") || trackingStatus.startsWith("Starting camera"))) {
            stopMotion("Activation timed out. Camera or hand tracking did not become ready. Please try again.")
        }
    }
    private val landmarkerLock = Any()
    private var lastFrameTime = 0L

    override fun onCreate() {
        super.onCreate()
        analyzerExecutor = Executors.newSingleThreadExecutor()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> stopMotion()
            ACTION_START, null -> startMotion()
        }
        return START_NOT_STICKY
    }

    private fun startMotion() {
        if (isRunning) return
        try {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= 30) {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isRunning = true
            trackingStatus = "Preparing hand tracking…"
            gestureStatus = "Waiting for your first gesture"
            mainHandler.removeCallbacks(startupWatchdog)
            mainHandler.postDelayed(startupWatchdog, 25_000L)
            awaitAccessibilityAndStart(0)
        } catch (error: Exception) {
            android.util.Log.e(TAG, "Unable to start touchless tracking", error)
            stopMotion("Activation failed: ${error.javaClass.simpleName}: ${error.localizedMessage ?: "no details"}")
        }
    }

    private fun awaitAccessibilityAndStart(attempt: Int) {
        if (!isRunning) return
        if (GestureAccessibilityService.current != null) {
            initializeHandTracking()
            return
        }
        if (attempt >= 10) {
            stopMotion("Accessibility permission is enabled, but Android has not connected the gesture service. Open Accessibility settings, turn Luo Motion off and on, then retry.")
            return
        }
        mainHandler.postDelayed({ awaitAccessibilityAndStart(attempt + 1) }, 500L)
    }

    private fun initializeHandTracking() {
        // Keep MediaPipe initialization off the main thread.
        analyzerExecutor.execute {
            try {
                val landmarker = HandLandmarker.createFromOptions(
                    applicationContext,
                    HandLandmarker.HandLandmarkerOptions.builder()
                        .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build())
                        .setRunningMode(RunningMode.VIDEO)
                        .setNumHands(2)
                        .setMinHandDetectionConfidence(0.55f)
                        .setMinHandPresenceConfidence(0.55f)
                        .setMinTrackingConfidence(0.5f)
                        .build()
                )
                if (!isRunning) {
                    landmarker.close()
                    return@execute
                }
                handLandmarker = landmarker
                androidx.core.content.ContextCompat.getMainExecutor(this).execute {
                    if (isRunning) {
                        trackingStatus = "Starting camera…"
                        bindCamera()
                    } else {
                        handLandmarker?.close()
                        handLandmarker = null
                    }
                }
            } catch (error: LinkageError) {
                android.util.Log.e(TAG, "MediaPipe native runtime could not be loaded", error)
                androidx.core.content.ContextCompat.getMainExecutor(this).execute {
                    stopMotion("MediaPipe native runtime failed: ${error.javaClass.simpleName}")
                }
            } catch (error: Exception) {
                android.util.Log.e(TAG, "Unable to initialize hand tracking model", error)
                androidx.core.content.ContextCompat.getMainExecutor(this).execute {
                    stopMotion("Hand tracking failed: ${error.javaClass.simpleName}: ${error.localizedMessage ?: "no details"}")
                }
            }
        }
    }

    private fun bindCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                if (!isRunning) return@addListener
                val provider = future.get()
                if (!isRunning) return@addListener
                cameraProvider = provider
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                analysis.setAnalyzer(analyzerExecutor) { analyze(it) }
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
                trackingStatus = "Camera running — show one hand to the camera"
            } catch (error: Exception) {
                android.util.Log.e(TAG, "Camera binding failed", error)
                stopMotion("Camera failed: ${error.localizedMessage ?: error.javaClass.simpleName}")
            }
        }, androidx.core.content.ContextCompat.getMainExecutor(this))
    }

    private fun analyze(image: ImageProxy) {
        if (!processing.compareAndSet(false, true)) {
            image.close()
            return
        }
        var frameBitmap: Bitmap? = null
        try {
            val plane = image.planes.first()
            val buffer = plane.buffer
            buffer.rewind()
            val paddedWidth = image.width + (plane.rowStride - plane.pixelStride * image.width) / plane.pixelStride
            val padded = createBitmap(paddedWidth, image.height)
            padded.copyPixelsFromBuffer(buffer)

            // Bitmap.createBitmap may return the source itself when the crop is the full bitmap.
            val raw = if (paddedWidth == image.width) padded else {
                Bitmap.createBitmap(padded, 0, 0, image.width, image.height).also { padded.recycle() }
            }
            val rotation = image.imageInfo.rotationDegrees
            frameBitmap = if (rotation == 0) raw else {
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
                    .also { raw.recycle() }
            }

            val mpImage = BitmapImageBuilder(frameBitmap!!).build()
            val timestamp = SystemClock.uptimeMillis().coerceAtLeast(lastFrameTime + 1)
            lastFrameTime = timestamp
            synchronized(landmarkerLock) {
                if (isRunning) handLandmarker?.detectForVideo(mpImage, timestamp)?.let { processResult(it) }
            }
        } catch (error: LinkageError) {
            android.util.Log.e(TAG, "MediaPipe native inference failed", error)
            androidx.core.content.ContextCompat.getMainExecutor(this).execute {
                if (isRunning) stopMotion("MediaPipe inference failed: ${error.javaClass.simpleName}")
            }
        } catch (error: Exception) {
            android.util.Log.w(TAG, "Frame processing skipped", error)
        } finally {
            frameBitmap?.takeUnless { it.isRecycled }?.recycle()
            image.close()
            processing.set(false)
        }
    }

    private fun processResult(result: HandLandmarkerResult) {
        val hands = result.landmarks().map { points -> points.map { Point(it.x(), it.y()) } }
        if (hands.isEmpty()) {
            trackingStatus = "Searching for a hand — keep it visible and well lit"
            // Do not leave a stale pointer on screen after tracking is lost.
            GestureAccessibilityService.current?.showCursor(0f, 0f, false)
        } else {
            trackingStatus = "Hand detected (${hands.size}) — point with your index finger or pinch to tap"
        }
        if (GestureAccessibilityService.current == null) trackingStatus = "Gesture access is disconnected. Re-enable Luo Motion in Android Accessibility settings."
        val metrics = resources.displayMetrics
        GestureInterpreter.process(hands, metrics.widthPixels, metrics.heightPixels) { command ->
            when (command) {
                is GestureCommand.Cursor -> GestureAccessibilityService.current?.showCursor(command.x, command.y, true)
                is GestureCommand.Tap -> GestureAccessibilityService.current?.tap(command.x, command.y)
                is GestureCommand.Swipe -> GestureAccessibilityService.current?.swipe(command.startX, command.startY, command.endX, command.endY, command.duration)
                is GestureCommand.MultiSwipe -> GestureAccessibilityService.current?.multiSwipe(command.paths, command.duration)
                GestureCommand.Pause -> GestureAccessibilityService.current?.showCursor(0f, 0f, false)
            }
        }
    }

    private fun stopMotion(status: String = "Touchless mode is off") {
        mainHandler.removeCallbacks(startupWatchdog)
        isRunning = false
        trackingStatus = status
        cameraProvider?.unbindAll()
        cameraProvider = null
        // Close MediaPipe on the same serialized executor used for inference. This avoids
        // racing native close() against detectForVideo() while a camera frame is in flight.
        if (::analyzerExecutor.isInitialized && !analyzerExecutor.isShutdown) {
            analyzerExecutor.execute {
                synchronized(landmarkerLock) {
                    handLandmarker?.close()
                    handLandmarker = null
                }
            }
        }
        GestureInterpreter.reset()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(): Notification {
        val stopPending = PendingIntent.getService(
            this, 11, Intent(this, MotionService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openPending = PendingIntent.getActivity(
            this, 12, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_motion_tile)
            .setContentTitle("Luo Motion is active")
            .setContentText("Hand tracking is running on this device")
            .setContentIntent(openPending)
            .setOngoing(true)
            .addAction(0, "DEACTIVATE", stopPending)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun createNotificationChannel() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Luo Motion", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows when touchless control is active."
            }
        )
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(startupWatchdog)
        isRunning = false
        cameraProvider?.unbindAll()
        cameraProvider = null
        if (::analyzerExecutor.isInitialized && !analyzerExecutor.isShutdown) {
            // Drain any in-flight frame before releasing the native MediaPipe task.
            try {
                analyzerExecutor.execute {
                    synchronized(landmarkerLock) {
                        handLandmarker?.close()
                        handLandmarker = null
                    }
                }
            } catch (error: java.util.concurrent.RejectedExecutionException) {
                android.util.Log.w(TAG, "Analyzer executor already stopped during cleanup", error)
            }
            analyzerExecutor.shutdown()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent): IBinder? {
        super.onBind(intent)
        return null
    }

    companion object {
        const val ACTION_START = "com.luo.motion.START"
        const val ACTION_STOP = "com.luo.motion.STOP"
        private const val CHANNEL_ID = "luo_motion_active"
        private const val NOTIFICATION_ID = 4102
        private const val TAG = "LuoMotion"

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var trackingStatus: String = "Touchless mode is off"
            private set

        @Volatile
        var gestureStatus: String = "No gesture sent yet"
            private set

        fun reportGestureStatus(message: String) {
            gestureStatus = message
        }

        fun reportStartupFailure(message: String) {
            trackingStatus = message
            isRunning = false
        }
    }
}
