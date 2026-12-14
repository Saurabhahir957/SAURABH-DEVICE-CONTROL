import { Router } from 'express'; import { z } from 'zod';
import { db } from '../db.js'; import { wrap, requireAuth, requireAdmin, audit, HttpError } from '../middleware.js'; import { ONLINE_WINDOW_MS, isOnline } from '../lib/security.js';
import { endSignalSession } from '../signal.js';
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

r.post('/browser-consents/:id/sessions', wrap(async (req, res) => {
  const { kind } = z.object({ kind: z.enum(['camera','microphone']) }).parse(req.body);
  const now = new Date();
  const { data: c } = await db.from('browser_consents').select('id,status,allowed_until')
    .eq('id', req.params.id).maybeSingle();
  if (!c) throw new HttpError(404, 'Browser consent not found');
  if (c.status !== 'active' || new Date(c.allowed_until).getTime() <= now.getTime()) throw new HttpError(409, 'Browser consent is expired or revoked');
  const { data: active } = await db.from('browser_sessions').select('id').eq('consent_id', c.id).in('status', ['requested','approved','active']).maybeSingle();
  if (active) throw new HttpError(409, 'A browser assistance session is already pending or active');
  const expires = new Date(Math.min(new Date(c.allowed_until).getTime(), now.getTime() + 5 * 60_000)).toISOString();
  const { data, error } = await db.from('browser_sessions').insert({
    consent_id: c.id, admin_id: req.user.id, kind, status: 'requested', expires_at: expires
  }).select().single();
  if (error?.code === '23505') throw new HttpError(409, 'A browser assistance session is already pending or active');
  if (error) throw error;
  await audit(req, 'admin.browser_session_requested', { kind });
  res.status(201).json(data);
}));
r.get('/browser-sessions', wrap(async (req, res) => {
  const now = new Date().toISOString();
  await db.from('browser_sessions').update({ status: 'expired', ended_at: now, ended_by: 'system' })
    .in('status', ['requested','approved','active']).lte('expires_at', now);
  const { data, error } = await db.from('browser_sessions').select('id,consent_id,admin_id,kind,status,requested_at,approved_at,started_at,ended_at,expires_at')
    .order('requested_at', { ascending: false }).limit(200);
  if (error) throw error;
  res.json(data);
}));
r.post('/browser-sessions/:id/end', wrap(async (req, res) => {
  const now = new Date().toISOString();
  const { data: s } = await db.from('browser_sessions').select('id,status').eq('id', req.params.id).maybeSingle();
  if (!s) throw new HttpError(404, 'Browser session not found');
  if (['ended','denied','expired'].includes(s.status)) return res.json(s);
  const { data, error } = await db.from('browser_sessions').update({ status: 'ended', ended_at: now, ended_by: 'admin' }).eq('id', s.id).select().single();
  if (error) throw error;
  await endSignalSession(s.id);
  await audit(req, 'admin.browser_session_ended');
  res.json(data);
}));

