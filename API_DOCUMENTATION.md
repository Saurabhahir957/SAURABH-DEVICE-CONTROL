# API overview

Base URL: your deployed API (for example, Render). Authenticated routes require `Authorization: Bearer <access_token>`.

## Authentication

| Method | Path | Notes |
|---|---|---|
| POST | `/auth/register` | Email and password; registration enforces the password policy. |
| POST | `/auth/login` | Returns access token, refresh token, and expiry. |
| POST | `/auth/refresh` | Body: `{ "refresh_token": "..." }`; rotates the session tokens. |
| POST | `/auth/logout` | Requires a valid Bearer access token; globally revokes the user's Supabase sessions. |
| POST | `/auth/reset-password` | Generic success response to avoid account enumeration. |

## Profile, devices, media, and assistance

| Area | Paths |
|---|---|
| Profile | `GET/PATCH/DELETE /me`; `GET /me/notifications`; `POST /me/notifications/:id/read`; `GET /me/security` |
| Devices | `POST /devices/pairing`; `POST /devices/pairing/claim`; `GET /devices`; `GET/PATCH/DELETE /devices/:id`; heartbeat and permission reporting/history |
| Child devices | `POST /child-devices/register` (requires an active family link) |
| Media | `POST /media/jobs`; `PATCH /media/jobs/:id`; authorize, complete, list, signed URL, and delete endpoints |
| Assistance sessions | `POST /sessions` requests a camera session for a linked child device; participants can list, approve/deny, start, or end a session. |

Camera signalling endpoints (active camera sessions only):
- `POST /sessions/:id/signals` — send validated SDP/ICE signalling metadata to the other participant.
- `GET /sessions/:id/signals?after=<ISO timestamp>` — receive new signalling metadata.
- `GET /sessions/:id/ice-config` — retrieve STUN and, when configured, short-lived TURN credentials.

The API stores signalling metadata only; camera frames are peer-to-peer and are not stored by the API.

## Family

| Method | Path | Role |
|---|---|---|
| POST | `/family/invites` | Parent creates a one-time invitation. |
| POST | `/family/accept` | Child accepts an invitation. |
| GET | `/family/links` | Linked parent/child accounts. |
| POST | `/family/links/:id/revoke` | Either participant, subject to strict-mode rules. |
| GET | `/family/links/:id/devices` | Parent views linked child devices. |
| Other | `/family/*` | Screen-time and check-in routes; see `server/src/routes/family.js`. |

## Guardian (parental controls)

All guardian routes require authentication and an active family relationship where applicable.

| Method | Path | Role |
|---|---|---|
| GET / PUT | `/guardian/links/:id/policy` | Parent reads or updates policy. |
| GET | `/guardian/links/:id/overview` | Parent views policy, reports, device state, and requests. |
| POST | `/guardian/links/:id/commands` | Parent queues `lock`, `ring`, or `sync_now`. |
| POST | `/guardian/time-requests/:id/decide` | Parent approves or denies extra-time request. |
| GET | `/guardian/my-policy` | Child app retrieves effective policy and pending commands. |
| POST | `/guardian/report` | Child app submits usage/protection report and permitted location data. |
| POST | `/guardian/commands/:id/ack` | Child app acknowledges a command. |
| POST | `/guardian/time-requests` | Child submits an extra-time request. |
| POST | `/guardian/tamper` | Child app reports a protection-state change. |

## Consent links

- `POST /consent` — create a one-time consent request.
- `GET /consent/mine` — list requests created by the authenticated user.
- `POST /consent/:id/revoke` — revoke a request.
- Public response and optional sharing flow: web route `/#/consent/:token`.

## Administration

`/admin/*` requires an `admin_roles` row with role `owner` or `admin`.

## Health

`GET /health` returns `{ "ok": true, "service": "sdc-consent-api" }`.
