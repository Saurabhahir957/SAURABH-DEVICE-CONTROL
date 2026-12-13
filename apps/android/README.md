# SDC Companion (Android)

This is the Android project foundation. It currently provides an on-device permission center for camera and media-library permissions and reports the current OS permission state.

It does not yet pair with the backend, upload media, start camera sessions, or run background tasks. Those functions are intentionally not simulated.

## Build
Use Android Studio with JDK 17 and Android SDK 35, or run the repository's Android GitHub Actions workflow. The CI workflow currently builds a debug APK artifact.

## Permission behavior
Permissions are requested only after a user taps the relevant button. Android 14+ selected-photo/video access is declared and requested where supported. Permission status can change at any time in Android Settings; production synchronization must re-check permission before every operation.
