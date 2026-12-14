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

test("sensitive device writes use paired-device credentials", () => {
  assert.match(api, /req\.deviceTokenHash\s*=\s*hash/);
  assert.match(api, /rpc\("set_sdc_device_permission"/);
  assert.match(api, /rpc\("decide_sdc_session"/);
  assert.match(rls, /drop policy if exists "permissions_owner_all"/);
  assert.match(rls, /drop policy if exists "sessions_owner_update"/);
  assert.match(rls, /c\.device_id=p_device_id/);
  assert.match(rls, /s\.device_id=p_device_id/);
});

test("public homepage is open and owner portal uses passwordless email OTP", () => {
  assert.match(home, /href="\/portal\.html"/);
  assert.doesNotMatch(home, /type="password"|id="loginForm"/);
  assert.match(portal, /id="sendOtpBtn"/);
  assert.doesNotMatch(portal, /id="password"|id="signInBtn"|id="signUpBtn"/);
  assert.match(web, /signInWithOtp/);
  assert.match(web, /verifyOtp/);
  assert.match(web, /type:"email"/);
  assert.doesNotMatch(web, /signInWithPassword|auth\.signUp|resetPasswordForEmail/);
  assert.match(web, /\/api\/v1\/admin\/overview/);
  assert.match(web, /uploadToSignedUrl/);
});

test("pairing uses expiring, single-use 10-digit codes with throttling", () => {
  assert.match(api, /randomInt\(1_000_000_000,\s*10_000_000_000\)/);
  assert.match(api, /regex\(\/\^\\d\{10\}\$\/\)/);
  assert.match(api, /pairing-codes[\s\S]*?limit: 5/);
  assert.match(api, /pairing\/claim[\s\S]*?limit: 5/);
  assert.match(android, /code\.length!=10\|\|!code\.all\{it\.isDigit\(\)\}/);
});

test("Android requires explicit file selection and visible session approval", () => {
  assert.match(android, /EncryptedSharedPreferences/);
  assert.match(android, /Intent\.ACTION_OPEN_DOCUMENT/);
  assert.match(android, /Approve \$type session\?/);
  assert.match(android, /Screen capture was approved in Android's system dialog/);
  assert.match(android, /Live media transport is not enabled/);
  assert.doesNotMatch(manifest, /READ_MEDIA_IMAGES|READ_MEDIA_VIDEO|READ_EXTERNAL_STORAGE/);
});
