# Luo Motion

Touchless Android control using the front camera. Hand landmarks are processed locally with MediaPipe; camera frames are never uploaded.

## Branding
The Android launcher uses a permanent liquid-black-glass adaptive icon with a chrome hand gesture and motion-ring motif. The app name is Luo Motion.

## Included
- Single ON/OFF activation control.
- CameraX front-camera analysis in a camera foreground service.
- MediaPipe Hand Landmarker, two hands and 21 landmarks per hand.
- Accessibility service for taps, swipes, multi-stroke gestures and an overlay cursor.
- Persistent notification with a DEACTIVATE action.
- Quick Settings tile that opens the app and toggles the mode when permissions are already configured.

## Privacy and permission disclosures
- CAMERA: used only after the user activates touchless mode. Frames and landmarks are processed on-device; no camera feed is uploaded.
- FOREGROUND_SERVICE and FOREGROUND_SERVICE_CAMERA: keep the user-started camera session running with an ongoing notification.
- POST_NOTIFICATIONS: displays the ongoing camera-session notification on Android 13+.
- Accessibility: the user must enable this service manually in Android Settings. It dispatches taps, swipes and multi-touch gestures. It sets `canRetrieveWindowContent=false` and does not read screen text, window content, passwords or personal data. Users can disable it at any time.
- No location, contacts, microphone, storage, internet, analytics or account permissions are declared by the app manifest.

## Gestures
| Gesture | Action |
| --- | --- |
| Index finger extended | Move pointer |
| Thumb and index pinch, then release | Tap |
| Pinch, move hand, then release | Swipe-like drag |
| Index and middle fingers | Two-finger scroll |
| Two hands moving index fingertips apart/together | Pinch zoom |
| Closed fist | Pause gesture interpretation |

## Setup
1. Open Luo Motion and grant camera permission.
2. Enable Luo Motion gesture control in Android Accessibility settings.
3. Review the in-app Privacy & Permissions disclosure and press ACTIVATE.
4. Minimize the app; the camera foreground service and ongoing notification remain active.
5. Press DEACTIVATE in the notification or app to stop.

## Build
Android Studio, JDK 17 and Android SDK 36. Gradle downloads the official MediaPipe model into app assets before preBuild. Inference works offline after installation.

`gradle testDebugUnitTest assembleDebug`

## Signed release and Play Console internal testing
The GitHub Actions workflow produces a signed APK and Android App Bundle (AAB) after these repository secrets are configured:
- `ANDROID_KEYSTORE_BASE64`: base64-encoded persistent release keystore.
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

Keep the keystore and passwords backed up securely. Never commit the keystore or passwords. Keep the same upload key once Play App Signing is configured.

After the signed AAB is produced, upload it in Play Console > Testing > Internal testing, add tester email addresses or a Google Group, review App content declarations (especially Accessibility usage and camera foreground service), add the privacy policy URL and Data safety answers, then roll out the internal test. Uploading the bundle and configuring testers require the app owner's Play Console access; the repository workflow cannot perform those account actions.

## Android constraints
- New Google Play apps submitted from 31 August 2026 must target Android 16 / API 36 or higher.
- Android 14+ requires camera foreground-service type and permission. Capture starts from the visible activity after ACTIVATE.
- Accessibility interaction must be enabled manually by the user.
- OEM battery/thermal policies may still stop camera services.
- Pinch-and-move currently emits a swipe on release; it is not a sustained finger-down drag.
