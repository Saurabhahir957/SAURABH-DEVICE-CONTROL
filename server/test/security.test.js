import test from 'node:test'; import assert from 'node:assert/strict';
import { newPairingToken, hashToken, isOnline, mimeAllowed, safeName, passwordOk } from '../src/lib/security.js';
test('pairing tokens are unique, long and hashed deterministically', () => {
  const a = newPairingToken(), b = newPairingToken(); assert.notEqual(a, b); assert.ok(a.length >= 32);
  assert.equal(hashToken(a), hashToken(a)); assert.notEqual(hashToken(a), a);
});
test('device is offline unless recently seen', () => {
  const now = Date.now(); assert.equal(isOnline(null, now), false);
  assert.equal(isOnline(new Date(now - 30_000), now), true); assert.equal(isOnline(new Date(now - 200_000), now), false);
});
test('mime allowlist', () => { assert.ok(mimeAllowed('image/jpeg')); assert.ok(!mimeAllowed('application/x-msdownload')); assert.ok(!mimeAllowed('text/html')); });
test('file names are sanitised', () => { assert.equal(safeName('../../etc/passwd'), '.._.._etc_passwd'); assert.ok(!safeName('a/b\\c').includes('/')); });
test('password policy', () => { assert.ok(!passwordOk('short1A')); assert.ok(!passwordOk('alllowercase123')); assert.ok(passwordOk('GoodPassw0rdX')); });
