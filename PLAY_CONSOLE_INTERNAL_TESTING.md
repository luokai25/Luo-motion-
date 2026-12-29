# Google Play Console — Luo Motion internal testing

This document is a preparation checklist for the Play Console owner. It is not a claim that a Play Console submission has been made.

## Store listing draft

**App name:** Luo Motion

**Short description:** Control your Android screen with natural hand gestures.

**Full description:**
Luo Motion lets you interact with your Android phone using hand movements detected by the front camera.

Point with your index finger to move the on-screen pointer. Pinch your thumb and index finger to tap. Use two fingers to scroll, bring two hands together or apart to zoom, and make a fist to pause gesture input.

Luo Motion uses on-device hand landmark detection. Camera frames are processed locally and are not uploaded by the app. Touchless mode runs only after you activate it and remains visible through an ongoing notification.

To perform taps, swipes and multi-touch gestures in other apps, Luo Motion requires you to manually enable its AccessibilityService in Android Settings. The service uses Android's gesture-dispatch API and is configured not to retrieve screen or window content. You can disable it at any time.

**Feature notes:** Pinch-and-move currently emits a swipe when the pinch is released; it is not yet a continuous finger-down drag. Device compatibility and gesture accuracy may vary with lighting, camera placement and hardware.

## Internal testing release notes

First internal test of Luo Motion 1.1.0:
- Front-camera hand tracking with on-device MediaPipe inference.
- Pointer, pinch tap, two-finger scroll, two-hand zoom and fist pause gestures.
- User-controlled camera foreground service with ongoing notification.
- Optional AccessibilityService for dispatching touch gestures.
- Liquid black-glass launcher branding.

Known limitation: pinch-and-move is currently swipe-like on release, not sustained drag.

## Data safety preparation

Based on the current app implementation:
- Data collected: none by the app's own code.
- Data shared: none by the app's own code.
- Camera frames and hand landmarks: processed locally; not uploaded or retained as recordings.
- Accessibility: user-enabled gesture dispatch; canRetrieveWindowContent is false.
- No account, ads, analytics, location, contacts, microphone or cloud-processing feature is included.

The Play Console owner must independently verify these answers against the final release and all included SDK behavior before submitting the Data safety form.

## App content and policy checklist

- [ ] Add a public privacy-policy URL (repository file: PRIVACY.md).
- [ ] Complete Data safety using the final app and SDK behavior.
- [ ] Complete the Accessibility API declaration, explaining that the feature is user-enabled and only dispatches hand-controlled gestures; it does not read screen content.
- [ ] Complete foreground-service / camera declarations and explain the user-initiated, ongoing camera session.
- [ ] Provide app access instructions for reviewers: grant camera permission, enable Luo Motion gesture control in Accessibility settings, then activate Touchless mode.
- [ ] Add tester email addresses or a Google Group to Internal testing.
- [ ] Upload the signed AAB, review Play's generated device compatibility and warnings, then roll out to internal testers.

## Release identity

- Application ID: com.luo.motion
- Version: 1.1.0 (versionCode 2)
- Target SDK: 36
- Release signing: persistent upload key configured in GitHub Actions repository secrets.

Only the Play Console account owner can complete declarations, invite testers and submit the release.
