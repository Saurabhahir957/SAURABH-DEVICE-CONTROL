import test from 'node:test';
import assert from 'node:assert/strict';
import { DEFAULT_APP_CONFIG, remoteConfigSchema } from '../src/lib/remote-config.js';

test('default remote configuration keeps sensitive live features disabled', () => {
  assert.equal(DEFAULT_APP_CONFIG.features.liveCamera, false);
  assert.equal(DEFAULT_APP_CONFIG.features.liveMicrophone, false);
  assert.equal(DEFAULT_APP_CONFIG.features.screenMirroring, false);
});

test('remote configuration accepts supported presentation and feature settings', () => {
  const result = remoteConfigSchema.safeParse({
    ...DEFAULT_APP_CONFIG,
    messages: { dashboardNotice: 'Scheduled maintenance tonight', supportMessage: 'Contact support' },
    features: { ...DEFAULT_APP_CONFIG.features, locationSharing: true }
  });
  assert.equal(result.success, true);
});

test('remote configuration cannot enable camera, microphone or screen mirroring', () => {
  for (const key of ['deviceStatus', 'batteryStatus', 'screenTimeSummaries', 'locationSharing', 'safeZones', 'appUsageReports', 'appRestrictions', 'webFiltering', 'activityAlerts', 'selectedFileSharing', 'liveCamera', 'liveMicrophone', 'screenMirroring']) {
    const candidate = structuredClone(DEFAULT_APP_CONFIG);
    candidate.features[key] = true;
    assert.equal(remoteConfigSchema.safeParse(candidate).success, false);
  }
});

test('remote configuration rejects unknown keys and oversized messages', () => {
  const extra = { ...DEFAULT_APP_CONFIG, unexpected: true };
  assert.equal(remoteConfigSchema.safeParse(extra).success, false);
  const long = { ...DEFAULT_APP_CONFIG, messages: { dashboardNotice: 'x'.repeat(241), supportMessage: '' } };
  assert.equal(remoteConfigSchema.safeParse(long).success, false);
});
