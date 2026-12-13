# SDC API

Base URL: the deployed API origin. All routes except `GET /health` require a Supabase access token in `Authorization: Bearer <token>`.

## Configuration

Set `SUPABASE_URL`, `SUPABASE_ANON_KEY`, `APP_BASE_URL`, and `PORT` in the API host's secret/environment settings. Do not commit credentials. The API deliberately uses the caller's JWT so database Row Level Security remains active; it does not use a service-role key.

## Routes

| Method | Route | Purpose |
|---|---|---|
| GET | `/health` | Liveness check |
| GET | `/api/v1/me` | Current authenticated account |
| GET / POST | `/api/v1/devices` | List/register the current user's devices |
| POST | `/api/v1/pairing-codes` | Create a one-use, five-minute pairing code |
| POST | `/api/v1/pairing/claim` | Claim code while signed into the same owner account |
| GET | `/api/v1/devices/:id/permissions` | Read recorded OS permission state |
| PUT | `/api/v1/devices/:id/permissions` | Record permission state and purpose |
| GET / POST | `/api/v1/sessions` | List/request assistance sessions |
| POST | `/api/v1/sessions/:id/decision` | Approve/reject a pending request |
| POST | `/api/v1/sessions/:id/end` | End an assistance request |
| GET | `/api/v1/media` | List the user's registered media |
| POST | `/api/v1/media/upload-url` | Create short-lived private upload authorization |
| DELETE | `/api/v1/media/:id` | Delete the user's private media object and record |
| GET | `/api/v1/activity` | Read the user's audit history |
| GET | `/api/v1/notifications` | Read the account notification inbox |\n| POST | `/api/v1/notifications/:id/read` | Mark an owned notification as read |\n| POST | `/api/v1/devices/:id/revoke` | Revoke a paired companion credential |\n| GET | `/api/v1/device/sessions` | Paired-device-only pending request inbox |\n| GET | `/api/v1/admin/users` | Admin-only account list |\n| GET | `/api/v1/admin/devices` | Admin-only device list |\n| GET | `/api/v1/admin/sessions` | Admin-only session list |\n| GET | `/api/v1/admin/overview` | Admin-only aggregate and recent activity |

## Pairing

1. Owner signs in and requests a pairing code.
2. Code is shown once, expires after five minutes, and only its SHA-256 hash is stored.
3. Companion app signs into the same account and submits the code with its device details.
4. A database function atomically consumes the code; a code cannot be reused.

## Sensitive features

- Camera, microphone and screen-share endpoints only manage approval records. They do **not** create a live stream or remote recording.
- Media upload requires a recorded `granted` or `limited` media permission and an explicit `consent_confirmed: true` request. Supabase signed upload tokens are valid for up to two hours and cannot be individually revoked; issue one per explicitly selected file and delete the object if needed.
- The Android OS permission prompt remains authoritative. The API cannot grant Android permissions.
- There is no background collection, hidden recording, permission bypass, or covert monitoring.

## Apply migrations

Apply `001_initial_schema.sql`, `002_pairing_consent_sessions.sql`, `003_notifications.sql`, and `004_device_credentials.sql` to a new Supabase project. Review and test the SQL in a non-production project first. Promote an administrator only through a trusted database/operator procedure, never through public signup metadata.

## Current limitations

The companion app implements account sign-in, one-time pairing, individually selected file upload, and device-bound approval prompts. Live camera/screen media transport (WebRTC/signaling), push notifications, account deletion, and production deployment are not implemented. Do not expose this API as production-ready until migrations, auth, RLS, storage and Android flows have been integration-tested.
