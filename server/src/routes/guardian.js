import { Router } from 'express';
import rateLimit from 'express-rate-limit';
import { z } from 'zod';
import { db } from '../db.js';
import { wrap, requireAuth, audit, notify, HttpError } from '../middleware.js';
import { mergePolicies, cleanApps, PACKAGE_RE, TIME_RE, NEVER_BLOCK, toHHMM } from '../lib/guardian.js';

// Strict guardian controls. Parents set rules for a linked child; the visible
// SDC Child Guardian app enforces them and reports usage. Nothing here reads
// messages, keystrokes, screen contents, camera or microphone.
export const r = Router();
r.use(requireAuth);

// Authenticated-account quota prevents rotating IPs from bypassing guardian limits.
const guardianUserLimit = rateLimit({
  windowMs: 15 * 60_000,
  limit: 90,
  keyGenerator: (req) => req.user.id,
  standardHeaders: 'draft-7',
  legacyHeaders: false,
  message: { error: 'Too many guardian requests for this account. Try again later.' }
});
const guardianReportLimit = rateLimit({
  windowMs: 15 * 60_000,
  limit: 30,
  keyGenerator: (req) => req.user.id,
  standardHeaders: 'draft-7',
  legacyHeaders: false,
  message: { error: 'Too many guardian reports for this account. Try again later.' }
});
const guardianTamperLimit = rateLimit({
  windowMs: 15 * 60_000,
  limit: 12,
  keyGenerator: (req) => req.user.id,
  standardHeaders: 'draft-7',
  legacyHeaders: false,
  message: { error: 'Too many guardian protection reports. Try again later.' }
});
r.use(guardianUserLimit);

const DAY = 86400_000;
const isoDate = z.string().regex(/^\d{4}-\d{2}-\d{2}$/);
const checkDate = (d) => {
  const date = new Date(`${d}T00:00:00.000Z`);
  if (Number.isNaN(date.getTime()) || date.toISOString().slice(0, 10) !== d) throw new HttpError(400, 'Invalid date');
  const latest = new Date(Date.now() + 14 * 3600_000).toISOString().slice(0, 10);
  const oldest = new Date(Date.now() - 30 * DAY).toISOString().slice(0, 10);
  if (d > latest || d < oldest) throw new HttpError(400, 'Date must be within the last 30 days');
  return d;
};
const ok = ({ data, error }) => { if (error) throw error; return data; };

const parentLink = async (linkId, parentId) => {
  const link = ok(await db.from('family_links').select('id,parent_user_id,child_user_id,status')
    .eq('id', linkId).eq('parent_user_id', parentId).eq('status', 'active').maybeSingle());
  if (!link) throw new HttpError(404, 'Active family link not found');
  return link;
};
const childDevice = async (childId, deviceId) => {
  const device = ok(await db.from('devices').select('id,user_id,name')
    .eq('id', deviceId).eq('user_id', childId).is('revoked_at', null).maybeSingle());
  if (!device) throw new HttpError(404, 'Your registered device was not found');
  return device;
};
const activeChildLinks = async (childId) => ok(await db.from('family_links').select('id,parent_user_id')
  .eq('child_user_id', childId).eq('status', 'active')) || [];
const childPolicies = async (links) => links.length
  ? ok(await db.from('guardian_policies').select('*').in('link_id', links.map(l => l.id))) || []
  : [];
const extraMinutes = async (childId, date) => {
  const rows = ok(await db.from('guardian_time_requests').select('minutes')
    .eq('child_user_id', childId).eq('for_date', date).eq('status', 'approved')) || [];
  return rows.reduce((sum, row) => sum + row.minutes, 0);
};
const notifyParents = (links, title, body) => Promise.allSettled(links.map(l => notify(l.parent_user_id, title, body)));
const viewPolicy = (p) => p && ({ ...p, bedtime_start: toHHMM(p.bedtime_start), bedtime_end: toHHMM(p.bedtime_end) });

// ---------- Parent side ----------
const policySchema = z.object({
  strict_mode: z.boolean(),
  daily_limit_minutes: z.number().int().min(0).max(1440).nullable(),
  bedtime_start: z.string().regex(TIME_RE).nullable(),
  bedtime_end: z.string().regex(TIME_RE).nullable(),
  blocked_packages: z.array(z.string().regex(PACKAGE_RE).max(150)).max(300),
  location_enabled: z.boolean().default(true)
}).refine(v => (v.bedtime_start === null) === (v.bedtime_end === null), 'Set both bedtime start and end, or neither');

