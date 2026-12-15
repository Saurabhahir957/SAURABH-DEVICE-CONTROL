# SDC Remote Configuration

SDC supports a small cloud-managed presentation layer so routine wording changes do not require a new Android APK.

## What can change without an APK update

- Dashboard notice shown in Parent and Child Android dashboards.
- Dashboard tagline shown in Parent and Child Android dashboards.
- Support message stored for future supported surfaces.

Changes appear the next time the Android dashboard loads its remote configuration. Current clients fetch configuration on dashboard entry; they do not yet poll continuously.

## Admin API

All routes require a valid SDC account token.

- `GET /app-config` returns the merged safe defaults and current public presentation configuration.
- `GET /admin/app-config` returns the stored configuration and update metadata. Requires an Admin/Owner role.
- `PUT /admin/app-config` saves the complete validated configuration. Requires an Admin/Owner role.

The web Admin console exposes these settings at `/admin/settings`.

## Security

- Configuration is stored in `public.app_remote_config`.
- RLS is enabled.
- `anon` and `authenticated` have no direct table privileges.
- Only the server's Supabase `service_role` can access the table.
- The API validates all values and rejects unknown fields.
- Feature availability is informational until the corresponding feature is implemented and verified in the installed client.
- Cloud configuration cannot enable camera, microphone, or screen mirroring.

## Changes that still require an APK

Any new Android permission, native Android capability, background/foreground service, sensor use, or native UI/logic change still requires a new APK. Cloud configuration never grants Android permissions or bypasses the device user's controls.

## Database migration

`supabase/migrations/20261215174645_app_remote_config.sql`

The migration is applied to the connected SDC Supabase project. When setting up another environment, apply this migration before deploying the server code.
