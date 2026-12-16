import { Router } from 'express';
import { db } from '../db.js'; import { wrap, requireAuth, requireAdmin, audit, HttpError } from '../middleware.js'; import { ONLINE_WINDOW_MS, isOnline } from '../lib/security.js';
export const r = Router(); r.use(requireAuth, requireAdmin);
const count = async (q) => (await q).count ?? 0;
r.get('/stats', wrap(async (req, res) => {
  await db.rpc('expire_sessions'); const since = new Date(Date.now() - ONLINE_WINDOW_MS).toISOString(); const h = { count: 'exact', head: true };
  const live = () => db.from('devices').select('id', h).is('revoked_at', null);
  const [users, devices, online, sessions, pending, secEvents, media] = await Promise.all([
    count(db.from('profiles').select('id', h)), count(live()), count(live().eq('approved', true).gte('last_seen_at', since)),
    count(db.from('assistance_sessions').select('id', h).eq('status', 'active')), count(live().eq('approved', false)),
    db.from('security_events').select('*').order('created_at', { ascending: false }).limit(10),
    db.from('media_files').select('size_bytes').eq('status', 'synced')]);
  const total = (media.data || []).reduce((a, m) => a + m.size_bytes, 0);
  await audit(req, 'admin.stats_viewed');
  res.json({ users, devices, online, offline: devices - online, active_sessions: sessions, pending_pairings: pending, media_bytes: total, recent_security_events: secEvents.data });
}));
r.get('/devices', wrap(async (req, res) => {
  const { data } = await db.from('devices').select('*').is('revoked_at', null).order('last_seen_at', { ascending: false, nullsFirst: false }).limit(500);
  await audit(req, 'admin.devices_listed'); res.json(data.map(d => ({ ...d, online: d.approved && isOnline(d.last_seen_at) })));
}));
r.get('/devices/:id', wrap(async (req, res) => {
  const id = req.params.id; const { data: d } = await db.from('devices').select('*').eq('id', id).maybeSingle(); if (!d) throw new HttpError(404, 'Not found');
  const [perms, sessions] = await Promise.all([db.from('device_permissions').select('*').eq('device_id', id), db.from('assistance_sessions').select('*').eq('device_id', id).order('requested_at', { ascending: false }).limit(50)]);
  await audit(req, 'admin.device_viewed', {}, id); res.json({ ...d, online: d.approved && isOnline(d.last_seen_at), permissions: perms.data || [], sessions: sessions.data || [] });
}));
r.post('/devices/:id/approve', wrap(async (req, res) => {
  const { data, error } = await db.from('devices').update({ approved: true }).eq('id', req.params.id).is('revoked_at', null).select('id').maybeSingle();
  if (error) throw error; if (!data) throw new HttpError(404, 'Device not found');
  await audit(req, 'admin.device_approved', {}, req.params.id); res.json({ ok: true });
}));
r.get('/users', wrap(async (req, res) => { const { data } = await db.from('profiles').select('id,email,display_name,created_at').order('created_at', { ascending: false }).limit(500); await audit(req, 'admin.users_listed'); res.json(data); }));
// Admins cannot open users' private media. Files are only visible to the user who synced them.
r.get('/security-events', wrap(async (_req, res) => { const { data } = await db.from('security_events').select('*').order('created_at', { ascending: false }).limit(200); res.json(data); }));
r.get('/audit-logs', wrap(async (_req, res) => { const { data } = await db.from('activity_logs').select('*').order('created_at', { ascending: false }).limit(300); res.json(data); }));
