# MediaPipe Tasks Vision uses native/runtime-loaded components.
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**

# These are Java annotation-processor APIs referenced only by build-time
# AutoValue processor metadata bundled in transitive dependency jars.
# Android runtime does not provide or execute annotation processors.
-dontwarn javax.annotation.processing.**
-dontwarn javax.lang.model.**
