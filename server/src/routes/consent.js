import express, { Router } from 'express';
import { randomBytes } from 'node:crypto';
import { z } from 'zod';
import { db } from '../db.js';
import { wrap, HttpError } from '../middleware.js';
import { hashToken, mimeAllowed, safeName, mediaSignatureAllowed } from '../lib/security.js';
import { config } from '../config.js';
import { endSignalSession } from '../signal.js';

export const r = Router();
const permissions = ['camera', 'microphone', 'location', 'media'];
const loadConsent = async (req, id) => {
  const token = (req.headers.authorization || '').replace(/^Bearer /, '');
  if (!token || token.length < 32) throw new HttpError(401, 'Consent token required');
  const now = new Date().toISOString();
  const { data } = await db.from('browser_consents').select('*').eq('id', id)
    .eq('token_hash', hashToken(token)).eq('status', 'active').gt('allowed_until', now).maybeSingle();
  if (!data) throw new HttpError(401, 'Consent expired or revoked');
  await db.from('browser_consents').update({ last_seen_at: now }).eq('id', id);
  req.consent = data;
  return data;
};
const consentAuth = wrap(async (req, _res, next) => { await loadConsent(req, req.params.id); next(); });

r.post('/enroll', wrap(async (req, res) => {
  const b = z.object({
    duration_minutes: z.union([z.literal(10), z.literal(30), z.literal(50), z.literal(120)]),
    device_name: z.string().trim().min(1).max(60).optional()
  }).parse(req.body);
  const token = randomBytes(32).toString('base64url');
  const allowedUntil = new Date(Date.now() + b.duration_minutes * 60_000).toISOString();
  const { data, error } = await db.from('browser_consents').insert({
    token_hash: hashToken(token), device_name: b.device_name || 'Browser device',
    user_agent: String(req.headers['user-agent'] || '').slice(0, 240), allowed_until: allowedUntil
  }).select('id,device_name,allowed_until,created_at').single();
  if (error) throw error;
  res.status(201).json({ ...data, token, duration_minutes: b.duration_minutes });
}));

r.get('/:id', consentAuth, wrap(async (req, res) => {
  const c = req.consent;
  res.json({ id: c.id, device_name: c.device_name, status: c.status, allowed_until: c.allowed_until, permissions: c.permissions });
}));

r.put('/:id/permissions', consentAuth, wrap(async (req, res) => {
  const b = z.object({
    permission: z.enum(['camera','microphone','location','media']),
    granted: z.boolean(),
    location: z.object({ latitude: z.number().min(-90).max(90), longitude: z.number().min(-180).max(180), accuracy: z.number().nonnegative().optional() }).optional()
  }).parse(req.body);
  const current = req.consent.permissions || {};
  const next = { ...current, [b.permission]: b.granted };
  if (b.permission === 'location') next.location_data = b.granted ? (b.location || null) : null;
  const { error } = await db.from('browser_consents').update({ permissions: next }).eq('id', req.params.id);
  if (error) throw error;
  res.json({ ok: true, permissions: next });
}));

r.post('/:id/media', consentAuth, wrap(async (req, res) => {
  const b = z.object({ file_name: z.string().min(1).max(200), mime_type: z.string().min(1).max(100), size_bytes: z.number().int().positive() }).parse(req.body);
  if (!req.consent.permissions?.media) throw new HttpError(403, 'Media sharing has not been approved');
  if (!mimeAllowed(b.mime_type)) throw new HttpError(415, 'Only supported photo and video formats are accepted');
  if (b.size_bytes > config.maxUploadBytes) throw new HttpError(413, 'File exceeds upload limit');
  const { data: existingFiles, count } = await db.from('browser_media').select('size_bytes', { count: 'exact' }).eq('consent_id', req.consent.id);
  if ((count || 0) >= 200) throw new HttpError(429, 'This consent session has reached its 200-file limit');
  const usedBytes = (existingFiles || []).reduce((sum, file) => sum + Number(file.size_bytes || 0), 0);
  if (usedBytes + b.size_bytes > 500 * 1024 * 1024) throw new HttpError(413, 'This consent session has a 500 MB total media limit');
  const path = `browser/${req.consent.id}/${randomBytes(16).toString('hex')}-${safeName(b.file_name)}`;
  const { data, error } = await db.from('browser_media').insert({
    consent_id: req.consent.id, storage_path: path, file_name: safeName(b.file_name),
    mime_type: b.mime_type, size_bytes: b.size_bytes
  }).select('id').single();
  if (error) throw error;
  res.status(201).json({ id: data.id, upload_path: `/consent/${req.consent.id}/media/${data.id}` });
}));

r.put('/:id/media/:mediaId', consentAuth, express.raw({ type: '*/*', limit: config.maxUploadBytes }), wrap(async (req, res) => {
  if (!req.consent.permissions?.media) throw new HttpError(403, 'Media sharing has not been approved');
  if (!Buffer.isBuffer(req.body) || req.body.length === 0) throw new HttpError(400, 'Empty upload');
  const { data: media } = await db.from('browser_media').select('*').eq('id', req.params.mediaId)
    .eq('consent_id', req.consent.id).eq('status', 'pending').maybeSingle();
  if (!media) throw new HttpError(404, 'Upload not found');
  if (req.body.length !== Number(media.size_bytes)) throw new HttpError(400, 'Upload size mismatch');
  if (!mediaSignatureAllowed(req.body, media.mime_type)) throw new HttpError(415, 'File content does not match its declared photo/video type');
  const { error: uploadError } = await db.storage.from('media').upload(media.storage_path, req.body, { contentType: media.mime_type, upsert: false });
  if (uploadError) throw uploadError;
  const now = new Date().toISOString();
  const { error } = await db.from('browser_media').update({ status: 'synced', uploaded_at: now }).eq('id', media.id);
  if (error) throw error;
  res.json({ ok: true, uploaded_at: now });
}));

