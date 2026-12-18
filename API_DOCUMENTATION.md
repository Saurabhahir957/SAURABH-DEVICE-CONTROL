# API documentation

Base URL: the deployed SDC API origin (for example, the Render service URL). All routes below are mounted at the paths shown. Unless noted as public or owner-install authenticated, routes require:

`Authorization: Bearer <Supabase access token>`

Authenticated routes verify the token with Supabase. JSON request bodies are validated by the API; the global JSON body limit is 100 KB.

## Health

| Method | Path | Authentication | Purpose |
|---|---|---|---|
| GET | `/health` | Public | Returns API health status. |

## Authentication

| Method | Path | Authentication | Purpose |
|---|---|---|---|
| POST | `/auth/register` | Public | Register with email/password. Password policy is checked; email verification may be required. |
| POST | `/auth/login` | Public | Sign in; returns access token, refresh token, and expiry. |
| POST | `/auth/refresh` | Public | Exchange a refresh token for a rotated session. Body: `{ "refresh_token": "..." }`. |
| POST | `/auth/logout` | Bearer access token | Validate the presented access token and request Supabase global sign-out. |
| POST | `/auth/reset-password` | Public | Request a password-reset email; response is generic to reduce account enumeration. |

## Profile and account

| Method | Path | Purpose |
|---|---|---|
| GET | `/me` | Read the signed-in user's profile, email-verification state, and role. |
| PATCH | `/me` | Update `display_name`. |
| DELETE | `/me` | Delete the account. Body must contain `{ "confirm": "DELETE" }`; strict-mode child accounts cannot self-delete. |
| GET | `/me/notifications` | List the user's notifications. |
| POST | `/me/notifications/:id/read` | Mark one of the user's notifications as read. |
| GET | `/me/security` | Read recent successful-login and activity records. |

## Devices

All device routes require a signed-in user. Device read/update operations are scoped to devices owned by that user.

| Method | Path | Purpose |
|---|---|---|
| POST | `/devices/pairing` | Create a short-lived device-pairing request. |
| POST | `/devices/pairing/claim` | Claim a pairing request using its one-time token. |
| GET | `/devices` | List the user's active devices. |
| GET | `/devices/:id` | Read one owned device and its reported permissions. |
| PATCH | `/devices/:id` | Rename an owned device. |
| POST | `/devices/:id/heartbeat` | Update device status/last-seen data; device must be approved. |
| POST | `/devices/:id/disconnect` | Revoke the device and end its active sessions/cancel its running sync jobs. |
| DELETE | `/devices/:id` | Remove/revoke the device and end its active sessions/cancel its running sync jobs. |
| PUT | `/devices/:id/permissions` | Report an OS permission status (`camera`, `microphone`, `location`, `media`, or `notifications`). |
| GET | `/devices/:id/permissions/history` | Read permission-change history for an owned device. |

## Child-device registration

| Method | Path | Purpose |
|---|---|---|
| POST | `/child-devices/register` | Register the signed-in child's device. An active family link is required. |

## Assistance and camera sessions

All session routes require a signed-in participant. Camera requests are limited to a linked parent and child device. The child/device owner must approve before the requester can start the session; the child's camera permission must also be reported as granted.

| Method | Path | Purpose |
|---|---|---|
| POST | `/sessions` | Parent requests a camera session. Body: `{ "device_id": "<UUID>", "kind": "camera" }`. |
| GET | `/sessions` | List sessions involving the signed-in user. |
| POST | `/sessions/:id/approve` | Device owner approves or denies. Body: `{ "approve": true }` or `false`. |
| POST | `/sessions/:id/start` | Requester starts an approved session after camera permission is granted. |
| POST | `/sessions/:id/end` | Either participant ends the session. |
| POST | `/sessions/:id/signals` | Exchange validated SDP/ICE signalling metadata during an active camera session. |
| GET | `/sessions/:id/signals?after=<ISO timestamp>` | Poll for signalling metadata addressed to the signed-in participant. |
| GET | `/sessions/:id/ice-config` | Get STUN configuration and, if TURN environment variables are configured, short-lived TURN credentials. |

The API handles signalling metadata, not camera frames. The client-side camera experience must remain visible and consent-based; Android camera permission is not bypassed. Sessions have bounded approval and active-session lifetimes. Apply the camera-signalling Supabase migration and configure TURN for reliable connectivity across mobile networks. Complete two-device testing before production use.

## Media sync

| Method | Path | Purpose |
|---|---|---|
| POST | `/media/authorize` | Authorize a media upload/sync operation for an owned device. |
| POST | `/media/:id/complete` | Complete an authorized media upload. |
| POST | `/media/jobs` | Create a media sync job. |
| PATCH | `/media/jobs/:id` | Update an owned media sync job. |
| GET | `/media` | List the signed-in user's media records. |
| GET | `/media/:id/url` | Obtain a short-lived signed URL for an accessible media item. |
| DELETE | `/media/:id` | Delete an owned media item. |

## Family links and screen-time sharing

