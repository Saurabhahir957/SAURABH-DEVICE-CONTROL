# SDC Admin (Android)

**Role:** Private administrator client. The launcher opens the admin console, not the user consent page.

## Security
- Login uses the SDC API and checks the server-side `admin_roles` table.
- Non-admin accounts are rejected.
- Tokens are stored in Android Keystore-backed encrypted preferences.
- The APK requests Internet permission only; it does not request camera, microphone, location or media-library permissions.
- User-shared media is opened only through short-lived signed URLs and only while the user's browser consent is active.
- The admin may revoke browser consent. The user can also revoke from the browser page.

## Current screens
- Overview metrics.
- Registered devices and device details.
- Browser consent sessions, permission summary, selected media and revoke action.
- Existing assistance-session status and end action.
- Users, security events and activity logs.

## Build
Use JDK 17, Android SDK 34 and Gradle 8.7:
`gradle -p android --no-daemon assembleDebug -PsdcApiUrl=https://YOUR_API_HOST`

GitHub Actions builds the debug APK and uploads artifact `sdc-admin-debug`.

## Not production complete
Browser-only live camera/microphone WebRTC streaming, its request/approval lifecycle, complete API integration tests, real-device testing and release signing remain outstanding. Do not describe the APK as production-ready until those are complete.
