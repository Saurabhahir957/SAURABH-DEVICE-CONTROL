# SDC deployment and integration checklist

## Required order

1. Create a dedicated non-production Supabase project.
2. Apply SQL migrations in order: 001_initial_schema.sql through 005_companion_write_controls.sql.
3. Enable email/password authentication. Configure email confirmation and password-reset redirect URLs for the deployed website origin.
4. Keep the sdc-user-media Storage bucket private.
5. Deploy services/api on Node 20+ with SUPABASE_URL, SUPABASE_ANON_KEY, APP_BASE_URL, and PORT. Use only the public anon/publishable key; do not configure a service-role key.
6. Publish the repository root as a static HTTPS site. Enter the Supabase URL, public anon/publishable key, and API URL in the portal connection settings.
7. Promote the first administrator only through trusted Supabase SQL after confirming the exact account UUID: update public.profiles set role='admin' where id='<verified-user-uuid>';
8. Build the Android debug APK through GitHub Actions. Sign in with the same test account and pair it using a one-time code from the web portal.

## End-to-end smoke tests

- Create and confirm a test account; sign in on web and Android.
- Generate a pairing code; verify five-minute expiry and one-use behavior.
- Pair Android; confirm the device credential is stored in encrypted preferences.
- Confirm an unpaired client cannot attest permissions or approve sessions.
- Pair two devices to one test account and verify one device cannot approve a request addressed to the other.
- Select one image and one video manually in Android; verify private Storage objects and metadata.
- Delete uploaded media and verify both object and metadata are removed.
- Revoke the companion from the web portal; verify its credential stops working.
- Request camera/screen assistance; approve or reject only on the paired Android device.
- Verify Android's system permission/screen-capture prompt appears after approval.
- Verify in-app notification inbox and audit records.
- Verify non-admin accounts receive HTTP 403 from admin endpoints.
- Test email confirmation, password reset, account updates and sign-out.
- Test cross-account isolation with two separate test users.

## Known incomplete capabilities

Live camera/screen frame transport is not implemented. It requires a reviewed WebRTC signaling/relay design, short-lived session credentials, a persistent visible capture indicator, and a reliable end-session path. Push delivery requires an FCM project and server-side credentials. Neither feature should be described as live or deployed until implemented and tested.

## Secrets and safety

Never commit a service-role key, database password, JWT signing secret, FCM credential, or production .env. Do not put secrets in the browser connection dialog. Use test accounts and non-production data until all checks pass.
