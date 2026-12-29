# Luo Motion

Touchless Android control using the front camera. Hand landmarks are processed locally with MediaPipe; camera frames are never uploaded.

## Included
- Single ON/OFF activation control.
- CameraX front-camera analysis in a camera foreground service.
- MediaPipe Hand Landmarker, two hands and 21 landmarks per hand.
- Accessibility service for taps, swipes, multi-stroke gestures and an overlay cursor.
- Persistent notification with DEACTIVATE action.
- Quick Settings tile that opens the control screen.
- Dark graphite and silver Compose interface.

## Gestures
| Gesture | Action |
| --- | --- |
| Index finger extended | Move pointer |
| Thumb and index pinch, then release | Tap |
| Pinch, move, then release | Swipe/drag-like gesture |
| Index and middle fingers | Two-finger scroll |
| Two hands moving index fingertips apart/together | Pinch zoom |
| Closed fist | Pause gesture interpretation |

## Setup
1. Open Luo Motion and grant camera permission.
2. Enable Luo Motion in Android Accessibility settings.
3. Return and press ACTIVATE.
4. Minimize the app; the camera foreground service and ongoing notification remain active.
5. Press DEACTIVATE in the notification or app to stop.

Add the Luo Motion tile from Android Quick Settings. Tapping the tile opens the control screen. Android's while-in-use camera restrictions mean a tile cannot silently start camera capture from the background.

## Build
Android Studio, JDK 17 and Android SDK 35. The Gradle build downloads the official MediaPipe model into app assets before preBuild, packaging it into the APK. Inference works offline after installation.

`gradle assembleDebug`

Output: `app/build/outputs/apk/debug/app-debug.apk`.

## Android constraints
- Android 14+ requires camera foreground-service type and permission. Capture is started from the visible activity after ACTIVATE.
- Accessibility interaction must be enabled manually by the user.
- OEM battery/thermal policies may still stop camera services.
- Multi-touch actions only work in apps that support those gestures.
- Pinch-and-move is emitted as a swipe on release; AccessibilityService cannot preserve a physical touch-down across independent gesture dispatches.

## Privacy
No account, backend, analytics or video upload. Camera frames and landmarks stay on-device.
