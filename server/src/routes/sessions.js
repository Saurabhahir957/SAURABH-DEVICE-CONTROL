import { Router } from 'express'; import { z } from 'zod';
import { db } from '../db.js'; import { wrap, requireAuth, audit, notify, HttpError } from '../middleware.js';
import { cameraSignalSchema, isSessionParticipant } from '../lib/camera-signals.js';
export const r = Router(); r.use(requireAuth);
const APPROVAL_WINDOW_MS = 5 * 60_000, MAX_SESSION_MS = 30 * 60_000;
const ok = ({ data, error }) => { if (error) throw error; return data; };
const expire = async () => { const { error } = await db.rpc('expire_sessions'); if (error) throw error; };
const load = async (id) => {
  z.string().uuid().parse(id); await expire();
  const data = ok(await db.from('assistance_sessions').select('*').eq('id', id).maybeSingle());
  if (!data) throw new HttpError(404, 'Session not found'); return data;
};
// A linked parent may request a temporary camera session. The child must approve it.
r.post('/', wrap(async (req, res) => {
  const b = z.object({ device_id: z.string().uuid(), kind: z.literal('camera') }).parse(req.body);
  const d = ok(await db.from('devices').select('id,user_id,name').eq('id', b.device_id).is('revoked_at', null).maybeSingle());
  if (!d) throw new HttpError(404, 'Device not found');
  const link = ok(await db.from('family_links').select('id')
    .eq('parent_user_id', req.user.id).eq('child_user_id', d.user_id).eq('status', 'active').maybeSingle());
  if (!link) throw new HttpError(404, 'Active family link not found');
  const open = ok(await db.from('assistance_sessions').select('id').eq('device_id', d.id)
    .in('status', ['requested', 'approved', 'active']).limit(1));
  if (open?.length) throw new HttpError(409, 'This device already has an open session');
  const data = ok(await db.from('assistance_sessions').insert({
    device_id: d.id, user_id: d.user_id, admin_id: req.user.id, kind: 'camera',
    expires_at: new Date(Date.now() + APPROVAL_WINDOW_MS).toISOString()
  }).select().single());
  await notify(d.user_id, 'Camera sharing request', `Your parent requested a temporary camera session on "${d.name}". Open SDC Child Guardian to accept or decline.`);
  await audit(req, 'session.requested', { kind: 'camera', family_link_id: link.id }, d.id);
  res.status(201).json(data);
}));
r.get('/', wrap(async (req, res) => {
  await expire();
  const data = ok(await db.from('assistance_sessions').select('*').or(`user_id.eq.${req.user.id},admin_id.eq.${req.user.id}`).order('requested_at', { ascending: false }).limit(100));
  res.json(data || []);
}));
// Only the device owner can approve/deny. Approval is recorded.
r.post('/:id/approve', wrap(async (req, res) => {
  const { approve } = z.object({ approve: z.boolean() }).parse(req.body); const s = await load(req.params.id);
  if (s.user_id !== req.user.id) throw new HttpError(403, 'Only the device owner can respond');
  if (s.status !== 'requested') throw new HttpError(409, `Session is ${s.status}`);
  const now = new Date();
  const data = ok(await db.from('assistance_sessions').update(approve ? { status: 'approved', approved_at: now.toISOString(), expires_at: new Date(now.getTime() + APPROVAL_WINDOW_MS).toISOString() } : { status: 'denied', ended_at: now.toISOString() })
    .eq('id', s.id).eq('status', 'requested').select().maybeSingle());
  if (!data) throw new HttpError(409, 'Session was already answered');
  ok(await db.from('session_approvals').insert({ session_id: s.id, user_id: req.user.id, decision: approve ? 'approved' : 'denied', ip: req.ip }));
  await notify(s.admin_id, 'Session ' + (approve ? 'approved' : 'denied'), `Your ${s.kind} request was ${approve ? 'approved' : 'denied'}.`);
  await audit(req, approve ? 'session.approved' : 'session.denied', {}, s.device_id); res.json(data);
}));
r.post('/:id/start', wrap(async (req, res) => {
  const s = await load(req.params.id);
  if (req.user.id !== s.admin_id) throw new HttpError(403, 'Only the requester can start an approved session');
  if (s.status !== 'approved') throw new HttpError(409, 'Session requires device-owner approval first');
  if (s.kind === 'camera') {
    const permission = ok(await db.from('device_permissions').select('status')
      .eq('device_id', s.device_id).eq('permission', 'camera').maybeSingle());
    if (permission?.status !== 'granted') throw new HttpError(409, 'The child must grant Android camera permission after accepting the request');
  }
  const now = new Date();
  const data = ok(await db.from('assistance_sessions').update({ status: 'active', started_at: now.toISOString(), expires_at: new Date(now.getTime() + MAX_SESSION_MS).toISOString() })
    .eq('id', s.id).eq('status', 'approved').select().maybeSingle());
  if (!data) throw new HttpError(409, 'Session is no longer approved');
  await audit(req, 'session.started', {}, s.device_id); res.json(data);
}));
// Either side can end instantly.
r.post('/:id/end', wrap(async (req, res) => {
  const s = await load(req.params.id);
  if (![s.user_id, s.admin_id].includes(req.user.id)) throw new HttpError(403, 'Not a participant');
  if (['ended', 'expired', 'denied'].includes(s.status)) return res.json(s);
  const data = ok(await db.from('assistance_sessions').update({ status: 'ended', ended_at: new Date().toISOString(), ended_by: req.user.id }).eq('id', s.id).select().single());
  await db.from('camera_session_signals').delete().eq('session_id', s.id);
  await audit(req, 'session.ended', {}, s.device_id); res.json(data);
}));

