import test from 'node:test'; import assert from 'node:assert/strict';
import { mergePolicies, inWindow, cleanApps, PACKAGE_RE, NEVER_BLOCK } from '../src/lib/guardian.js';

test('strictest daily limit wins and approved extra time is added', () => {
  const p = mergePolicies([{ daily_limit_minutes: 120 }, { daily_limit_minutes: 90 }, { daily_limit_minutes: null }], 30);
  assert.equal(p.base_limit_minutes, 90); assert.equal(p.daily_limit_minutes, 120); assert.equal(p.strict_mode, true);
});
test('no policy means no strict mode and no limit', () => {
  const p = mergePolicies([]); assert.equal(p.strict_mode, false); assert.equal(p.daily_limit_minutes, null);
  assert.deepEqual(p.blocked_packages, []);
});
test('disabled strict mode rules are ignored', () => {
  const p = mergePolicies([{ strict_mode: false, daily_limit_minutes: 10, blocked_packages: ['com.x.y'] }]);
  assert.equal(p.strict_mode, false); assert.equal(p.daily_limit_minutes, null);
});
test('blocked lists are merged, de-duplicated and never include protected apps', () => {
  const p = mergePolicies([{ blocked_packages: ['com.b.app', 'com.a.app'] }, { blocked_packages: ['com.a.app', 'com.android.dialer', 'com.saurabh.sdc.child'] }]);
  assert.deepEqual(p.blocked_packages, ['com.a.app', 'com.b.app']);
  assert.ok(NEVER_BLOCK.has('com.android.dialer'));
});
test('bedtime windows include overnight ranges', () => {
  assert.equal(inWindow('21:00', '07:00', '23:30'), true);
  assert.equal(inWindow('21:00', '07:00', '06:59'), true);
  assert.equal(inWindow('21:00', '07:00', '07:00'), false);
  assert.equal(inWindow('13:00', '15:00', '14:00'), true);
  assert.equal(inWindow('13:00', '15:00', '15:00'), false);
  assert.equal(inWindow('bad', '15:00', '14:00'), false);
});
test('app usage lists are validated and sorted', () => {
  const apps = cleanApps([{ package: 'com.a.b', minutes: 5 }, { package: 'bad pkg', minutes: 50 }, { package: 'com.c.d', label: 'Game', minutes: 70.4 }]);
  assert.deepEqual(apps.map(a => a.package), ['com.c.d', 'com.a.b']); assert.equal(apps[0].minutes, 70);
  assert.ok(PACKAGE_RE.test('com.google.android.youtube')); assert.ok(!PACKAGE_RE.test('youtube'));
});
