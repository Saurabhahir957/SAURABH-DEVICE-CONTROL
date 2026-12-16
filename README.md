# SDC – Phase 1 (database + API)
1. Create a Supabase project; run `supabase/migrations/001_init.sql` in the SQL editor.
2. Make yourself owner (SQL editor, once, after registering): `insert into admin_roles(user_id, role) select id,'owner' from profiles where email='YOU@EMAIL';`
3. `cp .env.example server/.env`, fill real values, then `cd server && npm install && npm test && npm start`.
4. Deploy `server/` to Render (build `npm install`, start `npm start`), set the same env vars there.
Endpoints: /auth/*, /devices/*, /media/*, /sessions/*, /admin/* (Bearer token). Nothing starts a camera/mic session without the device owner's approval.


## Phase 2 – web (React + Vite)
`cd web && cp .env.example .env` (set VITE_API_URL to your API, VITE_CONTACT_EMAIL), then `npm install && npm run dev` (build: `npm run build`, host `dist/` on GitHub Pages; HashRouter needs no server rewrites).
Add your site origin to CORS_ORIGINS on the API. Portal = /#/app, admin = /#/admin (owner/admin role only; enforced server-side).
Status: server unit tests (16) pass in CI and the website builds in CI. API integration, RLS and UI tests are not written yet. Lists refresh by polling every 5–30 s.

## Phase 3 – Android
See `android/ANDROID_GUIDE.md`. Two builds from one codebase: **SDC Parent** and **SDC Child Guardian**. Both APKs are compiled by the `Android APK Build` workflow and published as GitHub releases (pre-releases for feature branches).

## Phase 4 – CI/CD and docs
Workflows in `.github/workflows` (CI and Android APK), `render.yaml`, and INSTALLATION / ADMIN_GUIDE / SECURITY / API_DOCUMENTATION / TEST_REPORT. Start with INSTALLATION.md.

## Strict parental controls
The child app can enforce parent rules: app blocking, daily limits, bedtime, per-app activity, installed apps, location, remote lock/ring and tamper alerts, with uninstall/reset protection when set up as device owner. It is always visible to the child (persistent notification + transparency screen) and declares `isMonitoringTool=child_monitoring`. Setup: `docs/STRICT_MODE_SETUP.md`. Requires migration `20261216120000_strict_guardian_controls.sql`.
