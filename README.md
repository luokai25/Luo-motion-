# Luo Motion

Touchless Android control using the front camera. Hand landmarks are processed locally with MediaPipe; camera frames are never uploaded.

## Included
- Single ON/OFF activation control.
- CameraX front-camera analysis in a camera foreground service.
- MediaPipe Hand Landmarker, two hands and 21 landmarks per hand.
- Accessibility service for taps, swipes, multi-stroke gestures and an overlay cursor.
- Persistent notification with a DEACTIVATE action.
- Quick Settings tile that opens the app and toggles the mode when permissions are already configured.
- Dark graphite and silver Compose interface.

## Gestures
| Gesture | Action |
| --- | --- |
| Index finger extended | Move pointer |
| Thumb and index pinch, then release | Tap |
| Pinch, move hand, then release | Swipe-like drag |
| Index and middle fingers | Two-finger scroll |
| Two hands moving index fingertips apart/together | Pinch zoom |
| Closed fist | Pause gesture interpretation |

Gesture thresholds accumulate movement over multiple camera frames so slower hand movements can still trigger scrolling and zooming. Pointing with one finger is explicitly distinguished from a closed fist.

## Setup
1. Open Luo Motion and grant camera permission.
2. Enable Luo Motion in Android Accessibility settings.
3. Return and press ACTIVATE.
4. Minimize the app; the camera foreground service and ongoing notification remain active.
5. Press DEACTIVATE in the notification or app to stop.

Add the Luo Motion tile from Android Quick Settings. Once permissions are configured, tapping the tile brings the activity to the foreground and toggles the service. Android's while-in-use camera restrictions mean the tile cannot silently start camera capture from a background-only state.

## Build
Android Studio, JDK 17 and Android SDK 35. The Gradle build downloads the official MediaPipe model into app assets before preBuild, packaging it into the APK. Inference works offline after installation.

`gradle testDebugUnitTest assembleDebug`

Output: `app/build/outputs/apk/debug/app-debug.apk`.

## Android constraints
- Android 14+ requires camera foreground-service type and permission. Capture is started from the visible activity after ACTIVATE.
- Accessibility interaction must be enabled manually by the user.
- OEM battery/thermal policies may still stop camera services.
- Multi-touch actions only work in apps that support those gestures.
- Pinch-and-move is emitted as a swipe on release; it is not a sustained finger-down drag. A true continuous drag needs a chained AccessibilityService gesture implementation and device testing.

## Privacy
No account, backend, analytics or video upload. Camera frames and landmarks stay on-device.
