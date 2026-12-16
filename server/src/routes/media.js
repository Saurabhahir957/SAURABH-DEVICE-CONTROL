import { Router } from 'express'; import { z } from 'zod'; import { randomUUID } from 'node:crypto';
import { db } from '../db.js'; import { wrap, requireAuth, audit, ownDevice, HttpError } from '../middleware.js';
import { mimeAllowed, safeName } from '../lib/security.js'; import { config } from '../config.js';
export const r = Router(); r.use(requireAuth);
const ok = ({ data, error }) => { if (error) throw error; return data; };
const splitPath = (p) => ({ folder: p.split('/').slice(0, -1).join('/'), leaf: p.split('/').pop() });
// 1) App asks to upload one file. Only allowed if the user granted media permission and sync isn't paused/cancelled.
r.post('/authorize', wrap(async (req, res) => {
  const b = z.object({ device_id: z.string().uuid(), file_name: z.string().min(1).max(200), mime_type: z.string().max(100), size_bytes: z.number().int().positive() }).parse(req.body);
  const d = await ownDevice(req.user.id, b.device_id);
  if (!mimeAllowed(b.mime_type)) throw new HttpError(415, 'File type not allowed');
  if (b.size_bytes > config.maxUploadBytes) throw new HttpError(413, 'File too large');
  const p = ok(await db.from('device_permissions').select('status').eq('device_id', d.id).eq('permission', 'media').maybeSingle());
  if (!p || !['granted', 'limited'].includes(p.status)) throw new HttpError(403, 'Media permission not granted on device');
  const job = ok(await db.from('media_sync_jobs').select('id').eq('device_id', d.id).eq('status', 'running').maybeSingle());
  if (!job) throw new HttpError(409, 'No active user-started sync job');
  const path = `${req.user.id}/${d.id}/${randomUUID()}-${safeName(b.file_name)}`;
  const up = ok(await db.storage.from('media').createSignedUploadUrl(path));
  const row = ok(await db.from('media_files').insert({ user_id: req.user.id, device_id: d.id, storage_path: path, file_name: safeName(b.file_name), mime_type: b.mime_type.toLowerCase(), size_bytes: b.size_bytes }).select('id').single());
  res.status(201).json({ media_id: row.id, upload_url: up.signedUrl, token: up.token, path });
}));
r.post('/:id/complete', wrap(async (req, res) => {
  const m = ok(await db.from('media_files').select('*').eq('id', req.params.id).eq('user_id', req.user.id).eq('status', 'pending').maybeSingle());
  if (!m) throw new HttpError(404, 'Not found');
  const { folder, leaf } = splitPath(m.storage_path);
  const objects = ok(await db.storage.from('media').list(folder, { search: leaf }));
  // Exact name match: a prefix search alone could match a different object.
  const object = (objects || []).find(o => o.name === leaf);
  if (!object) throw new HttpError(409, 'Upload not found in storage');
  const storedSize = Number(object.metadata?.size);
  if (Number.isFinite(storedSize) && storedSize > config.maxUploadBytes) {
    await db.storage.from('media').remove([m.storage_path]); await db.from('media_files').delete().eq('id', m.id);
    throw new HttpError(413, 'Uploaded file is larger than allowed and was removed');
  }
  ok(await db.from('media_files').update({ status: 'synced', uploaded_at: new Date().toISOString() }).eq('id', m.id).eq('status', 'pending'));
  const j = ok(await db.from('media_sync_jobs').select('id,completed').eq('device_id', m.device_id).eq('status', 'running').maybeSingle());
  if (j) ok(await db.from('media_sync_jobs').update({ completed: j.completed + 1, updated_at: new Date().toISOString() }).eq('id', j.id));
  res.json({ ok: true });
}));
// Sync jobs: user-controlled start/pause/stop
r.post('/jobs', wrap(async (req, res) => {
  const b = z.object({ device_id: z.string().uuid(), total: z.number().int().min(0).max(100000) }).parse(req.body); await ownDevice(req.user.id, b.device_id);
  const data = ok(await db.from('media_sync_jobs').insert({ ...b, user_id: req.user.id }).select().single());
  await audit(req, 'media.sync_started', { total: b.total }, b.device_id); res.status(201).json(data);
}));
r.patch('/jobs/:id', wrap(async (req, res) => {
  const { status } = z.object({ status: z.enum(['running', 'paused', 'cancelled', 'completed']) }).parse(req.body);
  const data = ok(await db.from('media_sync_jobs').update({ status, updated_at: new Date().toISOString() }).eq('id', req.params.id).eq('user_id', req.user.id).select().maybeSingle());
  if (!data) throw new HttpError(404, 'Not found'); await audit(req, `media.sync_${status}`, {}, data.device_id); res.json(data);
}));
r.get('/', wrap(async (req, res) => {
  const data = ok(await db.from('media_files').select('id,device_id,file_name,mime_type,size_bytes,status,uploaded_at').eq('user_id', req.user.id).order('created_at', { ascending: false }).limit(200));
  res.json(data || []);
}));
r.get('/:id/url', wrap(async (req, res) => {
  const m = ok(await db.from('media_files').select('storage_path').eq('id', req.params.id).eq('user_id', req.user.id).eq('status', 'synced').maybeSingle());
  if (!m) throw new HttpError(404, 'Not found');
  const data = ok(await db.storage.from('media').createSignedUrl(m.storage_path, 60)); res.set('Cache-Control', 'no-store'); res.json({ url: data.signedUrl });
}));
r.delete('/:id', wrap(async (req, res) => {
  const m = ok(await db.from('media_files').select('*').eq('id', req.params.id).eq('user_id', req.user.id).maybeSingle());
  if (!m) throw new HttpError(404, 'Not found');
  ok(await db.storage.from('media').remove([m.storage_path])); ok(await db.from('media_files').delete().eq('id', m.id));
  await audit(req, 'media.deleted', { file: m.file_name }, m.device_id); res.json({ ok: true });
}));
