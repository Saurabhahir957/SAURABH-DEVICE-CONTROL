# SDC Supabase project

Dedicated Supabase project for SAURABH DEVICE CONTROL.

- Project: `SAURABH-DEVICE-CONTROL`
- Project ref: `ulijbhqzcmlhamxzpzwo`
- Region: `ap-south-1` (Mumbai)
- Project URL: `https://ulijbhqzcmlhamxzpzwo.supabase.co`

## Database status

Migrations 001–006 from this repository have been applied in order and verified in the project migration history:

1. `001_initial_schema`
2. `002_pairing_consent_sessions`
3. `003_notifications`
4. `004_device_credentials`
5. `005_companion_write_controls`
6. `006_harden_function_execute_grants`

All nine SDC public tables have row-level security enabled. The `sdc-user-media` Storage bucket exists and is private (50 MiB per-file limit). Migration 006 revokes direct access to trigger-only helpers, explicitly blocks anonymous execution of sensitive RPCs, and pins trigger function search paths. Authenticated RPC access remains limited to signed-in callers and is required by the API/RLS flows.

## Runtime configuration

Use the Supabase project URL above and the project's **publishable** API key (or legacy anon key) for browser and Android client configuration. These are public client credentials and must always be paired with RLS and the app's authorization checks.

API hosting environment:

- `SUPABASE_URL`: project URL above
- `SUPABASE_ANON_KEY`: the project's publishable key or legacy anon key
- `APP_BASE_URL`: exact deployed SDC web origin(s), comma-separated if needed
- `PORT`: supplied by the API host

Never put a Supabase service-role/secret key in the website, Android APK, Git repository, or client-side environment. The API is designed to use the signed-in caller's JWT and RLS rather than a service-role key.

## Remaining deployment work

- Render API is deployed at `https://sdc-api-nofs.onrender.com`; startup was confirmed in Render logs.
- Render portal is deployed at `https://sdc-portal-nofs.onrender.com`.
- `APP_BASE_URL` is set on the API to the exact portal origin. The web portal and Android companion now prefill the deployed API URL.
- Configure Supabase Auth email confirmation and add `https://sdc-portal-nofs.onrender.com/**` to the allowed redirect URLs; set the Site URL to `https://sdc-portal-nofs.onrender.com`.
- Run real sign-up/sign-in, pairing, session approval/rejection, private upload/delete and cross-account isolation tests.
- Live camera/screen streaming is not implemented. Any future live assistance must remain visibly active, explicitly approved on-device, permission-gated and easy to stop.


## Hosting blueprint

A free-tier Render blueprint is committed at the repository root as `render.yaml`. It defines a Node API service and a static portal. Deploy it from Render after connecting this GitHub repository. The API's `SUPABASE_ANON_KEY` must be set in Render's private environment settings using the Supabase project's publishable key. Never use a service-role key. The current Render URLs are `https://sdc-portal-nofs.onrender.com` (portal) and `https://sdc-api-nofs.onrender.com` (API). These values are already set in the running service and client defaults. The web and Android clients already have the Supabase URL and publishable key prefilled.