r.get('/links/:id/policy', wrap(async (req, res) => {
  const link = await parentLink(req.params.id, req.user.id);
  const policy = ok(await db.from('guardian_policies').select('*').eq('link_id', link.id).maybeSingle());
  res.set('Cache-Control', 'no-store');
  res.json(viewPolicy(policy) || { link_id: link.id, strict_mode: false, daily_limit_minutes: null, bedtime_start: null, bedtime_end: null, blocked_packages: [], location_enabled: true });
}));

r.put('/links/:id/policy', wrap(async (req, res) => {
  const link = await parentLink(req.params.id, req.user.id);
  const body = policySchema.parse(req.body);
  const blocked = [...new Set(body.blocked_packages)].filter(p => !NEVER_BLOCK.has(p));
  const saved = ok(await db.from('guardian_policies').upsert({
    link_id: link.id, parent_user_id: link.parent_user_id, child_user_id: link.child_user_id,
    strict_mode: body.strict_mode, daily_limit_minutes: body.daily_limit_minutes,
    bedtime_start: body.bedtime_start, bedtime_end: body.bedtime_end,
    blocked_packages: blocked, location_enabled: body.location_enabled, updated_at: new Date().toISOString()
  }, { onConflict: 'link_id' }).select('*').single());
  await Promise.allSettled([
    notify(link.child_user_id, 'Parent rules updated', body.strict_mode ? 'Your parent updated the strict rules on SDC Child Guardian. Open the app to see them.' : 'Your parent turned off strict mode.'),
    audit(req, 'guardian.policy_updated', { link_id: link.id, strict_mode: body.strict_mode, blocked: blocked.length, daily_limit_minutes: body.daily_limit_minutes })
  ]);
  res.json(viewPolicy(saved));
}));

r.get('/links/:id/overview', wrap(async (req, res) => {
  const link = await parentLink(req.params.id, req.user.id);
  const child = link.child_user_id;
  const since = new Date(Date.now() - 7 * DAY).toISOString().slice(0, 10);
  const [policy, usage, state, tamper, requests, commands] = await Promise.all([
    db.from('guardian_policies').select('*').eq('link_id', link.id).maybeSingle(),
    db.from('guardian_usage_daily').select('device_id,report_date,total_minutes,apps,collected_at').eq('child_user_id', child).gte('report_date', since).order('report_date', { ascending: false }).limit(30),
    db.from('guardian_device_state').select('*').eq('child_user_id', child),
    db.from('guardian_tamper_events').select('id,device_id,event,details,created_at').eq('child_user_id', child).order('created_at', { ascending: false }).limit(20),
    db.from('guardian_time_requests').select('id,device_id,for_date,minutes,reason,status,created_at,decided_at').eq('child_user_id', child).order('created_at', { ascending: false }).limit(20),
    db.from('guardian_commands').select('id,type,status,result,created_at,acked_at').eq('link_id', link.id).order('created_at', { ascending: false }).limit(10)
  ]);
  const p = viewPolicy(ok(policy));
  const states = (ok(state) || []).map(s => p?.location_enabled === false ? { ...s, location: null, location_at: null } : s);
  res.set('Cache-Control', 'no-store');
  res.json({ policy: p, usage: ok(usage) || [], devices: states, tamper_events: ok(tamper) || [], time_requests: ok(requests) || [], commands: ok(commands) || [] });
}));

r.post('/links/:id/commands', wrap(async (req, res) => {
  const link = await parentLink(req.params.id, req.user.id);
  const body = z.object({ type: z.enum(['lock', 'ring', 'sync_now']), device_id: z.string().uuid().optional() }).parse(req.body);
  if (body.device_id) await childDevice(link.child_user_id, body.device_id);
  const cmd = ok(await db.from('guardian_commands').insert({
    link_id: link.id, child_user_id: link.child_user_id, device_id: body.device_id || null,
    type: body.type, created_by: req.user.id
  }).select('id,type,status,created_at,expires_at').single());
  await audit(req, 'guardian.command_sent', { link_id: link.id, type: body.type });
  res.status(201).json(cmd);
}));

