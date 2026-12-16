import { Router } from 'express';
import { randomBytes, createHash, timingSafeEqual } from 'node:crypto';
import { z } from 'zod';
import { db } from '../db.js';
import { wrap, requireOwnerInstall, HttpError } from '../middleware.js';
import { safeName } from '../lib/security.js';

export const r = Router();
const hash = (value) => createHash('sha256').update(value).digest('hex');
const capabilities = ['location_once', 'selected_media', 'camera_live', 'microphone_live'];
const capabilitySchema = z.array(z.enum(capabilities)).min(1).max(4);


r.post('/enroll', wrap(async (req, res) => {
  const body = z.object({
    setup_secret: z.string().min(24).max(256),
    label: z.string().trim().min(1).max(60).optional()
  }).parse(req.body);
  const expected = process.env.SDC_ENROLLMENT_SECRET || '';
  if (expected.length < 32) throw new HttpError(503, 'Owner enrollment is not configured on the server');
  const supplied = Buffer.from(body.setup_secret);
  const configured = Buffer.from(expected);
  if (supplied.length !== configured.length || !timingSafeEqual(supplied, configured)) throw new HttpError(403, 'Invalid setup code');
  const token = randomBytes(32).toString('base64url');
  const { data, error } = await db.from('owner_installations').insert({
    token_hash: hash(token), label: body.label || 'My SDC owner app'
  }).select('id,label').single();
  if (error?.code === '23505' && String(error.message || '').includes('owner_installation_limit_reached')) {
    throw new HttpError(409, 'Maximum of 3 active owner phones reached. Revoke an existing owner phone before enrolling another.');
  }
  if (error?.code === '23505') throw new HttpError(409, 'This owner phone is already enrolled.');
  if (error) throw error;
  res.status(201).json({ owner_install_id: data.id, owner_token: token, label: data.label });
}));

r.post('/', requireOwnerInstall, wrap(async (req, res) => {
  const body = z.object({
    purpose: z.string().trim().min(5).max(180),
    requested: capabilitySchema,
    duration_minutes: z.number().int().min(1).max(30)
  }).parse(req.body);
  const token = randomBytes(32).toString('base64url');
  const expiresAt = new Date(Date.now() + 15 * 60_000).toISOString();
  const { data, error } = await db.from('consent_requests').insert({
    owner_install_id: req.ownerInstall.id, owner_label: req.ownerInstall.label,
    token_hash: hash(token), purpose: body.purpose, requested: [...new Set(body.requested)],
    duration_minutes: body.duration_minutes, expires_at: expiresAt
  }).select('id,expires_at').single();
  if (error) throw error;
  res.status(201).json({ id: data.id, token, expires_at: data.expires_at, ...(process.env.PUBLIC_WEB_URL ? { url: `${process.env.PUBLIC_WEB_URL.replace(/\/$/, '')}/#/consent/${token}` } : {}) });
}));

r.get('/mine', requireOwnerInstall, wrap(async (req, res) => {
  const { data, error } = await db.from('consent_requests')
    .select('id,purpose,requested,duration_minutes,status,created_at,expires_at,decided_at,approved,shared_location,location_shared_at,device_context')
    .eq('owner_install_id', req.ownerInstall.id).order('created_at', { ascending: false }).limit(50);
  if (error) throw error;
  res.json(data || []);
}));

r.get('/mine/:id/media', requireOwnerInstall, wrap(async (req, res) => {
  const { data: request, error: requestError } = await db.from('consent_requests').select('id,status,expires_at')
    .eq('id', req.params.id).eq('owner_install_id', req.ownerInstall.id).maybeSingle();
  if (requestError) throw requestError;
  if (!request) throw new HttpError(404, 'Consent request not found');
  if (request.status !== 'approved' || new Date(request.expires_at).getTime() <= Date.now()) {
    throw new HttpError(403, 'Consent is not active; shared files are unavailable');
  }
  const { data: files, error } = await db.from('consent_shared_files').select('id,file_name,mime_type,size_bytes,status,uploaded_at,storage_path')
    .eq('consent_request_id', request.id).eq('status', 'uploaded').order('created_at', { ascending: false });
  if (error) throw error;
  const result = await Promise.all((files || []).map(async file => {
    const { data, error: urlError } = await db.storage.from('consent-media').createSignedUrl(file.storage_path, 60);
    if (urlError) throw urlError;
    return { id: file.id, file_name: file.file_name, mime_type: file.mime_type, size_bytes: file.size_bytes, uploaded_at: file.uploaded_at, url: data.signedUrl };
  }));
  res.set('Cache-Control', 'no-store');
  res.json(result);
}));

