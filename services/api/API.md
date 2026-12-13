# SDC API contract

All routes except GET /health require a Supabase access token in Authorization: Bearer <token>.

## Configuration

Set SUPABASE_URL, SUPABASE_ANON_KEY, APP_BASE_URL, and PORT in the API host's environment settings. The API deliberately uses the caller's JWT so Row Level Security remains active. Never put a service-role key in the browser or Android app.

## Routes

| Method | Route | Purpose |
|---|---|---|
| GET | /health | Liveness check |
| GET | /api/v1/me | Current authenticated account |
| GET / POST | /api/v1/devices | List/register devices |
| POST | /api/v1/pairing-codes | Create one-use, five-minute pairing code |
| POST | /api/v1/pairing/claim | Claim code from a signed-in companion |
| POST | /api/v1/devices/:id/revoke | Revoke a paired companion credential |
| GET / PUT | /api/v1/devices/:id/permissions | Read or attest permission state |
| GET / POST | /api/v1/sessions | List or request assistance |
| GET | /api/v1/device/sessions | Paired-device pending request inbox |
| POST | /api/v1/sessions/:id/decision | Paired-device approve/reject |
| POST | /api/v1/sessions/:id/end | Owner ends an assistance request |
| GET | /api/v1/media | List authorized media metadata |
| POST | /api/v1/media/upload-url | Create signed private upload authorization |
| DELETE | /api/v1/media/:id | Delete private media object and metadata |
| GET | /api/v1/activity | Read owner audit history |
| GET | /api/v1/notifications | Read in-app notification inbox |
| POST | /api/v1/notifications/:id/read | Mark notification as read |
| GET | /api/v1/admin/overview | Admin-only counts and recent activity |
| GET | /api/v1/admin/users | Admin-only account list |
| GET | /api/v1/admin/devices | Admin-only device list |
| GET | /api/v1/admin/sessions | Admin-only session list |

## Database setup

Apply migrations in order: 001_initial_schema.sql, 002_pairing_consent_sessions.sql, 003_notifications.sql, 004_device_credentials.sql, and 005_companion_write_controls.sql.

Use a non-production Supabase project first. Promote the first administrator only through a trusted operator action after verifying the exact account UUID. Never accept an admin role from public signup metadata.

## Consent and transport limits

- Pairing codes are one-use, expire after five minutes, and are stored as hashes.
- Device permission updates and session decisions require a valid paired-device credential and are bound to that exact device in database functions.
- Media upload requires explicit confirmation and a recorded media permission. The Android companion uses Android's document picker to select individual files; it does not silently scan the gallery.
- The Supabase Storage bucket is private. Signed upload tokens are short-lived but cannot be individually revoked after issuance.
- Camera and screen-share requests currently implement visible approval and Android system prompts only. They do not transmit live camera or screen frames. WebRTC signaling/relay and a visible in-call end control remain future work.
- In-app notifications are implemented. FCM push delivery is not configured.
- No stealth collection, hidden recording, permission bypass, or covert monitoring is supported.