// Browser-only consent sessions; the permanent link contains no user identity.
r.get('/browser-consents', wrap(async (req, res) => {
  await db.from('browser_consents').update({ status: 'expired' }).eq('status', 'active').lte('allowed_until', new Date().toISOString());
  const { data, error } = await db.from('browser_consents').select('id,device_name,status,allowed_until,permissions,created_at,last_seen_at,revoked_at')
    .order('created_at', { ascending: false }).limit(200);
  if (error) throw error;
  await audit(req, 'admin.browser_consents_listed');
  res.json(data);
}));
r.get('/browser-consents/:id', wrap(async (req, res) => {
  await db.from('browser_consents').update({ status: 'expired' }).eq('id', req.params.id).eq('status', 'active').lte('allowed_until', new Date().toISOString());
  const { data: c, error } = await db.from('browser_consents').select('id,device_name,status,allowed_until,permissions,created_at,last_seen_at,revoked_at')
    .eq('id', req.params.id).maybeSingle();
  if (error) throw error;
  if (!c) throw new HttpError(404, 'Consent session not found');
  const { data: media } = c.permissions?.media ? await db.from('browser_media').select('id,file_name,mime_type,size_bytes,status,uploaded_at')
    .eq('consent_id', c.id).eq('status', 'synced').order('uploaded_at', { ascending: false }).limit(200) : { data: [] };
  const now = new Date().toISOString();
  await db.from('browser_sessions').update({ status: 'expired', ended_at: now, ended_by: 'system' })
    .eq('consent_id', c.id).in('status', ['requested','approved','active']).lte('expires_at', now);
  const { data: sessions } = await db.from('browser_sessions').select('id,kind,status,requested_at,approved_at,started_at,ended_at,expires_at')
    .eq('consent_id', c.id).order('requested_at', { ascending: false }).limit(30);
  await audit(req, 'admin.browser_consent_viewed');
  res.json({ ...c, media: media || [], sessions: sessions || [] });
}));
r.post('/browser-consents/:id/revoke', wrap(async (req, res) => {
  const now = new Date().toISOString();
  const { data: mediaFiles } = await db.from('browser_media').select('storage_path').eq('consent_id', req.params.id);
  const mediaPaths = (mediaFiles || []).map(f => f.storage_path);
  if (mediaPaths.length) {
    const { error: storageError } = await db.storage.from('media').remove(mediaPaths);
    if (storageError) throw storageError;
    const { error: deleteError } = await db.from('browser_media').delete().eq('consent_id', req.params.id);
    if (deleteError) throw deleteError;
  }
  const { data: activeSessions } = await db.from('browser_sessions').select('id').eq('consent_id', req.params.id).in('status', ['requested','approved','active']);
  await db.from('browser_sessions').update({ status: 'ended', ended_at: now, ended_by: 'admin' }).eq('consent_id', req.params.id).in('status', ['requested','approved','active']);
  for (const session of activeSessions || []) await endSignalSession(session.id);
  const { error } = await db.from('browser_consents').update({ status: 'revoked', revoked_at: now,
    permissions: { camera: false, microphone: false, location: false, media: false, location_data: null } }).eq('id', req.params.id);
  if (error) throw error;
  await audit(req, 'admin.browser_consent_revoked');
  res.json({ ok: true });
}));
r.get('/browser-media/:id/url', wrap(async (req, res) => {
  const { data: m } = await db.from('browser_media').select('storage_path,consent_id,file_name').eq('id', req.params.id).eq('status', 'synced').maybeSingle();
  if (!m) throw new HttpError(404, 'Media not found');
  const { data: c } = await db.from('browser_consents').select('status,allowed_until,permissions').eq('id', m.consent_id).maybeSingle();
  if (!c || c.status !== 'active' || !c.permissions?.media || new Date(c.allowed_until).getTime() <= Date.now()) throw new HttpError(403, 'User media consent has expired, been revoked or turned off');
  const { data, error } = await db.storage.from('media').createSignedUrl(m.storage_path, 60);
  if (error) throw error;
  await audit(req, 'admin.browser_media_accessed', { file: m.file_name });
  res.json({ url: data.signedUrl, expires_in: 60 });
}));

// Only user-synced media; 60s signed URL; every access logged.
r.get('/media/:id/url', wrap(async (req, res) => {
  const { data: m } = await db.from('media_files').select('*').eq('id', req.params.id).eq('status', 'synced').maybeSingle(); if (!m) throw new HttpError(404, 'Not found');
  const { data, error } = await db.storage.from('media').createSignedUrl(m.storage_path, 60); if (error) throw error;
  await audit(req, 'admin.media_accessed', { file: m.file_name }, m.device_id); res.json({ url: data.signedUrl, expires_in: 60 });
}));
r.get('/security-events', wrap(async (_req, res) => { const { data } = await db.from('security_events').select('*').order('created_at', { ascending: false }).limit(200); res.json(data); }));
r.get('/audit-logs', wrap(async (_req, res) => { const { data } = await db.from('activity_logs').select('*').order('created_at', { ascending: false }).limit(300); res.json(data); }));
