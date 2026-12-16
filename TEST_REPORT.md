# Test report (16 Dec 2026)
**Automated, passing in CI:** `server/test/*.test.js` – 16 tests (token generation and hashing, online window, MIME allow-list, file-name sanitising, password policy, strict-rule merging, bedtime windows across midnight, app-usage validation). Website production build. Android Parent and Child debug APK builds.
**Not yet automated:** API integration tests against a live Supabase (auth, pairing replay/expiry, family links, strict-mode lock-in, uploads, sessions), RLS cross-user tests, web UI tests, Android instrumented tests (blocking, limits, bedtime, device-owner restrictions, tamper alerts).
**Manual checks still needed on a real phone:** blocking overlay on Android 10–15, device-owner provisioning (`docs/STRICT_MODE_SETUP.md`), background location after reboot, battery impact of the 2-second foreground check.
**Not built:** live camera/audio streaming for assistance sessions.