// Exchange only SDP/ICE metadata between the two authenticated session participants.
r.post('/:id/signals', wrap(async (req, res) => {
  const s = await load(req.params.id);
  if (!isSessionParticipant(s, req.user.id)) throw new HttpError(403, 'Not a session participant');
  if (s.kind !== 'camera' || s.status !== 'active') throw new HttpError(409, 'Camera session is not active');
  const body = cameraSignalSchema.parse(req.body);
  const recipient = req.user.id === s.user_id ? s.admin_id : s.user_id;
  const data = ok(await db.from('camera_session_signals').insert({
    session_id: s.id, sender_id: req.user.id, recipient_id: recipient,
    signal_type: body.type, payload: body.payload
  }).select('id,signal_type,payload,created_at').single());
  await audit(req, 'camera.signal_sent', { signal_type: body.type }, s.device_id);
  res.status(201).json(data);
}));

r.get('/:id/signals', wrap(async (req, res) => {
  const s = await load(req.params.id);
  if (!isSessionParticipant(s, req.user.id)) throw new HttpError(403, 'Not a session participant');
  if (s.kind !== 'camera') throw new HttpError(409, 'Not a camera session');
  if (s.status !== 'active') {
    await db.from('camera_session_signals').delete().eq('session_id', s.id);
    res.set('Cache-Control', 'no-store'); return res.json([]);
  }
  const after = req.query.after ? z.string().datetime().parse(req.query.after) : new Date(Date.now() - 60_000).toISOString();
  const data = ok(await db.from('camera_session_signals').select('id,signal_type,payload,created_at')
    .eq('session_id', s.id).eq('recipient_id', req.user.id).gte('created_at', after)
    .order('created_at', { ascending: true }).limit(100));
  res.set('Cache-Control', 'no-store');
  res.json(data || []);
}));

r.get('/:id/ice-config', wrap(async (req, res) => {
  const s = await load(req.params.id);
  if (!isSessionParticipant(s, req.user.id)) throw new HttpError(403, 'Not a session participant');
  if (s.kind !== 'camera' || s.status !== 'active') throw new HttpError(409, 'Camera session is not active');
  const iceServers = [{ urls: ['stun:stun.l.google.com:19302'] }];
  const turnUrls = (process.env.TURN_URLS || '').split(',').map(v => v.trim()).filter(Boolean);
  if (turnUrls.length && process.env.TURN_USERNAME && process.env.TURN_CREDENTIAL) {
    iceServers.push({ urls: turnUrls, username: process.env.TURN_USERNAME, credential: process.env.TURN_CREDENTIAL });
  }
  res.set('Cache-Control', 'no-store');
  res.json({ iceServers, turnConfigured: iceServers.length > 1 });
}));