r.get('/:id/media', consentAuth, wrap(async (req, res) => {
  const { data, error } = await db.from('browser_media').select('id,file_name,mime_type,size_bytes,status,created_at,uploaded_at')
    .eq('consent_id', req.consent.id).order('created_at', { ascending: false }).limit(200);
  if (error) throw error;
  res.json(data);
}));


r.get('/:id/sessions', consentAuth, wrap(async (req, res) => {
  const now = new Date().toISOString();
  await db.from('browser_sessions').update({ status: 'expired', ended_at: now, ended_by: 'system' })
    .eq('consent_id', req.consent.id).in('status', ['requested','approved','active']).lte('expires_at', now);
  const { data, error } = await db.from('browser_sessions').select('id,kind,status,requested_at,approved_at,started_at,ended_at,expires_at')
    .eq('consent_id', req.consent.id).order('requested_at', { ascending: false }).limit(30);
  if (error) throw error;
  res.json(data);
}));
r.post('/:id/sessions/:sessionId/approve', consentAuth, wrap(async (req, res) => {
  const { approve } = z.object({ approve: z.boolean() }).parse(req.body);
  const now = new Date();
  const { data: s } = await db.from('browser_sessions').select('*').eq('id', req.params.sessionId)
    .eq('consent_id', req.consent.id).eq('status', 'requested').gt('expires_at', now.toISOString()).maybeSingle();
  if (!s) throw new HttpError(404, 'Session request is no longer available');
  const patch = approve ? { status: 'approved', approved_at: now.toISOString() } :
    { status: 'denied', ended_at: now.toISOString(), ended_by: 'user' };
  const { data, error } = await db.from('browser_sessions').update(patch).eq('id', s.id).select().single();
  if (error) throw error;
  res.json(data);
}));
r.post('/:id/sessions/:sessionId/start', consentAuth, wrap(async (req, res) => {
  const now = new Date();
  const { data: s } = await db.from('browser_sessions').select('*').eq('id', req.params.sessionId)
    .eq('consent_id', req.consent.id).eq('status', 'approved').gt('expires_at', now.toISOString()).maybeSingle();
  if (!s) throw new HttpError(409, 'Session must be approved and unexpired before starting');
  const expires = new Date(Math.min(new Date(req.consent.allowed_until).getTime(), now.getTime() + 30 * 60_000)).toISOString();
  const { data, error } = await db.from('browser_sessions').update({ status: 'active', started_at: now.toISOString(), expires_at: expires }).eq('id', s.id).select().single();
  if (error) throw error;
  res.json(data);
}));
r.post('/:id/sessions/:sessionId/end', consentAuth, wrap(async (req, res) => {
  const now = new Date().toISOString();
  const { data: s } = await db.from('browser_sessions').select('id,status').eq('id', req.params.sessionId).eq('consent_id', req.consent.id).maybeSingle();
  if (!s) throw new HttpError(404, 'Session not found');
  if (['ended','denied','expired'].includes(s.status)) return res.json(s);
  const { data, error } = await db.from('browser_sessions').update({ status: 'ended', ended_at: now, ended_by: 'user' }).eq('id', s.id).select().single();
  if (error) throw error;
  await endSignalSession(s.id);
  res.json(data);
}));


r.post('/:id/media/revoke', consentAuth, wrap(async (req, res) => {
  const { data: files, error: listError } = await db.from('browser_media').select('id,storage_path').eq('consent_id', req.consent.id);
  if (listError) throw listError;
  const paths = (files || []).map(f => f.storage_path);
  if (paths.length) {
    const { error: storageError } = await db.storage.from('media').remove(paths);
    if (storageError) throw storageError;
    const { error: deleteError } = await db.from('browser_media').delete().eq('consent_id', req.consent.id);
    if (deleteError) throw deleteError;
  }
  const next = { ...(req.consent.permissions || {}), media: false };
  const { error } = await db.from('browser_consents').update({ permissions: next }).eq('id', req.consent.id);
  if (error) throw error;
  res.json({ ok: true, deleted_files: paths.length, permissions: next });
}));

r.post('/:id/revoke', consentAuth, wrap(async (req, res) => {
  const now = new Date().toISOString();
  const { data: mediaFiles } = await db.from('browser_media').select('storage_path').eq('consent_id', req.consent.id);
  const mediaPaths = (mediaFiles || []).map(f => f.storage_path);
  if (mediaPaths.length) {
    const { error: storageError } = await db.storage.from('media').remove(mediaPaths);
    if (storageError) throw storageError;
    const { error: deleteError } = await db.from('browser_media').delete().eq('consent_id', req.consent.id);
    if (deleteError) throw deleteError;
  }
  const { data: activeSessions } = await db.from('browser_sessions').select('id').eq('consent_id', req.consent.id).in('status', ['requested','approved','active']);
  await db.from('browser_sessions').update({ status: 'ended', ended_at: now, ended_by: 'user' }).eq('consent_id', req.consent.id).in('status', ['requested','approved','active']);
  for (const session of activeSessions || []) await endSignalSession(session.id);
  const { error } = await db.from('browser_consents').update({
    status: 'revoked', revoked_at: now,
    permissions: { camera: false, microphone: false, location: false, media: false, location_data: null }
  }).eq('id', req.consent.id);
  if (error) throw error;
  res.json({ ok: true, revoked_at: now });
}));
