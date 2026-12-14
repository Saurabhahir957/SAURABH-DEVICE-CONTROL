# SAURABH DEVICE CONTROL (SDC)

A consent-based device management and remote-assistance project.

## Implemented in the repository

- Public no-login information homepage plus a separate passwordless email-OTP user portal; private admin panel remains role-protected.
- Owner dashboard for devices, sessions, individually authorized media, activity and in-app notifications.
- Admin read dashboard with server-side role checks for accounts, devices, sessions and aggregate activity.
- Express API that validates Supabase access tokens and uses caller-scoped Row Level Security.
- One-time, 10-digit, five-minute pairing codes with per-IP claim throttling and device-bound credentials stored as hashes on the server and encrypted preferences on Android.
- Explicit per-device permission attestations; sensitive writes are checked against the paired-device credential in database functions.
- Individually selected image/video upload to a private Supabase Storage bucket, with explicit consent and owner deletion.
- Visible Android approval/rejection prompts for camera and screen-share requests.
- Android companion account sign-in, pairing, encrypted local credential storage and GitHub Actions APK workflow.
- Database migrations 001 through 006 for tenant isolation, private storage, pairing, sessions, notifications, device credentials and write-policy hardening.
- GitHub Actions static validation and security-contract tests pass.
- Android debug APK compilation and packaging pass in GitHub Actions.

## Supabase backend

The dedicated Supabase project is created and configured. Migrations 001–006 are applied; RLS is enabled on all SDC tables. See [Supabase project setup](supabase/PROJECT_SETUP.md).

## Not yet complete or verified

- Live camera/screen transport: approval prompts exist, but WebRTC media transport and TURN configuration are not implemented.
- Push notifications: in-app notifications exist; Firebase Cloud Messaging is not connected.
- Render deployment is live: portal at `https://sdc-portal-nofs.onrender.com` and API at `https://sdc-api-nofs.onrender.com`; API startup is confirmed in Render logs. Public `/health` verification and browser sign-in still need external end-to-end confirmation.
- APK installation, real account pairing and media upload on a physical Android device still need end-to-end testing.

## Security principles

1. No stealth collection, hidden recording, or background surveillance.
2. No bypassing Android or browser permissions.
3. Sensitive actions require visible on-device approval and system permission.
4. Device owners can revoke paired credentials and delete their uploaded media.
5. Private media remains in a private bucket.
6. No service-role keys, passwords, or production secrets in source control.

## Setup

- Public homepage: `index.html`; passwordless owner portal: `portal.html`; admin: `admin.html`; shared assets: `styles.css`, `app.js`.
- API: `services/api/README.md` and `services/api/API.md`.
- Database: the dedicated Supabase project has migrations 001–005 applied.
- Android: see `apps/android/README.md`.
- Deployment checklist: `docs/DEPLOYMENT_AND_TESTING.md`.

Do not call this production-ready until migrations, RLS, auth, storage, API, Android installation and cross-account tests have passed against real services.
