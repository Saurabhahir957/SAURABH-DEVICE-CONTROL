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

test('device is offline for future, invalid and exactly-expired timestamps', () => {
  const now = Date.now();
  assert.equal(isOnline(new Date(now + 1_000), now), false);
  assert.equal(isOnline('not-a-date', now), false);
  assert.equal(isOnline(new Date(now - 90_000), now), false);
  assert.equal(isOnline(new Date(now - 89_999), now), true);
});
test('pairing token hashes are fixed-length SHA-256 hex digests', () => {
  const digest = hashToken(newPairingToken());
  assert.match(digest, /^[a-f0-9]{64}$/);
});
test('MIME allowlist is case-insensitive and rejects lookalike types', () => {
  assert.equal(mimeAllowed('IMAGE/JPEG'), true);
  assert.equal(mimeAllowed('image/svg+xml'), false);
  assert.equal(mimeAllowed('image/jpeg; charset=utf-8'), false);
});
test('sanitised filenames are bounded and remove path separators', () => {
  const name = safeName('a'.repeat(200) + '/photo.jpg');
  assert.ok(name.length <= 120);
  assert.ok(!name.includes('/'));
  assert.ok(!name.includes('\\\\'));
});
test('password policy rejects non-strings and missing character classes', () => {
  assert.equal(passwordOk(null), false);
  assert.equal(passwordOk('lowercaseonly123'), false);
  assert.equal(passwordOk('UPPERCASEONLY123'), false);
  assert.equal(passwordOk('NoDigitsHereAA'), false);
});