r.post('/time-requests/:id/decide', wrap(async (req, res) => {
  const { approve, minutes } = z.object({ approve: z.boolean(), minutes: z.number().int().min(5).max(180).optional() }).parse(req.body);
  const request = ok(await db.from('guardian_time_requests').select('*').eq('id', req.params.id).eq('status', 'pending').maybeSingle());
  if (!request) throw new HttpError(404, 'Pending request not found');
  const link = ok(await db.from('family_links').select('id').eq('parent_user_id', req.user.id)
    .eq('child_user_id', request.child_user_id).eq('status', 'active').maybeSingle());
  if (!link) throw new HttpError(404, 'Pending request not found');
  const saved = ok(await db.from('guardian_time_requests').update({
    status: approve ? 'approved' : 'denied', minutes: approve && minutes ? minutes : request.minutes,
    decided_by: req.user.id, decided_at: new Date().toISOString()
  }).eq('id', request.id).eq('status', 'pending').select('id,status,minutes').maybeSingle());
  if (!saved) throw new HttpError(409, 'Request was already answered');
  await Promise.allSettled([
    notify(request.child_user_id, approve ? 'Extra time approved' : 'Extra time declined', approve ? `Your parent approved ${saved.minutes} more minutes today.` : 'Your parent declined the extra time request.'),
    audit(req, 'guardian.time_request_decided', { request_id: request.id, approve })
  ]);
  res.json(saved);
}));

// ---------- Child side (SDC Child Guardian app) ----------
r.get('/my-policy', wrap(async (req, res) => {
  const deviceId = z.string().uuid().parse(req.query.device_id);
  const date = checkDate(isoDate.parse(req.query.date || new Date().toISOString().slice(0, 10)));
  await childDevice(req.user.id, deviceId);
  const links = await activeChildLinks(req.user.id);
  const policies = await childPolicies(links);
  const policy = mergePolicies(policies, await extraMinutes(req.user.id, date));
  const now = new Date().toISOString();
  await db.from('guardian_commands').update({ status: 'expired' }).eq('child_user_id', req.user.id).eq('status', 'pending').lt('expires_at', now);
  const commands = policy.strict_mode ? ok(await db.from('guardian_commands').select('id,type,created_at')
    .eq('child_user_id', req.user.id).eq('status', 'pending').gt('expires_at', now)
    .or(`device_id.is.null,device_id.eq.${deviceId}`).order('created_at').limit(10)) || [] : [];
  const pending = ok(await db.from('guardian_time_requests').select('id,minutes,status,created_at')
    .eq('child_user_id', req.user.id).eq('for_date', date).order('created_at', { ascending: false }).limit(5)) || [];
  res.set('Cache-Control', 'no-store');
  res.json({ policy, commands, time_requests: pending, linked_parents: links.length, server_time: now });
}));

const reportSchema = z.object({
  device_id: z.string().uuid(),
  report_date: isoDate,
  total_minutes: z.number().int().min(0).max(1440),
  apps: z.array(z.object({ package: z.string().max(150), label: z.string().max(80).optional(), minutes: z.number().min(0).max(1440) })).max(300),
  installed: z.array(z.object({ package: z.string().max(150), label: z.string().max(80).optional() })).max(500).optional(),
  location: z.object({ latitude: z.number().min(-90).max(90), longitude: z.number().min(-180).max(180), accuracy_m: z.number().min(0).max(100000).optional(), at: z.string().datetime().optional() }).optional(),
  protection: z.object({
    device_owner: z.boolean(), device_admin: z.boolean(), usage_access: z.boolean(),
    overlay: z.boolean(), notifications: z.boolean(), location: z.boolean(), service_running: z.boolean()
  }).optional()
});

