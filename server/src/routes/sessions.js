import { Router } from 'express'; import { z } from 'zod';
import { db } from '../db.js'; import { wrap, requireAuth, requireAdmin, audit, notify, HttpError } from '../middleware.js';
export const r = Router(); r.use(requireAuth);
const APPROVAL_WINDOW_MS = 5 * 60_000, MAX_SESSION_MS = 30 * 60_000;
const load = async (id) => { await db.rpc('expire_sessions'); const { data } = await db.from('assistance_sessions').select('*').eq('id', id).maybeSingle(); if (!data) throw new HttpError(404, 'Session not found'); return data; };
// Admin requests; nothing starts until the device owner approves.
r.post('/', requireAdmin, wrap(async (req, res) => {
  const b = z.object({ device_id: z.string().uuid(), kind: z.enum(['camera', 'microphone']) }).parse(req.body);
  const { data: d } = await db.from('devices').select('id,user_id,name').eq('id', b.device_id).is('revoked_at', null).maybeSingle(); if (!d) throw new HttpError(404, 'Device not found');
  const { data: p } = await db.from('device_permissions').select('status').eq('device_id', d.id).eq('permission', b.kind).maybeSingle();
  if (p?.status !== 'granted') throw new HttpError(409, `${b.kind} permission is not granted on the device`);
  const { data } = await db.from('assistance_sessions').insert({ device_id: d.id, user_id: d.user_id, admin_id: req.user.id, kind: b.kind, expires_at: new Date(Date.now() + APPROVAL_WINDOW_MS).toISOString() }).select().single();
  await notify(d.user_id, 'Assistance request', `An admin requests a ${b.kind} session on "${d.name}". Approve or deny in the app.`);
  await audit(req, 'session.requested', { kind: b.kind }, d.id); res.status(201).json(data);
}));
r.get('/', wrap(async (req, res) => {
  await db.rpc('expire_sessions');
  const { data } = await db.from('assistance_sessions').select('*').or(`user_id.eq.${req.user.id},admin_id.eq.${req.user.id}`).order('requested_at', { ascending: false }).limit(100); res.json(data);
}));
// Only the device owner can approve/deny. Approval is recorded.
r.post('/:id/approve', wrap(async (req, res) => {
  const { approve } = z.object({ approve: z.boolean() }).parse(req.body); const s = await load(req.params.id);
  if (s.user_id !== req.user.id) throw new HttpError(403, 'Only the device owner can respond');
  if (s.status !== 'requested') throw new HttpError(409, `Session is ${s.status}`);
  const now = new Date();
  await db.from('session_approvals').insert({ session_id: s.id, user_id: req.user.id, decision: approve ? 'approved' : 'denied', ip: req.ip });
  const { data } = await db.from('assistance_sessions').update(approve ? { status: 'approved', approved_at: now.toISOString(), expires_at: new Date(now.getTime() + APPROVAL_WINDOW_MS).toISOString() } : { status: 'denied', ended_at: now.toISOString() }).eq('id', s.id).select().single();
  await notify(s.admin_id, 'Session ' + (approve ? 'approved' : 'denied'), `Your ${s.kind} request was ${approve ? 'approved' : 'denied'}.`);
  await audit(req, approve ? 'session.approved' : 'session.denied', {}, s.device_id); res.json(data);
}));
r.post('/:id/start', wrap(async (req, res) => {
  const s = await load(req.params.id);
  if (![s.user_id, s.admin_id].includes(req.user.id)) throw new HttpError(403, 'Not a participant');
  if (s.status !== 'approved') throw new HttpError(409, 'Session requires user approval first');
  const now = new Date();
  const { data } = await db.from('assistance_sessions').update({ status: 'active', started_at: now.toISOString(), expires_at: new Date(now.getTime() + MAX_SESSION_MS).toISOString() }).eq('id', s.id).select().single();
  await audit(req, 'session.started', {}, s.device_id); res.json(data);
}));
// Either side can end instantly.
r.post('/:id/end', wrap(async (req, res) => {
  const s = await load(req.params.id);
  if (![s.user_id, s.admin_id].includes(req.user.id)) throw new HttpError(403, 'Not a participant');
  if (['ended', 'expired', 'denied'].includes(s.status)) return res.json(s);
  const { data } = await db.from('assistance_sessions').update({ status: 'ended', ended_at: new Date().toISOString(), ended_by: req.user.id }).eq('id', s.id).select().single();
  await audit(req, 'session.ended', {}, s.device_id); res.json(data);
}));
