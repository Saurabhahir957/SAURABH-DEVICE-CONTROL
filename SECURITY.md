# Security

## Implemented controls

- Helmet security headers and an explicit CORS origin allow-list.
- JSON request-size limits, Zod request validation, a global API rate limit, and tighter limits on authentication, family, consent, and guardian routes.
- Password policy checks during registration.
- Bearer access tokens are verified with Supabase on authenticated routes; admin routes also check the server-side `admin_roles` table.
- Database access from the API uses the server-side service role; row-level policies must remain enabled and clients must not receive the service-role key.
- Private media storage, short-lived signed URLs, upload type/size checks, single-use hashed pairing tokens, audit/security events, and consent-gated session lifecycle.
- Logout validates the presented access token and uses the Supabase Admin global sign-out operation to revoke the account's refresh sessions. The browser also clears its local tokens even if the API cannot be reached.
- Android credentials are stored using encrypted storage and app traffic is HTTPS-only in configured production builds.

## Camera-session safeguards on the feature branch

- A camera request is scoped to an active parent-child family link.
- The child must explicitly accept, and Android camera runtime permission must be granted before the parent can start.
- Camera capture is started only from the visible child camera screen. The child sees a local preview and Stop control.
- Leaving the foreground or ending the session stops capture. No microphone track, background camera service, camera recording, or video upload is implemented.
- The API transports short-lived SDP/ICE signalling metadata only. It does not transport or store camera frames.

This feature branch requires the camera-signalling Supabase migration and a configured TURN service for reliable connectivity across mobile networks. Two-device live testing remains required before production use.

## Product transparency

The Child Guardian service shows a persistent notification while running. It does not read messages, keystrokes, or screen contents. Usage summaries, installed-app inventory, and location are sent only under the configured strict guardian policy and the corresponding Android access/permission settings. Android permission prompts are not bypassed.

## Not implemented / still required

- Malware scanning of uploads.
- MFA and account-level login lockout beyond rate limiting.
- Dependency auditing (for example, `npm audit`) and a formal penetration test.
- Legal review of Privacy/Terms and Play Store policy review for parental-control and media features.
- Live Supabase integration tests and complete UI end-to-end tests.
- Production migration, TURN deployment/configuration, and two-device verification for the camera feature.

Report security vulnerabilities privately to the project owner. Do not publish exploit details or personal data.
