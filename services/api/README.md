# SDC API

## Local development

    cd services/api
    cp .env.example .env
    npm install
    npm run dev

Set SUPABASE_URL, SUPABASE_ANON_KEY, APP_BASE_URL, and PORT. The API uses the signed-in user's JWT for database operations; do not configure a service-role key.

Apply all five SQL migrations from supabase/migrations to a test Supabase project before exercising protected routes.

## Main route groups

- Authentication identity: GET /api/v1/me.
- Devices and pairing: /api/v1/devices, /api/v1/pairing-codes, /api/v1/pairing/claim.
- Device permission attestations: GET/PUT /api/v1/devices/:id/permissions.
- Assistance requests and on-device decisions: /api/v1/sessions, /api/v1/device/sessions.
- Private media: /api/v1/media, /api/v1/media/upload-url.
- Activity and in-app notifications: /api/v1/activity, /api/v1/notifications.
- Admin read views: /api/v1/admin/*.

See API.md for the route contract and setup details.

## Sensitive feature boundary

The Android app currently lets a user choose individual files through the Android document picker. It does not scan the gallery or upload in the background. Camera and screen-share requests are approval records plus Android system prompts only; live media transport is not implemented. Push notifications are not configured.

## Checks

    npm test
    npm run check


## Render deployment

The repository root contains a free-tier `render.yaml` blueprint. It deploys this Node API as `sdc-api` and the static portal as `sdc-portal`. Set `SUPABASE_URL` to the dedicated project URL, `SUPABASE_ANON_KEY` to its publishable key, and `APP_BASE_URL` to the exact static portal origin. Keep the API key in Render's private environment configuration; it is a publishable client key, not a service-role secret. The API validates the signed-in user's access token and uses caller-scoped RLS.
