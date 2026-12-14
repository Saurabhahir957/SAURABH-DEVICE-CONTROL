# Installation
**You need:** a Supabase project, a GitHub repo, a Render account, Node 20, and Android Studio (or Gradle 8.9 + JDK 17) for the app.

1. **Database.** Supabase → SQL editor → run `supabase/migrations/001_init.sql`. Auth → enable email confirmation.
2. **Owner account.** Register on the site, verify the email, then run once in the SQL editor:
   `insert into admin_roles(user_id, role) select id,'owner' from profiles where email='YOU@EMAIL';`
3. **API (local).** `cp .env.example server/.env`, fill real values, `cd server && npm install && npm test && npm start`. Commit the generated `package-lock.json`.
4. **API (Render).** New → Blueprint → pick this repo (`render.yaml`). Enter the 4 secret env vars. `CORS_ORIGINS` = your Pages URL. Check `https://YOUR-API/health`.
5. **Web.** Local: `cd web && cp .env.example .env && npm install && npm run dev`.
6. **GitHub.** Settings → Secrets and variables → Actions → Variables: `SDC_API_URL` (your Render URL, https), `SDC_CONTACT_EMAIL`. Settings → Pages → Source: GitHub Actions. Push to `main`: CI runs, the site deploys, and Actions → "Android APK" builds the APK (download from the run's artifacts).
7. **Android.** See `android/ANDROID_GUIDE.md`. Install the APK, log in, pair with the portal QR.

Never put the service-role key in the web app, the Android app, or the repo.
