# Architecture

MotionService is a camera-typed LifecycleService. It enters the foreground from the visible activity, binds CameraX to the service lifecycle and analyzes frames with KEEP_ONLY_LATEST backpressure.

Frames are passed to MediaPipe Hand Landmarker in VIDEO mode. The 21-point normalized landmarks are consumed by GestureInterpreter. Commands are sent to GestureAccessibilityService, which draws a TYPE_ACCESSIBILITY_OVERLAY cursor and dispatches taps or multi-stroke gestures.

- MainActivity: permission onboarding and one-button activation.
- MotionService: camera and MediaPipe lifetimes.
- GestureAccessibilityService: Android gesture injection and cursor overlay.
- MotionTileService: Quick Settings entry point to the visible activity.
- Persistent notification: ongoing status and direct stop action.

No network permission is declared. The model is downloaded at build time and packaged in the APK; runtime inference is offline. The accessibility service cannot retrieve window content.
