# SAURABH DEVICE CONTROL (SDC)

SDC is being built as a consent-first system with a browser-based user consent page and a private Android admin app.

## Intended user flow
- Send the user the permanent HTTPS route: `/#/consent`. The URL itself contains no user name, email, device ID or access token.
- The user opens the page without creating an account or installing an app.
- The user chooses a maximum consent window: 10, 30, 50 or 120 minutes.
- The user may share selected photos/videos using the browser's system picker, and may share one current-location fix.
- The user can revoke consent. The API rejects requests after revocation or expiry.
- The browser session token is tab-scoped and is never placed in the URL.

The browser picker is controlled by Android/browser. It may offer a Select all action; otherwise the user selects the specific items. A web page cannot silently enumerate or force-select the whole gallery.

## Private Android admin app
The Android launcher is now the SDC Admin console. It:
- Verifies the signed-in account has an owner/admin role on the server.
- Shows overview metrics, registered devices, browser consent sessions, session status, users, security events and audit logs.
- Shows only media explicitly uploaded by the user, through short-lived signed URLs.
- Can revoke a browser consent session.
- Requests camera/microphone assistance only through the existing approval API; the device owner must approve before a session can start.

The admin APK requests Internet permission only. It does not request the admin's camera, microphone, location or gallery permissions.

## Backend and data
- Node 20 + Express API in `server/`.
- Supabase Auth and PostgreSQL; server-only service-role access.
- All public tables have RLS enabled. Browser consent/media rows have no anon/authenticated policies; they are accessed through token-checked server routes.
- Private Storage bucket `media`; browser uploads are MIME-allowlisted, size-limited and signature-checked.
- Browser consent tokens are random, hashed at rest, and time-limited.
- Admin-only endpoints verify the server-side `admin_roles` table.

## Current implementation status
Implemented in the open branch `build/admin-android-app`:
- Android admin UI and API methods.
- Browser consent enrollment, duration, permission metadata, selected-media upload and revoke API.
- Browser consent page and one-time location share.
- Admin browser-consent/media views.
- Web admin routes removed; admin UI is in the Android app.

Not yet complete or production-verified:
- Live WebRTC camera/microphone streaming for browser-only users.
- Browser session request/approve/start/end lifecycle.
- Full integration tests for consent enrollment, upload, expiry, revoke and admin media access.
- Real-device testing across Android browser versions.
- Production deployment and HTTPS/CORS configuration on the previously used Render workspace.
- Release signing, security review and legal/privacy review.

Do not describe SDC as production-ready until these remaining items are implemented and verified.

## Build
- API: `cd server && npm install && npm test && npm start`
- Browser UI: `cd web && npm install && npm run build`
- Admin APK: GitHub Actions → Android APK Build → download artifact `sdc-admin-debug`.
- Set the HTTPS API URL using `-PsdcApiUrl=https://YOUR_API_HOST` at build time. Never put the Supabase service-role key in either client.
