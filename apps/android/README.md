# SDC Companion (Android)

The Android companion currently supports:

- Supabase email/password sign-in and account creation.
- One-time pairing with a five-minute code from the authenticated web portal.
- Encrypted local storage for the companion credential and session tokens.
- Individual image/video selection through Android's system document picker.
- Upload of the selected file to the owner's private Supabase Storage bucket after explicit consent.
- Visible approval/rejection prompts for assistance requests.
- Android system camera and screen-capture permission prompts after approval.
- In-app notification inbox and permission status reporting.

## Build

The GitHub Actions Android build completed successfully on 13 December 2026. The workflow produced a debug APK artifact. This verifies compilation and packaging in CI, not installation or end-to-end operation on a physical phone.

Use Android Studio with JDK 17 and Android SDK 35, or download the latest debug artifact from the repository's Actions page.

## Consent and limitations

- Media is selected by the user through Android's document picker. There is no silent gallery scan or background upload.
- Camera and screen-share requests require a visible on-device approval and Android system prompt.
- Live camera/screen transmission is not implemented yet. The current build only records approval and obtains OS permission; it does not transmit frames.
- Push notifications through Firebase Cloud Messaging are not configured.
- Permissions can be revoked at any time in Android Settings. Companion access can also be revoked from the web portal.
