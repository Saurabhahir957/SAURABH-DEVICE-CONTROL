import { Router } from 'express';
import { z } from 'zod';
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
  const [perms, sessions, media] = await Promise.all([db.from('device_permissions').select('*').eq('device_id', id), db.from('assistance_sessions').select('*').eq('device_id', id).order('requested_at', { ascending: false }).limit(50),
    db.from('media_files').select('id,file_name,mime_type,size_bytes,uploaded_at,status').eq('device_id', id).eq('status', 'synced').order('uploaded_at', { ascending: false }).limit(100)]);
  await audit(req, 'admin.device_viewed', {}, id); res.json({ ...d, online: d.approved && isOnline(d.last_seen_at), permissions: perms.data, sessions: sessions.data, media: media.data });
}));
r.post('/devices/:id/approve', wrap(async (req, res) => {
  await db.from('devices').update({ approved: true }).eq('id', req.params.id); await audit(req, 'admin.device_approved', {}, req.params.id); res.json({ ok: true });
}));
r.get('/users', wrap(async (req, res) => { const { data } = await db.from('profiles').select('id,email,display_name,created_at').order('created_at', { ascending: false }).limit(500); await audit(req, 'admin.users_listed'); res.json(data); }));
// Only user-synced media; 60s signed URL; every access logged.
r.get('/media/:id/url', wrap(async (req, res) => {
  const { data: m } = await db.from('media_files').select('*').eq('id', req.params.id).eq('status', 'synced').maybeSingle(); if (!m) throw new HttpError(404, 'Not found');
  const { data, error } = await db.storage.from('media').createSignedUrl(m.storage_path, 60); if (error) throw error;
  await audit(req, 'admin.media_accessed', { file: m.file_name }, m.device_id); res.json({ url: data.signedUrl, expires_in: 60 });
}));
r.get('/security-events', wrap(async (_req, res) => { const { data } = await db.from('security_events').select('*').order('created_at', { ascending: false }).limit(200); res.json(data); }));
r.get('/audit-logs', wrap(async (_req, res) => { const { data } = await db.from('activity_logs').select('*').order('created_at', { ascending: false }).limit(300); res.json(data); }));

const { z } = await import('zod');
const remoteConfigSchema = z.object({
  version: z.literal(1),
  brand: z.object({
    name: z.string().trim().min(1).max(40),
    tagline: z.string().trim().max(100)
  }).strict(),
  messages: z.object({
    dashboardNotice: z.string().trim().max(240),
    supportMessage: z.string().trim().max(240)
  }).strict(),
  features: z.object({
    deviceStatus: z.boolean(),
    batteryStatus: z.boolean(),
    screenTimeSummaries: z.boolean(),
    locationSharing: z.boolean(),
    safeZones: z.boolean(),
    appUsageReports: z.boolean(),
    appRestrictions: z.boolean(),
    webFiltering: z.boolean(),
    activityAlerts: z.boolean(),
    selectedFileSharing: z.boolean(),
    liveCamera: z.literal(false),
    liveMicrophone: z.literal(false),
    screenMirroring: z.literal(false)
  }).strict()
}).strict();

r.get('/app-config', wrap(async (_req, res) => {
  const { data, error } = await db.from('app_remote_config')
    .select('config,updated_at,updated_by').eq('id', 'global').maybeSingle();
  if (error) throw error;
  res.set('Cache-Control', 'no-store');
  res.json({ config: data?.config || null, updated_at: data?.updated_at || null, updated_by: data?.updated_by || null });
}));

r.put('/app-config', wrap(async (req, res) => {
  const config = remoteConfigSchema.parse(req.body);
  const { data, error } = await db.from('app_remote_config').upsert({
    id: 'global', config, updated_by: req.user.id, updated_at: new Date().toISOString()
  }, { onConflict: 'id' }).select('config,updated_at,updated_by').single();
  if (error) throw error;
  await audit(req, 'admin.remote_config_updated', { version: config.version });
  res.set('Cache-Control', 'no-store');
  res.json({ ok: true, ...data });
}));
