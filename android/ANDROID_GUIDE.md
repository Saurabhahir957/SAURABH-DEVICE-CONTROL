# SDC Companion (Android)
**Stack:** Kotlin, Jetpack Compose, CameraX utilities, WebRTC, WorkManager, OkHttp, ML Kit QR scanner, EncryptedSharedPreferences. minSdk 26, targetSdk 34.

## Build
1. Open `android/` in Android Studio with JDK 17, or use the repository's GitHub Actions workflow.
2. Build both variants with Gradle 8.7:
   `gradle -p android assembleParentDebug assembleChildDebug -PsdcApiUrl=https://YOUR_API_HOST`
3. Parent and Child APKs are generated separately under `android/app/build/outputs/apk/`.

## Camera session flow
- Parent requests a camera session for an already-linked child's registered device.
- The child app displays the request and lets the child Accept or Decline.
- Accepting is followed by Android's normal camera runtime permission prompt. The child app reports the OS permission state to the API.
- The parent can start only after approval and a recorded camera permission grant.
- The camera is opened only inside the visible Child camera screen. It is never started from a background service.
- The Child screen has a prominent Stop button. Back, app backgrounding, session expiry, permission denial, family unlinking or either participant ending the session terminates the call.
- WebRTC sends camera video peer-to-peer. The API stores only short-lived SDP/ICE signalling metadata; it does not store video frames, recordings or audio.
- The Parent app displays the remote video only while the session is active.

## Manual verification
Follow [CAMERA_SESSION_TEST_PLAN.md](CAMERA_SESSION_TEST_PLAN.md) on two separate Android devices after deployment.

## Server and Supabase prerequisites
1. Apply `supabase/migrations/20261217130000_camera_session_signalling.sql` to the SDC Supabase project before deploying the API.
2. Configure `TURN_URLS` and `TURN_SHARED_SECRET` on the API host with a Coturn server configured for TURN REST authentication. The API issues session-bound, expiring credentials.
3. Without TURN configured, the client falls back to public STUN. That may work on some networks but is not reliable across carrier NATs/firewalls; do not treat STUN-only as production-ready.
4. Deploy the updated server API before installing these APKs. No production migration or deployment is performed by this branch.

## Privacy and scope
- Camera sharing is foreground-only, child-approved and visible on the child screen. The child can stop at any time.
- No microphone capture, background camera, silent capture, camera recording, photo-gallery reading or media upload is part of this feature.
- Existing family link, app blocking and location features remain separate from camera sessions.
