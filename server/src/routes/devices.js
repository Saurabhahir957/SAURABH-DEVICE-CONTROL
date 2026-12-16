import { Router } from 'express'; import { z } from 'zod';
import { db } from '../db.js'; import { wrap, requireAuth, audit, ownDevice, HttpError } from '../middleware.js'; import { isOnline } from '../lib/security.js';
import { config } from '../config.js'; import { newPairingToken, hashToken } from '../lib/security.js';
export const r = Router(); r.use(requireAuth);
const ok = ({ data, error }) => { if (error) throw error; return data; };
const view = (d) => ({ ...d, online: !d.revoked_at && d.approved && isOnline(d.last_seen_at) });
const info = z.object({ manufacturer: z.string().max(80).optional(), model: z.string().max(80).optional(), os_version: z.string().max(40).optional(),
  app_version: z.string().max(40).optional(), screen: z.string().max(30).optional(), battery_pct: z.number().int().min(0).max(100).optional(), storage_free_mb: z.number().int().min(0).optional() });

// Pairing: portal/app (logged in) creates a short-lived single-use code
r.post('/pairing', wrap(async (req, res) => {
  const token = newPairingToken();
  ok(await db.from('device_pairings').insert({ user_id: req.user.id, token_hash: hashToken(token), expires_at: new Date(Date.now() + 5 * 60_000).toISOString() }));
  await audit(req, 'pairing.created'); res.status(201).json({ token, expires_in: 300 });
}));
// Companion app claims the code (atomic single-use)
r.post('/pairing/claim', wrap(async (req, res) => {
  const b = info.extend({ token: z.string().min(10).max(100), name: z.string().min(1).max(60) }).parse(req.body);
  const p = ok(await db.from('device_pairings').update({ used_at: new Date().toISOString() })
    .eq('token_hash', hashToken(b.token)).eq('user_id', req.user.id).is('used_at', null).gt('expires_at', new Date().toISOString()).select().maybeSingle());
  if (!p) { await audit(req, 'pairing.claim_failed'); throw new HttpError(400, 'Invalid, used or expired pairing code'); }
  const { token, ...rest } = b;
  const { data: dev, error } = await db.from('devices').insert({ ...rest, user_id: req.user.id, approved: !config.requirePairingApproval, last_seen_at: new Date().toISOString() }).select().single();
  if (error) throw error;
  ok(await db.from('device_pairings').update({ device_id: dev.id }).eq('id', p.id));
  await audit(req, 'pairing.completed', { approved: dev.approved }, dev.id); res.status(201).json(view(dev));
}));
r.get('/', wrap(async (req, res) => {
  const data = ok(await db.from('devices').select('*').eq('user_id', req.user.id).is('revoked_at', null).order('created_at', { ascending: false }));
  res.json((data || []).map(view));
}));
r.get('/:id', wrap(async (req, res) => {
  const d = await ownDevice(req.user.id, req.params.id);
  const perms = ok(await db.from('device_permissions').select('permission,status,updated_at').eq('device_id', d.id));
  res.json({ ...view(d), permissions: perms || [] });
}));
r.patch('/:id', wrap(async (req, res) => {
  const { name } = z.object({ name: z.string().min(1).max(60) }).parse(req.body); await ownDevice(req.user.id, req.params.id);
  const data = ok(await db.from('devices').update({ name }).eq('id', req.params.id).select().single()); await audit(req, 'device.renamed', { name }, req.params.id); res.json(view(data));
}));
// Real connectivity signal: companion app calls this every ~30s while running
r.post('/:id/heartbeat', wrap(async (req, res) => {
  const b = info.parse(req.body); const d = await ownDevice(req.user.id, req.params.id);
  if (!d.approved) throw new HttpError(403, 'Device pending approval');
  ok(await db.from('devices').update({ ...b, last_seen_at: new Date().toISOString() }).eq('id', d.id)); res.json({ ok: true });
}));
// Disconnect: revoke device, stop sync jobs and end sessions immediately
const revoke = async (req, res, action) => {
  const d = await ownDevice(req.user.id, req.params.id); const now = new Date().toISOString();
  ok(await db.from('devices').update({ revoked_at: now }).eq('id', d.id));
  await db.from('media_sync_jobs').update({ status: 'cancelled', updated_at: now }).eq('device_id', d.id).in('status', ['running', 'paused']);
  await db.from('assistance_sessions').update({ status: 'ended', ended_at: now, ended_by: req.user.id }).eq('device_id', d.id).in('status', ['requested', 'approved', 'active']);
  await audit(req, action, {}, d.id); res.json({ ok: true });
};
r.post('/:id/disconnect', wrap((q, s) => revoke(q, s, 'device.disconnected')));
r.delete('/:id', wrap((q, s) => revoke(q, s, 'device.removed')));
// Permissions mirror the real OS status reported by the app
r.put('/:id/permissions', wrap(async (req, res) => {
  const b = z.object({ permission: z.enum(['camera','microphone','location','media','notifications']), status: z.enum(['granted','denied','limited','unavailable']) }).parse(req.body);
  const d = await ownDevice(req.user.id, req.params.id); const now = new Date().toISOString();
  ok(await db.from('device_permissions').upsert({ device_id: d.id, ...b, updated_at: now }, { onConflict: 'device_id,permission' }));
  if (['denied', 'unavailable'].includes(b.status)) {
    if (b.permission === 'media') await db.from('media_sync_jobs').update({ status: 'cancelled', updated_at: now }).eq('device_id', d.id).in('status', ['running', 'paused']);
    if (['camera', 'microphone'].includes(b.permission)) await db.from('assistance_sessions').update({ status: 'ended', ended_at: now, ended_by: req.user.id }).eq('device_id', d.id).eq('kind', b.permission).in('status', ['requested', 'approved', 'active']);
  }
  await audit(req, 'permission.changed', b, d.id); res.json({ ok: true });
}));
r.get('/:id/permissions/history', wrap(async (req, res) => {
  await ownDevice(req.user.id, req.params.id);
  const data = ok(await db.from('activity_logs').select('metadata,created_at').eq('device_id', req.params.id).eq('action', 'permission.changed').order('created_at', { ascending: false }).limit(100));
  res.json(data || []);
}));
