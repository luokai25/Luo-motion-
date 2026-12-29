package com.luo.motion

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private var activateAfterAccessibility = false
    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            activateAfterAccessibility = true
            if (GestureAccessibilityService.isEnabled(this)) {
                activateAfterAccessibility = false
                toggleMotion(true)
            } else {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
    }
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private var quickTileTogglePending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        quickTileTogglePending = intent.getBooleanExtra(EXTRA_FROM_QUICK_TILE, false)
        intent.removeExtra(EXTRA_FROM_QUICK_TILE)

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            LuoMotionScreen(
                cameraGranted = { ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED },
                accessibilityEnabled = { GestureAccessibilityService.isEnabled(this) },
                accessibilityConnected = { GestureAccessibilityService.current != null },
                onRequestCamera = { cameraPermission.launch(Manifest.permission.CAMERA) },
                onOpenAccessibility = {
                    activateAfterAccessibility = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                onToggle = ::toggleMotion
            )
        }
    }

    override fun onResume() {
        super.onResume()
        consumeQuickTileToggle()
        if (activateAfterAccessibility &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
            GestureAccessibilityService.isEnabled(this)
        ) {
            activateAfterAccessibility = false
            toggleMotion(true)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_FROM_QUICK_TILE, false)) {
            intent.removeExtra(EXTRA_FROM_QUICK_TILE)
            quickTileTogglePending = true
            if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                window.decorView.post { consumeQuickTileToggle() }
            }
        }
    }

    private fun consumeQuickTileToggle() {
        if (!quickTileTogglePending) return
        quickTileTogglePending = false
        val cameraGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (!cameraGranted || !GestureAccessibilityService.isEnabled(this)) return
        toggleMotion(!MotionService.isRunning)
    }

    private fun toggleMotion(active: Boolean) {
        val serviceIntent = Intent(this, MotionService::class.java)
            .setAction(if (active) MotionService.ACTION_START else MotionService.ACTION_STOP)
        try {
            if (active) {
                ContextCompat.startForegroundService(this, serviceIntent)
            } else {
                startService(serviceIntent)
            }
        } catch (error: Exception) {
            MotionService.reportStartupFailure("Could not start touchless mode: ${error.javaClass.simpleName}: ${error.localizedMessage ?: "no details"}")
        }
    }

    companion object {
        const val EXTRA_FROM_QUICK_TILE = "com.luo.motion.FROM_QUICK_TILE"
    }
}

private val Ink = Color(0xFF090B0F)
private val Panel = Color(0xFF151920)
private val Silver = Color(0xFFB7BEC8)
private val Muted = Color(0xFF89929E)

@Composable
private fun LuoMotionScreen(
    cameraGranted: () -> Boolean,
    accessibilityEnabled: () -> Boolean,
    accessibilityConnected: () -> Boolean,
    onRequestCamera: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    var active by remember { mutableStateOf(MotionService.isRunning) }
    var cameraOk by remember { mutableStateOf(cameraGranted()) }
    var accessOk by remember { mutableStateOf(accessibilityEnabled()) }
    var accessConnected by remember { mutableStateOf(accessibilityConnected()) }
    var trackingStatus by remember { mutableStateOf(MotionService.trackingStatus) }
    var gestureStatus by remember { mutableStateOf(MotionService.gestureStatus) }
    val hasFailure = !active && (trackingStatus.contains("failed", ignoreCase = true) || trackingStatus.startsWith("Could not start"))

    LaunchedEffect(Unit) {
        while (true) {
            active = MotionService.isRunning
            cameraOk = cameraGranted()
            accessOk = accessibilityEnabled()
            accessConnected = accessibilityConnected()
            trackingStatus = MotionService.trackingStatus
            gestureStatus = MotionService.gestureStatus
            kotlinx.coroutines.delay(500)
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Ink,
            surface = Panel,
            primary = Silver,
            onPrimary = Ink,
            onBackground = Color(0xFFF1F3F6),
            onSurface = Color(0xFFF1F3F6)
        )
    ) {
        Column(
            Modifier.fillMaxSize().background(Ink).padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("LUO", fontSize = 13.sp, letterSpacing = 5.sp, color = Silver, fontWeight = FontWeight.Bold)
                    Text("MOTION", fontSize = 25.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold)
                }
                Surface(shape = CircleShape, color = if (active) Color(0xFF17372C) else Color(0xFF272C34)) {
                    Text(
                        if (active) "●  ACTIVE" else "○  OFF",
                        color = if (active) Color(0xFF7DE0AE) else Silver,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.weight(1f))
            Box(contentAlignment = Alignment.Center) {
                Surface(shape = CircleShape, color = if (active) Color(0xFF182D28) else Color(0xFF171C23), modifier = Modifier.size(246.dp)) {}
                Surface(shape = CircleShape, color = if (active) Color(0xFF29483D) else Color(0xFF252C35), modifier = Modifier.size(202.dp)) {}
                Button(
                    onClick = {
                        cameraOk = cameraGranted()
                        accessOk = accessibilityEnabled()
                        if (!cameraOk) onRequestCamera()
                        else if (!accessOk) onOpenAccessibility()
                        else onToggle(!active)
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (active) Color(0xFFB8C0CA) else Color(0xFF303944),
                        contentColor = if (active) Ink else Color.White
                    ),
                    modifier = Modifier.size(158.dp),
                    contentPadding = PaddingValues(8.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (active) "TURN OFF" else "ACTIVATE", fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Text("Touchless mode", fontSize = 10.sp, color = if (active) Color(0xFF34404A) else Silver)
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text("LIVE STATUS", color = Silver, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(if (active || hasFailure) trackingStatus else "Ready when you are. Activate touchless mode to start the front camera.", color = when { hasFailure -> Color(0xFFFFB86B); active && trackingStatus.startsWith("Hand detected") -> Color(0xFF7DE0AE); else -> Muted }, fontSize = 12.sp, lineHeight = 17.sp)
                    if (active) Text("LAST GESTURE  •  $gestureStatus", color = Silver, fontSize = 10.sp, lineHeight = 14.sp)
                    if (active && !accessOk) Text("Enable Luo Motion gesture control in Android Accessibility settings.", color = Color(0xFFFFB86B), fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                if (active) "Try: point with index finger • pinch thumb + index to tap" else "Your phone, controlled by movement.",
                color = Muted,
                fontSize = 13.sp
            )
            Spacer(Modifier.weight(1f))
            PermissionRow("Camera access", cameraOk, if (cameraOk) "Ready" else "Grant permission", onRequestCamera)
            Spacer(Modifier.height(10.dp))
            PermissionRow("Gesture access", accessOk && accessConnected, when { !accessOk -> "Enable in Android Settings"; accessConnected -> "Connected"; else -> "Reconnect service" }, onOpenAccessibility)
            Spacer(Modifier.height(18.dp))
            Text("PRIVACY & PERMISSIONS", color = Silver, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                "Camera: used only while Touchless mode is active. Hand tracking runs on this phone; video is not uploaded. " +
                    "Gesture access: lets Luo Motion send taps, swipes and scroll gestures in other apps. " +
                    "It does not retrieve or read on-screen text or window content. You can turn either permission off in Android Settings.",
                color = Muted,
                fontSize = 10.sp,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
private fun PermissionRow(title: String, ready: Boolean, action: String, onClick: () -> Unit) {
    Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(if (ready) "✓" else "○", color = if (ready) Color(0xFF7DE0AE) else Silver, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(12.dp))
            Text(title, modifier = Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            TextButton(onClick = onClick) { Text(action, fontSize = 11.sp, color = Silver) }
        }
    }
}