r.get('/:token', wrap(async (req, res) => {
  if (!/^[A-Za-z0-9_-]{40,60}$/.test(req.params.token)) throw new HttpError(404, 'Consent request not found');
  const { data, error } = await db.from('consent_requests')
    .select('owner_label,purpose,requested,duration_minutes,status,expires_at')
    .eq('token_hash', hash(req.params.token)).maybeSingle();
  if (error) throw error;
  if (!data || new Date(data.expires_at).getTime() <= Date.now() || data.status !== 'pending') throw new HttpError(410, 'This consent link has expired or was already answered');
  res.set('Cache-Control', 'no-store');
  res.json(data);
}));

r.post('/:token/media/authorize', wrap(async (req, res) => {
  if (!/^[A-Za-z0-9_-]{40,60}$/.test(req.params.token)) throw new HttpError(404, 'Consent request not found');
  const body = z.object({ file_name: z.string().trim().min(1).max(120), mime_type: z.enum(['image/jpeg','image/png','image/webp','application/pdf']), size_bytes: z.number().int().positive().max(10 * 1024 * 1024) }).parse(req.body);
  const { data: row, error } = await db.from('consent_requests').select('id,requested,approved,status,expires_at')
    .eq('token_hash', hash(req.params.token)).maybeSingle();
  if (error) throw error;
  if (!row || row.status !== 'approved' || !row.requested.includes('selected_media') || !row.approved.includes('selected_media') || new Date(row.expires_at).getTime() <= Date.now()) {
    throw new HttpError(403, 'Selected-file sharing was not approved or this request has expired');
  }
  const path = `${row.id}/${randomBytes(16).toString('hex')}-${safeName(body.file_name)}`;
  const { data: signed, error: signError } = await db.storage.from('consent-media').createSignedUploadUrl(path);
  if (signError) throw signError;
  const { data: file, error: insertError } = await db.from('consent_shared_files').insert({
    consent_request_id: row.id, storage_path: path, file_name: safeName(body.file_name),
    mime_type: body.mime_type, size_bytes: body.size_bytes
  }).select('id').single();
  if (insertError) throw insertError;
  res.set('Cache-Control', 'no-store');
  res.status(201).json({ id: file.id, upload_url: signed.signedUrl, token: signed.token, path });
}));

r.post('/:token/media/:id/complete', wrap(async (req, res) => {
  if (!/^[A-Za-z0-9_-]{40,60}$/.test(req.params.token)) throw new HttpError(404, 'Consent request not found');
  const { data: row, error } = await db.from('consent_requests').select('id,approved,status,expires_at')
    .eq('token_hash', hash(req.params.token)).maybeSingle();
  if (error) throw error;
  if (!row || row.status !== 'approved' || !row.approved.includes('selected_media') || new Date(row.expires_at).getTime() <= Date.now()) throw new HttpError(403, 'Sharing permission is no longer active');
  const { data: file } = await db.from('consent_shared_files').select('id,storage_path')
    .eq('id', req.params.id).eq('consent_request_id', row.id).eq('status', 'pending').maybeSingle();
  if (!file) throw new HttpError(404, 'Upload record not found');
  const folder = file.storage_path.split('/').slice(0, -1).join('/');
  const leaf = file.storage_path.split('/').pop();
  const { data: objects, error: listError } = await db.storage.from('consent-media').list(folder, { search: leaf });
  if (listError) throw listError;
  if (!objects?.some(item => item.name === leaf)) throw new HttpError(409, 'File upload was not found');
  const now = new Date().toISOString();
  const { error: updateError } = await db.from('consent_shared_files').update({ status: 'uploaded', uploaded_at: now }).eq('id', file.id).eq('status', 'pending');
  if (updateError) throw updateError;
  res.set('Cache-Control', 'no-store');
  res.json({ ok: true, uploaded_at: now });
}));

