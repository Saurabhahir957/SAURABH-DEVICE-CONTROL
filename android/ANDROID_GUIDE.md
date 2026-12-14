# SDC Companion (Android)
**Stack:** Kotlin, Jetpack Compose, CameraX, WorkManager, OkHttp, ML Kit QR scanner, EncryptedSharedPreferences. minSdk 26, targetSdk 34.

## Build
1. Open `android/` in Android Studio (it creates the Gradle wrapper), or run `gradle assembleDebug` with Gradle 8.9 + JDK 17.
2. Set the API URL (HTTPS only): edit `sdcApiUrl` in `gradle.properties` or pass `-PsdcApiUrl=https://your-api.onrender.com`.
3. APK: `app/build/outputs/apk/debug/app-debug.apk`. (Phase 4 adds the GitHub Actions build.)

## What it does
- **Login/Register** against the SDC API. Tokens are kept in Keystore-backed encrypted storage and removed on logout/disconnect.
- **Pairing:** scan the portal QR or type the code; sends real device info (manufacturer, model, Android version, screen, battery if available, free storage).
- **Heartbeat** every 30 s only while the app is visible. Closed/backgrounded app = offline on the portal after ~90 s.
- **Permission center:** camera, microphone, location, media, notifications. Requested only when you tap Allow. Real OS status is reported to your account on every change. Media supports Android 14 limited ("selected photos") access.
- **Media sync:** you tap Start; WorkManager uploads only what MediaStore exposes under your current permission, shows a foreground notification, and stops at once if you pause/stop, if the permission is revoked, or the server refuses.
- **Sessions:** requests appear for Approve/Deny. After approval you tap Start; an ongoing notification with End session shows until the session ends. Camera preview is local.
- **Settings:** Disconnect device, Log out, Delete account.

## Not built / limits (honest)
- **No live video/audio streaming to the admin yet** (WebRTC + signaling is a later step). Today sessions give consent, indicator and lifecycle only.
- Not compiled or run in the authoring environment (no Android SDK). Expect to fix small compile errors on first build.
- Upload uses a raw-body PUT to the Supabase signed upload URL; confirm it against your project (if rejected, switch to multipart form with a `file` field).
- Full-library media access is not requested beyond Android's own media permissions; Play Store may require a policy declaration for broad media access.
- Android tests (permission denial/revocation, sync, network loss) are not written yet.
