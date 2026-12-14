# SDC deployment and integration checklist

## Required order

1. Dedicated Supabase project is configured; migrations 001–006 are applied and RLS is enabled on all nine SDC public tables.
2. Private `sdc-user-media` Storage bucket is configured.
3. Render portal is live at `https://sdc-portal-nofs.onrender.com` and API at `https://sdc-api-nofs.onrender.com`; API startup is confirmed in Render logs.
4. API `APP_BASE_URL` is set to the exact portal origin. The web and Android clients prefill the deployed API URL.
5. In Supabase Authentication → URL Configuration, set Site URL to `https://sdc-portal-nofs.onrender.com` and add `https://sdc-portal-nofs.onrender.com/**` to Redirect URLs. Enable email/password authentication and choose the desired email-confirmation policy.
6. Promote an administrator only through trusted Supabase SQL after verifying the exact account UUID.
7. Build/install the Android debug APK and test sign-in and pairing using a test account.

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
