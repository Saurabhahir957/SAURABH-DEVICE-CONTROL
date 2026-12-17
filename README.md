# SAURABH DEVICE CONTROL (SDC)

Permission-first device and family safety platform.

## Product surfaces

1. **Portal + Companion (own devices)** — register, pair your Android phone, review device-reported permissions, and optionally sync files you deliberately select. Assistance sessions require the device owner's approval.
2. **Parent / Child Guardian (family)** — a parent invites a child account; the child accepts the link. A parent can configure app blocks, daily limits, bedtime, location sharing, and supported lock/ring commands. The Child Guardian app displays a persistent notification while its guardian service runs.

Camera assistance on the current feature branch uses a separate consent flow: the child must accept the request, grant Android camera permission, and keep the camera screen visible in the foreground. The child has a Stop control. There is no background camera capture, microphone capture, or recording.

## Quick start

### 1. Database
Create a Supabase project and apply migrations in order from `supabase/migrations/`.

After registering, grant your own account the owner role in the SQL editor:

```sql
insert into admin_roles(user_id, role)
select id, 'owner' from profiles where email = 'YOU@EMAIL';
```

### 2. API
```bash
cp server/.env.example server/.env
# Fill SUPABASE_URL, SUPABASE_ANON_KEY, SUPABASE_SERVICE_ROLE_KEY and CORS_ORIGINS.
cd server
npm install
npm test
npm start
```

Deploy the `server/` directory using `render.yaml` and set the same environment variables in the host. The health endpoint is `GET /health`.

### 3. Web portal
```bash
cd web
cp .env.example .env
# Set VITE_API_URL and VITE_CONTACT_EMAIL.
npm install
npm run dev
```

Build with `npm run build`; the output is `web/dist/`. The app uses HashRouter, so the main routes include `/#/login`, `/#/register`, `/#/app`, `/#/admin`, `/#/consent/:token`, and `/#/guardian`. Add the deployed site origin to the API's `CORS_ORIGINS`.

### 4. Android
See `android/ANDROID_GUIDE.md`. Build flavors are `parent` and `child`. The Child flavor declares the guardian foreground service, device-admin receiver, and boot receiver. The boot receiver only requests the visible guardian service to restart when a child session is already stored.

Build the child debug APK with:
```bash
cd android
./gradlew :app:assembleChildDebug
```

## Documentation
- `INSTALLATION.md` — installation
- `android/ANDROID_GUIDE.md` — Android build and setup
- `docs/STRICT_MODE_SETUP.md` — parental controls
- `docs/PRODUCT_SPEC_CONSENT_BASED.md` — consent-link model
- `SECURITY.md` — security posture and known gaps
- `API_DOCUMENTATION.md` — API overview
- `TEST_REPORT.md` — CI coverage and manual checks

## Verification status

Server tests and web builds are run in CI. Android builds are checked by the Android workflow. Live Supabase integration, two-device camera-session testing, production TURN connectivity, and Play policy/legal reviews remain manual. The WebRTC signalling migration must be applied and TURN configured before relying on live camera sessions in production. A successful debug build is not a production release.
