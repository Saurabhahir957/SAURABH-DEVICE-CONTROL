# SDC – Phase 1 (database + API)
1. Create a Supabase project; run `supabase/migrations/001_init.sql` in the SQL editor.
2. Make yourself owner (SQL editor, once, after registering): `insert into admin_roles(user_id, role) select id,'owner' from profiles where email='YOU@EMAIL';`
3. `cp .env.example server/.env`, fill real values, then `cd server && npm install && npm test && npm start`.
4. Deploy `server/` to Render (build `npm install`, start `npm start`), set the same env vars there.
Endpoints: /auth/*, /devices/*, /media/*, /sessions/*, /admin/* (Bearer token). Nothing starts a camera/mic session without the device owner's approval.


## Phase 2 – web (React + Vite)
`cd web && cp .env.example .env` (set VITE_API_URL to your API, VITE_CONTACT_EMAIL), then `npm install && npm run dev` (build: `npm run build`, host `dist/` on GitHub Pages; HashRouter needs no server rewrites).
Add your site origin to CORS_ORIGINS on the API. Portal = /#/app, admin = /#/admin (owner/admin role only; enforced server-side).
Status: server unit tests (5) pass. The web app has NOT been built or run yet (no network here); API/RLS/UI tests are not yet written. Lists refresh by polling every 5–30 s; Supabase Realtime push is not wired yet.

## Phase 3 – Android
See `android/ANDROID_GUIDE.md`. Status: Kotlin sources only brace-checked; NOT compiled (no Android SDK here). No Gradle wrapper included.

## Phase 4 – CI/CD and docs
Workflows in `.github/workflows` (CI, Android APK, Pages), `render.yaml`, and INSTALLATION / ADMIN_GUIDE / SECURITY / API_DOCUMENTATION / TEST_REPORT. Start with INSTALLATION.md.
