# SDC installation and setup

## Required services
- Supabase project for Auth, PostgreSQL and private Storage.
- Render API service using `render.yaml`.
- GitHub Pages or another HTTPS static host for the browser consent page.
- Android APK built by GitHub Actions.

## Admin account
1. Create/register the owner account using the existing Supabase Auth registration flow and verify the email.
2. Assign the owner role once in the Supabase SQL editor:
   `insert into public.admin_roles(user_id, role) select id, 'owner' from public.profiles where email = 'YOUR_ADMIN_EMAIL';`
3. Sign in from the SDC Admin Android app. The app verifies the role using the server; non-admin accounts are rejected.

## API deployment
1. Deploy the `server/` directory using the Render Blueprint.
2. Set `SUPABASE_URL`, `SUPABASE_ANON_KEY`, `SUPABASE_SERVICE_ROLE_KEY`, and `CORS_ORIGINS` as Render environment variables.
3. Set `CORS_ORIGINS` to the exact HTTPS origin hosting the browser consent page.
4. Keep `REQUIRE_PAIRING_APPROVAL=true`.
5. Confirm `https://YOUR_API_HOST/health` returns `{"ok":true}`.

Never paste the service-role key into chat, client-side code, Android resources, or GitHub.

## User consent link
After the browser UI is hosted over HTTPS, send users the same permanent route:
`https://YOUR_WEB_HOST/#/consent`

The link contains no personal information. Users do not install an app or create an account. They choose the maximum consent duration, then explicitly select the photos/videos and/or share one current-location fix. They can revoke at any time. The Android/browser system picker controls whether a Select all action is available.

## Android admin APK
1. Open Actions → Android APK Build.
2. Run the workflow on the branch containing the current code.
3. Download the `sdc-admin-debug` artifact and install the APK.
4. Build with the deployed HTTPS API URL using `-PsdcApiUrl=https://YOUR_API_HOST`.

This is a debug APK, not a Play Store release-signed build.

## Current limitations
Browser-only live camera/microphone streaming is not yet implemented. The existing request/approval API is not a substitute for a WebRTC stream. Do not enable or advertise camera/microphone remote viewing until the visible user approval, live-session signaling, stop/revoke behavior and real-device tests are complete.
