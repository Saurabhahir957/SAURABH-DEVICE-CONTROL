# SDC deployment and integration checklist

## Required order

1. Create a Supabase project.
2. Apply SQL migrations in this order: `001_initial_schema.sql`, `002_pairing_consent_sessions.sql`, `003_notifications.sql`, `004_device_credentials.sql`.
3. Enable email/password authentication. Configure email confirmation and password-reset redirect URLs for the deployed website origin.
4. Keep the `sdc-user-media` Storage bucket private.
5. Deploy `services/api` with Node 20+ and environment variables `SUPABASE_URL`, `SUPABASE_ANON_KEY`, `APP_BASE_URL`, and `PORT`. Use only the public anon/publishable key, never a service-role key.
6. Publish the repository root as a static HTTPS site. Enter Supabase URL, public anon/publishable key, and API URL in the portal's connection dialog.
7. Promote the first administrator only through trusted Supabase SQL after confirming the exact account UUID: `update public.profiles set role='admin' where id='<verified-user-uuid>';`
8. Build the Android debug APK through GitHub Actions. Sign in with the same test account, then pair it with a one-time code from the web portal.

## End-to-end smoke tests

- Create and confirm a test account; sign in on web and Android.
- Generate a pairing code; verify expiry and one-use behavior.
- Pair Android; confirm a device-bound credential is issued and stored encrypted.
- Confirm an unpaired client cannot approve requests or attest permission state.
- Select one file manually in Android; verify the private Storage object and metadata.
- Delete the file and verify the object is removed.
- Revoke the companion from the web portal; verify its device credential stops working.
- Request camera/screen assistance; approve or reject only on the paired Android device.
- Verify the Android system permission/screen-capture prompt appears after approval.
- Verify notification inbox and audit records.
- Verify non-admin accounts receive HTTP 403 from admin endpoints.
- Test email confirmation, password reset, and account updates with test accounts.
- Test cross-account isolation with two separate test users.

## Known incomplete capabilities

This build has visible on-device approval prompts but does not transmit live camera or screen frames. Actual live remote assistance needs a reviewed WebRTC signaling/relay design, short-lived session credentials, visible in-call indicator, and reliable end-session path. Push notifications require an FCM project and server credentials. Do not describe either feature as live or deployed until implemented and tested.

## Secrets and safety

Never commit a service-role key, database password, JWT signing secret, FCM credential, or production `.env`. Do not put secrets in the browser connection dialog. Use test accounts and non-production data until all checks pass.
