# SDC test report

## Verified in GitHub Actions
- Server unit tests and web production build passed on the current development branch before the latest signature-check changes.
- Android admin APK build passed on the earlier admin-app revision; a new build is running for the latest browser-consent admin screens.
- Server test coverage includes pairing token/hash behavior, online status, MIME allowlist, safe file names, password policy and photo/video signature matching.

## Verified in Supabase
- Browser consent and browser media tables created.
- RLS enabled on both tables.
- No anon/authenticated table policies; server uses the service role only after validating the browser consent token or admin role.
- Migration `browser_consent_media` recorded.
- Security advisor reports RLS-enabled/no-policy informational notices for admin_roles and the two server-only browser tables. This is intentional: client roles cannot query these tables directly.

## Not yet verified
- Live deployment and API health check.
- End-to-end browser consent enrollment, upload, expiry and revoke against the deployed API.
- Admin app login and browser-media preview on a physical Android device.
- Browser-only live camera/microphone streaming.
- Browser session signaling, WebRTC, session stop/revoke behavior.
- RLS cross-user integration tests, upload abuse tests, malware scanning, penetration testing, privacy/legal review and Play Store policy review.

## Acceptance rule
A feature is complete only after its actual UI action, API behavior, permission enforcement, expiry/revoke path and error handling pass tests. A green build alone does not prove production readiness.
