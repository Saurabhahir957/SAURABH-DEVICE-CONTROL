// Pure helpers for strict guardian rules (unit-tested in test/guardian.test.js).
export const PACKAGE_RE = /^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+$/;
export const TIME_RE = /^([01]\d|2[0-3]):[0-5]\d$/;

// Packages the guardian must never block, otherwise the phone becomes unusable
// or unsafe (emergency calls, the guardian app itself, system settings for the
// child-visible permission screens).
export const NEVER_BLOCK = new Set([
  'com.saurabh.sdc.child', 'com.saurabh.sdc.parent', 'com.android.phone', 'com.android.dialer',
  'com.google.android.dialer', 'com.android.emergency', 'com.android.settings', 'com.android.systemui'
]);

export const toHHMM = (t) => (t ? String(t).slice(0, 5) : null);

/** Combine the rules from every active parent link: the strictest value wins. */
export const mergePolicies = (policies = [], extraMinutes = 0) => {
  const active = policies.filter(p => p && p.strict_mode !== false);
  const limits = active.map(p => p.daily_limit_minutes).filter(v => Number.isInteger(v));
  const blocked = [...new Set(active.flatMap(p => p.blocked_packages || []))].filter(p => !NEVER_BLOCK.has(p)).sort();
  const bedtimes = active.filter(p => p.bedtime_start && p.bedtime_end)
    .map(p => ({ start: toHHMM(p.bedtime_start), end: toHHMM(p.bedtime_end) }));
  const base = limits.length ? Math.min(...limits) : null;
  return {
    strict_mode: active.length > 0,
    daily_limit_minutes: base === null ? null : Math.min(1440, base + Math.max(0, extraMinutes | 0)),
    base_limit_minutes: base,
    extra_minutes: Math.max(0, extraMinutes | 0),
    blocked_packages: blocked,
    bedtimes,
    location_enabled: active.some(p => p.location_enabled !== false)
  };
};

/** True when local time "HH:MM" is inside [start, end). Handles windows across midnight. */
export const inWindow = (start, end, now) => {
  if (!TIME_RE.test(start || '') || !TIME_RE.test(end || '') || !TIME_RE.test(now || '')) return false;
  if (start === end) return false;
  return start < end ? now >= start && now < end : now >= start || now < end;
};

/** Normalise an app usage list from the device: valid packages only, capped, sorted by minutes. */
export const cleanApps = (apps = [], max = 200) => apps
  .filter(a => a && PACKAGE_RE.test(String(a.package || '')) && Number.isFinite(a.minutes))
  .map(a => ({ package: String(a.package).slice(0, 150), label: String(a.label || a.package).slice(0, 80), minutes: Math.max(0, Math.min(1440, Math.round(a.minutes))) }))
  .sort((x, y) => y.minutes - x.minutes)
  .slice(0, max);
