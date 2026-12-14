# SDC owner app setup and deployment

## Current implementation

- The Android app is the owner console. It no longer requests camera, microphone, location, or media permissions.
- First launch uses a one-time server enrollment code, not an email account. The server exchanges it for a random installation token; Android stores that token in encrypted preferences.
- The owner console creates expiring, one-use consent links and can revoke open or approved requests.
- The recipient opens the link in a browser and approves only selected capabilities or declines.
- Approval is only a consent record. It does not activate a camera, microphone, location feed, or file transfer. Each feature must be implemented as a separate visible, user-started browser action with browser permission. Files must be individually selected by the recipient.

## Backend environment

Copy `server/.env.example` into the deployment environment (do not commit a real `.env` file).

Required values:
- `SUPABASE_URL`, `SUPABASE_ANON_KEY`, and `SUPABASE_SERVICE_ROLE_KEY` for the dedicated SDC Supabase project. The service-role key must stay server-side.
- `SDC_ENROLLMENT_SECRET`: at least 32 random characters. Keep it private and do not put it in the APK, website, GitHub, or this repository.
- `CORS_ORIGINS`: the exact deployed website origin.
- `PUBLIC_WEB_URL`: the deployed website base URL.

Generate a strong setup code locally with a password manager or a cryptographically secure random generator. Enter it once on the Android owner's first launch. Anyone who knows this setup code can enroll an owner installation, so rotate it after the owner's phone is enrolled and only re-enable enrollment when intentionally provisioning another owner installation.

## Database migration

Apply `supabase/migrations/002_consent_requests.sql` only to the dedicated SDC database, after the base schema migration. Do not apply it to another project. The consent and owner-installation tables have RLS enabled and no client policies; server access uses the server-only service role.

## Android build properties

Pass the deployed URLs as Gradle properties:
- `-PsdcApiUrl=https://YOUR-SDC-API-HOST`
- `-PsdcWebUrl=https://YOUR-SDC-WEBSITE-HOST`

The repository currently uses placeholder defaults so CI can compile. A usable APK must be built with the real deployment URLs.

## Deployment blockers to clear

- Create or select a dedicated SDC Supabase project and apply the schema migrations. The currently connected Supabase account did not expose a project named SDC during the latest check; do not use an unrelated project.
- Deploy `server/` as a Node 20 web service and set the environment variables above.
- Enable GitHub Pages for this repository (or choose another static host). The website build succeeded, but the Pages deployment failed because GitHub Pages is not enabled for the repository.
- Rebuild the APK with the real API and website URLs, then verify enrollment and the full consent flow against the deployed backend.

A browser consent link cannot grant persistent Android-level access. No hidden/background access or permission bypass is supported.
