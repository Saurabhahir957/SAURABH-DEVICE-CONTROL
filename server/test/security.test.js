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

import { mediaSignatureAllowed } from '../src/lib/security.js';
test('media upload checks the file signature against its declared MIME type', () => {
  const jpeg = Buffer.from([0xff,0xd8,0xff,0xe0,0,0,0,0,0,0,0,0]);
  const png = Buffer.from([0x89,0x50,0x4e,0x47,0x0d,0x0a,0x1a,0x0a,0,0,0,0]);
  const webm = Buffer.from([0x1a,0x45,0xdf,0xa3,0,0,0,0,0,0,0,0]);
  assert.equal(mediaSignatureAllowed(jpeg, 'image/jpeg'), true);
  assert.equal(mediaSignatureAllowed(png, 'image/png'), true);
  assert.equal(mediaSignatureAllowed(webm, 'video/webm'), true);
  assert.equal(mediaSignatureAllowed(jpeg, 'image/png'), false);
  assert.equal(mediaSignatureAllowed(Buffer.from('<html></html>'), 'image/jpeg'), false);
});