| Method | Path | Purpose |
|---|---|---|
| POST | `/family/invites` | Parent creates a one-time, short-lived family invitation. |
| POST | `/family/accept` | A separate child account accepts the invitation. |
| GET | `/family/links` | List the user's parent-side and child-side links. |
| POST | `/family/links/:id/revoke` | End an active family link, subject to strict-mode rules. |
| GET | `/family/links/:id/devices` | Parent reads linked child devices, reported permissions, and screen-time consent state. |
| GET | `/family/links/:id/screen-time` | Parent reads recent daily screen-time totals. |
| GET | `/family/screen-time-consent?device_id=<UUID>` | Child reads their screen-time sharing consent for a device. |
| POST | `/family/screen-time-consent` | Child grants or denies daily aggregate screen-time sharing. |
| POST | `/family/screen-time` | Child submits a daily aggregate report when consent is granted. |
| POST | `/family/check-in` | Child sends a check-in message to linked parents. |
| GET | `/family/links/:id/check-ins` | Parent reads check-ins for a linked child. |

## Guardian controls

All guardian routes require a signed-in account. Parent routes additionally verify the active parent-child link; child routes verify ownership of the registered child device where applicable.

| Method | Path | Purpose |
|---|---|---|
| GET | `/guardian/links/:id/policy` | Parent reads a linked child's policy. |
| PUT | `/guardian/links/:id/policy` | Parent updates strict mode, daily limit, bedtime, blocked packages, and location setting. |
| GET | `/guardian/links/:id/overview` | Parent reads policy, usage, device state, tamper events, time requests, and commands. |
| POST | `/guardian/links/:id/commands` | Parent queues a supported `lock`, `ring`, or `sync_now` command. |
| POST | `/guardian/time-requests/:id/decide` | Parent approves or denies a child's extra-time request. |
| GET | `/guardian/my-policy?device_id=<UUID>&date=<YYYY-MM-DD>` | Child app reads effective policy, pending commands, and time requests. |
| POST | `/guardian/report` | Child app submits usage/protection status and permitted location data under strict mode. |
| POST | `/guardian/commands/:id/ack` | Child app acknowledges a pending command as done or failed. |
| POST | `/guardian/time-requests` | Child requests additional screen time. |
| POST | `/guardian/tamper` | Child app reports a protection-state change. |

Rate limits are layered: the global API limit is 180 requests per minute per IP; authentication is limited to 20 requests per 15 minutes; family and consent routes have their own 30- and 20-request per-15-minute limits. Guardian requests have a 90-request per-15-minute IP limit at the mount and a separate 90-request per-15-minute authenticated-account limit. Guardian reports are limited to 30 per account per 15 minutes and tamper reports to 12 per account per 15 minutes. Layered limits may both apply.

## Consent links and owner-install authentication

These endpoints are separate from the parent-child camera-session flow above. They use a one-time owner-install token rather than a Supabase Bearer token for owner operations.

| Method | Path | Authentication | Purpose |
|---|---|---|---|
| POST | `/consent/enroll` | Enrollment setup secret | Enroll an owner installation; requires server-side `SDC_ENROLLMENT_SECRET`. |
| POST | `/consent` | Owner-install token | Create a short-lived consent request for selected capabilities. |
| GET | `/consent/mine` | Owner-install token | List requests created by that owner installation. |
| GET | `/consent/mine/:id/media` | Owner-install token | List files shared under an active approved request and return short-lived URLs. |
| GET | `/consent/:token` | Public one-time token | Read a pending consent request. |
| POST | `/consent/:token/respond` | Public one-time token | Approve selected requested capabilities or deny the request. |
| POST | `/consent/:token/location` | Public one-time token | Share a one-time location only if that capability was approved. |
| POST | `/consent/:token/media/authorize` | Public one-time token | Authorize upload of a deliberately selected file when selected-media sharing was approved. |
| POST | `/consent/:token/media/:id/complete` | Public one-time token | Confirm completion of an authorized selected-file upload. |
| POST | `/consent/:id/revoke` | Owner-install token | Revoke a consent request. |

The web consent page is available at `/#/consent/:token`. The generic consent capability list includes camera/microphone capability labels, but this route set does not itself implement live camera or microphone streaming. Live camera sessions use the authenticated `/sessions` endpoints and the separate child-approval flow. Do not treat a generic consent record as proof that a live camera session is running.

## Administration

All `/admin/*` routes require a valid Supabase Bearer token and an `admin_roles` row with role `owner` or `admin`.

| Method | Path | Purpose |
|---|---|---|
| GET | `/admin/stats` | Read administrative aggregate stats and recent security events. |
| GET | `/admin/devices` | List devices and online state. |
| GET | `/admin/devices/:id` | Read device details, permissions, and sessions. |
| POST | `/admin/devices/:id/approve` | Approve a pending device. |
| GET | `/admin/users` | List user profiles. |
| GET | `/admin/security-events` | Read security events. |
| GET | `/admin/audit-logs` | Read activity audit logs. |

## Rate limits and deployment notes

Rate limits are layered: the global API limit is 180 requests per minute per IP; authentication is limited to 20 requests per 15 minutes; family and consent routes have their own 30- and 20-request per-15-minute limits. Guardian requests have a 90-request per-15-minute IP limit at the mount and a separate 90-request per-15-minute authenticated-account limit. Guardian reports are limited to 30 per account per 15 minutes and tamper reports to 12 per account per 15 minutes. Layered limits may both apply.

Required environment variables and Supabase migrations are documented in `server/.env.example`, the migration directory, and the deployment guides. Never expose the Supabase service-role key or owner-install/enrollment secrets to the web client.
