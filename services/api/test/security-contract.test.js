import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const api = await readFile(new URL("../src/server.js", import.meta.url), "utf8");
const rls = await readFile(new URL("../../../supabase/migrations/005_companion_write_controls.sql", import.meta.url), "utf8");
const web = await readFile(new URL("../../../app.js", import.meta.url), "utf8");
const home = await readFile(new URL("../../../index.html", import.meta.url), "utf8");
const portal = await readFile(new URL("../../../portal.html", import.meta.url), "utf8");
const android = await readFile(new URL("../../../apps/android/app/src/main/java/com/saurabh/sdc/MainActivity.kt", import.meta.url), "utf8");
const manifest = await readFile(new URL("../../../apps/android/app/src/main/AndroidManifest.xml", import.meta.url), "utf8");
const consentFn = await readFile(new URL("../../../supabase/functions/sdc-consent/index.ts", import.meta.url), "utf8");
const adminFn = await readFile(new URL("../../../supabase/functions/sdc-admin-consent-devices/index.ts", import.meta.url), "utf8");
const adminJs = await readFile(new URL("../../../admin.js", import.meta.url), "utf8");

test("legacy authenticated API device writes remain owner and device credential protected", () => {
  assert.match(api, /req\.deviceTokenHash\s*=\s*hash/);
  assert.match(api, /rpc\("set_sdc_device_permission"/);
  assert.match(api, /rpc\("decide_sdc_session"/);
  assert.match(rls, /drop policy if exists "permissions_owner_all"/);
  assert.match(rls, /drop policy if exists "sessions_owner_update"/);
  assert.match(rls, /c\.device_id=p_device_id/);
  assert.match(rls, /s\.device_id=p_device_id/);
});

test("public user portal has no user authentication and explains the companion consent flow", () => {
  assert.match(home, /href="\/portal\.html"/);
  assert.doesNotMatch(home, /type="password"|id="loginForm"/);
  assert.match(portal, /Device permission setup/);
  assert.match(portal, /No user account, signup, password, email or OTP is required/);
  assert.match(portal, /consent=complete/);
  assert.doesNotMatch(portal, /sendOtpBtn|verifyOtpBtn|type="password"/);
  assert.match(adminJs, /sdc-admin-consent-devices/);
});

test("anonymous registration requires explicit consent and uses a device-bound secret", () => {
  assert.match(consentFn, /consent_confirmed!==true/);
  assert.match(consentFn, /crypto\.getRandomValues/);
  assert.match(consentFn, /SHA-256/);
  assert.match(consentFn, /x-sdc-device-token/);
  assert.match(consentFn, /sdc_consent_device_permissions/);
  assert.match(adminFn, /auth\.getUser/);
  assert.match(adminFn, /profile\?\.role!=="admin"/);
  assert.match(adminFn, /sdc_consent_devices/);
  assert.match(android, /functions\/v1\/sdc-consent/);
  assert.match(android, /I agree & continue/);
  assert.match(android, /device_token/);
  assert.doesNotMatch(android, /auth\/v1\/otp|auth\/v1\/verify|Send sign-in code/);
});

test("Android permissions are OS-prompted and media selection stays user initiated", () => {
  assert.match(android, /EncryptedSharedPreferences/);
  assert.match(android, /requestPermissions\\(arrayOf\\(permission\\)\\, code\\)/);
  assert.match(android, /Intent\.ACTION_OPEN_DOCUMENT/);
  assert.match(android, /ACCESS_FINE_LOCATION/);
  assert.match(android, /RECORD_AUDIO/);
  assert.match(android, /POST_NOTIFICATIONS/);
  assert.match(android, /Finish & view website confirmation/);
  assert.doesNotMatch(manifest, /READ_MEDIA_IMAGES|READ_MEDIA_VIDEO|READ_EXTERNAL_STORAGE/);
  assert.doesNotMatch(manifest, /FOREGROUND_SERVICE/);
});
