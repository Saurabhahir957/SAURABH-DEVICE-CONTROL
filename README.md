# SAURABH DEVICE CONTROL (SDC)

A consent-based device management and remote assistance platform.

## Current implementation

- Responsive web dashboard foundation.
- Authenticated Express API using Supabase JWTs and caller-scoped Row Level Security.
- Device registration and one-time, five-minute pairing codes.
- Device permission-state records for camera, microphone, location, media and notifications.
- Assistance request lifecycle: request, approve/reject, end.
- Private media upload authorization with explicit consent and short-lived upload tokens; owner media deletion.
- Owner-scoped activity/audit history and server-checked admin overview endpoint.
- Supabase migrations for tenant integrity, private storage, pairing, device credentials, notifications and consent policies.
- Android account sign-in, one-time pairing, encrypted device credentials, selected-file upload, approval inbox and CI build workflow.

## Security principles

1. No stealth collection, recording, or monitoring.
2. No bypassing OS/browser permissions.
3. Users can see, pause, and revoke access.
4. Admin authorization is enforced server-side.
5. Private media remains in private storage and is served with short-lived authorization.
6. No secrets are committed to this repository.

## Setup

- Web foundation: `index.html`, `styles.css`, `app.js`.
- API setup and route contract: `services/api/README.md` and `services/api/API.md`.
- Database: apply migrations `001` through `004` in a test Supabase project first.
- Android: see `apps/android/README.md`.
- Never commit `.env` files or expose service-role credentials.

## Not yet production-complete

The authenticated portal, account recovery entry point, admin read views, pairing, selected-file upload, device revocation and on-device approval prompts are implemented in code. Live camera/screen frame transport (WebRTC), push notifications, real Supabase deployment, APK verification on a physical device, and full end-to-end tests remain outstanding. See `docs/DEPLOYMENT_AND_TESTING.md`.

Features are not considered complete until implemented and verified against real services and devices.