r.post('/report', guardianReportLimit, wrap(async (req, res) => {
  const body = reportSchema.parse(req.body);
  checkDate(body.report_date);
  await childDevice(req.user.id, body.device_id);
  const links = await activeChildLinks(req.user.id);
  const merged = mergePolicies(await childPolicies(links));
  if (!merged.strict_mode) throw new HttpError(409, 'Strict mode is not enabled by a linked parent');
  const now = new Date().toISOString();
  ok(await db.from('guardian_usage_daily').upsert({
    device_id: body.device_id, child_user_id: req.user.id, report_date: body.report_date,
    total_minutes: body.total_minutes, apps: cleanApps(body.apps), collected_at: now
  }, { onConflict: 'device_id,report_date' }));
  const state = { device_id: body.device_id, child_user_id: req.user.id, updated_at: now };
  if (body.installed) { state.installed_apps = cleanApps(body.installed.map(a => ({ ...a, minutes: 0 })), 500).map(({ package: p, label }) => ({ package: p, label })); state.installed_at = now; }
  if (body.location && merged.location_enabled) { state.location = { latitude: body.location.latitude, longitude: body.location.longitude, accuracy_m: body.location.accuracy_m ?? null }; state.location_at = body.location.at || now; }
  if (body.protection) state.protection = body.protection;
  ok(await db.from('guardian_device_state').upsert(state, { onConflict: 'device_id' }));
  await db.from('devices').update({ last_seen_at: now }).eq('id', body.device_id);
  res.set('Cache-Control', 'no-store');
  res.json({ ok: true, received_at: now });
}));

r.post('/commands/:id/ack', wrap(async (req, res) => {
  const body = z.object({ status: z.enum(['done', 'failed']), result: z.string().max(200).optional() }).parse(req.body);
  const saved = ok(await db.from('guardian_commands').update({ status: body.status, result: body.result || null, acked_at: new Date().toISOString() })
    .eq('id', req.params.id).eq('child_user_id', req.user.id).eq('status', 'pending').select('id,status').maybeSingle());
  if (!saved) throw new HttpError(404, 'Pending command not found');
  res.json(saved);
}));

r.post('/time-requests', wrap(async (req, res) => {
  const body = z.object({ device_id: z.string().uuid(), for_date: isoDate, minutes: z.number().int().min(5).max(180), reason: z.string().trim().max(140).optional() }).parse(req.body);
  checkDate(body.for_date);
  await childDevice(req.user.id, body.device_id);
  const links = await activeChildLinks(req.user.id);
  if (!links.length) throw new HttpError(409, 'No active family link');
  const open = ok(await db.from('guardian_time_requests').select('id').eq('child_user_id', req.user.id).eq('status', 'pending').limit(3)) || [];
  if (open.length >= 3) throw new HttpError(429, 'You already have pending requests. Wait for your parent to answer.');
  const saved = ok(await db.from('guardian_time_requests').insert({ child_user_id: req.user.id, device_id: body.device_id, for_date: body.for_date, minutes: body.minutes, reason: body.reason || null })
    .select('id,minutes,status,created_at').single());
  await notifyParents(links, 'Extra screen time requested', `Your child asked for ${body.minutes} more minutes${body.reason ? `: "${body.reason}"` : ''}.`);
  res.status(201).json(saved);
}));

r.post('/tamper', guardianTamperLimit, wrap(async (req, res) => {
  const body = z.object({ device_id: z.string().uuid().optional(), event: z.string().trim().min(1).max(60), details: z.string().max(200).optional() }).parse(req.body);
  if (body.device_id) await childDevice(req.user.id, body.device_id);
  const links = await activeChildLinks(req.user.id);
  if (!links.length) return res.json({ ok: true, recorded: false });
  ok(await db.from('guardian_tamper_events').insert({ child_user_id: req.user.id, device_id: body.device_id || null, event: body.event, details: body.details || null }));
  await notifyParents(links, 'Guardian protection alert', `SDC Child Guardian reported: ${body.event.replaceAll('_', ' ')}.`);
  res.status(201).json({ ok: true, recorded: true });
}));

/** Used by family/me routes: is this child account currently under a parent's strict mode? */
export const childIsStrict = async (childId) => {
  const links = await activeChildLinks(childId);
  return mergePolicies(await childPolicies(links)).strict_mode;
};

/** Remove guardian data when a family link ends. */
export const clearGuardianForLink = async (link, remainingActive) => {
  ok(await db.from('guardian_policies').delete().eq('link_id', link.id));
  ok(await db.from('guardian_commands').delete().eq('link_id', link.id));
  if (!remainingActive) {
    for (const table of ['guardian_usage_daily', 'guardian_device_state', 'guardian_time_requests', 'guardian_tamper_events']) {
      ok(await db.from(table).delete().eq('child_user_id', link.child_user_id));
    }
  }
};
