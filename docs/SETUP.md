# SDC setup

## Current status
The repository currently contains the responsive static dashboard foundation. It does not yet authenticate users, connect to a database, enumerate devices, sync media, or establish camera sessions. Those features must not be represented as working until their integrations and tests are complete.

## Preview
Open `index.html` in a browser, or serve the repository with any static HTTP server. The dashboard is intentionally static in this first milestone.

## Supabase setup (next milestone)
1. Create a Supabase project.
2. Apply SQL migrations from `supabase/migrations` in order.
3. Enable email authentication and configure allowed redirect URLs.
4. Create private storage buckets; never make user media public.
5. Configure environment variables in the hosting provider.
6. Keep the service-role key server-side only.

## Planned implementation sequence
1. Database schema, RLS, auth and API.
2. User portal and owner role enforcement.
3. Android companion registration and pairing.
4. User-controlled, permission-scoped media synchronization.
5. Explicitly approved WebRTC assistance sessions.
6. Automated tests, security review and deployment.

## Configuration
Copy `.env.example` to a local `.env` only when the corresponding app framework is added. Never commit real credentials or signing keys.