r.post('/:token/location', wrap(async (req, res) => {
  if (!/^[A-Za-z0-9_-]{40,60}$/.test(req.params.token)) throw new HttpError(404, 'Consent request not found');
  const body = z.object({
    latitude: z.number().min(-90).max(90),
    longitude: z.number().min(-180).max(180),
    accuracy_m: z.number().positive().max(100000).optional()
  }).parse(req.body);
  const { data: row, error } = await db.from('consent_requests')
    .select('id,requested,approved,status,expires_at')
    .eq('token_hash', hash(req.params.token)).maybeSingle();
  if (error) throw error;
  if (!row || row.status !== 'approved' || !row.requested.includes('location_once') || !row.approved.includes('location_once') || new Date(row.expires_at).getTime() <= Date.now()) {
    throw new HttpError(403, 'Location sharing was not approved or this request has expired');
  }
  const sharedAt = new Date().toISOString();
  const { data: saved, error: saveError } = await db.from('consent_requests').update({
    shared_location: { latitude: body.latitude, longitude: body.longitude, accuracy_m: body.accuracy_m ?? null },
    location_shared_at: sharedAt
  }).eq('id', row.id).eq('status', 'approved').is('location_shared_at', null).select('id').maybeSingle();
  if (saveError) throw saveError;
  if (!saved) throw new HttpError(409, 'A location was already shared for this request.');
  res.set('Cache-Control', 'no-store');
  res.json({ ok: true, shared_at: sharedAt, message: 'Your one-time location was shared with the requesting owner.' });
}));

r.post('/:token/respond', wrap(async (req, res) => {
  if (!/^[A-Za-z0-9_-]{40,60}$/.test(req.params.token)) throw new HttpError(404, 'Consent request not found');
  const body = z.object({ decision: z.enum(['approved','denied']), approved: z.array(z.enum(capabilities)).max(4).optional(), device_context: z.object({ device_type: z.string().max(20), os: z.string().max(30), browser: z.string().max(30), language: z.string().max(20) }).optional() })
    .refine(v => v.decision === 'denied' || (v.approved?.length || 0) > 0, 'Select at least one permission to approve').parse(req.body);
  const tokenHash = hash(req.params.token);
  const { data: current, error: lookupError } = await db.from('consent_requests').select('id,requested,duration_minutes')
    .eq('token_hash', tokenHash).eq('status', 'pending').gt('expires_at', new Date().toISOString()).maybeSingle();
  if (lookupError) throw lookupError;
  if (!current) throw new HttpError(410, 'This consent link has expired or was already answered');
  const approved = body.decision === 'approved' ? [...new Set(body.approved || [])] : [];
  const decidedAt = new Date();
  if (approved.some(value => !current.requested.includes(value))) throw new HttpError(400, 'A permission was not included in this request');
  const { data, error } = await db.from('consent_requests').update({
    status: body.decision, approved, device_context: body.decision === 'approved' ? (body.device_context || null) : null, decided_at: decidedAt.toISOString(),
    // Approved access lasts the duration the person agreed to, starting now.
    ...(body.decision === 'approved' ? { expires_at: new Date(decidedAt.getTime() + current.duration_minutes * 60_000).toISOString() } : {})
  }).eq('id', current.id).eq('status', 'pending')
    .gt('expires_at', new Date().toISOString()).select('id,status,approved').maybeSingle();
  if (error) throw error;
  if (!data) throw new HttpError(410, 'This consent link has expired or was already answered');
  res.set('Cache-Control', 'no-store');
  res.json({ ok: true, status: data.status, approved: data.approved });
}));

r.post('/:id/revoke', requireOwnerInstall, wrap(async (req, res) => {
  const { data, error } = await db.from('consent_requests').update({
    status: 'revoked', decided_at: new Date().toISOString(),
    shared_location: null, location_shared_at: null
  }).eq('id', req.params.id).eq('owner_install_id', req.ownerInstall.id).in('status', ['pending','approved'])
    .select('id,status').maybeSingle();
  if (error) throw error;
  if (!data) throw new HttpError(404, 'Consent request not found or already closed');

  // Revoke first, then remove stored recipient uploads. Even if storage cleanup
  // fails, the owner media endpoint refuses access to a revoked request.
  const { data: files, error: listError } = await db.from('consent_shared_files')
    .select('id,storage_path').eq('consent_request_id', data.id);
  if (listError) throw listError;
  const paths = (files || []).map(file => file.storage_path);
  if (paths.length) {
    const { error: storageError } = await db.storage.from('consent-media').remove(paths);
    if (storageError) throw storageError;
    const { error: deleteError } = await db.from('consent_shared_files').delete().eq('consent_request_id', data.id);
    if (deleteError) throw deleteError;
  }
  res.set('Cache-Control', 'no-store');
  res.json({ ok: true, status: data.status, shared_data_cleared: true });
}));
