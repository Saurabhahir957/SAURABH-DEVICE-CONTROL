import { Router } from 'express'; import { z } from 'zod';
import { db } from '../db.js'; import { wrap, requireAuth, audit, HttpError } from '../middleware.js';
import { childIsStrict } from './guardian.js';
export const r = Router(); r.use(requireAuth);
r.get('/', wrap(async (req, res) => {
  const { data: p } = await db.from('profiles').select('id,email,display_name,created_at').eq('id', req.user.id).single();
  const { data: a } = await db.from('admin_roles').select('role').eq('user_id', req.user.id).maybeSingle();
  res.json({ ...p, email_verified: !!req.user.email_confirmed_at, role: a?.role ?? null });
}));
r.patch('/', wrap(async (req, res) => {
  const { display_name } = z.object({ display_name: z.string().min(1).max(60) }).parse(req.body);
  const { data } = await db.from('profiles').update({ display_name }).eq('id', req.user.id).select().single(); await audit(req, 'profile.updated'); res.json(data);
}));
r.get('/notifications', wrap(async (req, res) => {
  const { data } = await db.from('notifications').select('*').eq('user_id', req.user.id).order('created_at', { ascending: false }).limit(50); res.json(data);
}));
r.post('/notifications/:id/read', wrap(async (req, res) => {
  await db.from('notifications').update({ read_at: new Date().toISOString() }).eq('id', req.params.id).eq('user_id', req.user.id); res.json({ ok: true });
}));
r.get('/security', wrap(async (req, res) => {
  const [logins, activity] = await Promise.all([
    db.from('security_events').select('type,created_at,metadata').eq('user_id', req.user.id).eq('type', 'login_success').order('created_at', { ascending: false }).limit(20),
    db.from('activity_logs').select('action,metadata,created_at,device_id').eq('actor_id', req.user.id).order('created_at', { ascending: false }).limit(50)]);
  res.json({ logins: logins.data, activity: activity.data });
}));
// Account deletion: removes uploaded media from storage, then the auth user (cascades to all user data).
r.delete('/', wrap(async (req, res) => {
  const { confirm } = z.object({ confirm: z.literal('DELETE') }).parse(req.body);
  if (await childIsStrict(req.user.id)) throw new HttpError(403, 'Strict mode is on. Ask your parent to end the family link before deleting this account.');
  const { data: files } = await db.from('media_files').select('storage_path').eq('user_id', req.user.id);
  if (files?.length) await db.storage.from('media').remove(files.map(f => f.storage_path));
  const { error } = await db.auth.admin.deleteUser(req.user.id); if (error) throw new HttpError(500, 'Could not delete account');
  await db.from('security_events').insert({ type: 'account_deleted', severity: 'info', metadata: { user: req.user.id } }); res.json({ ok: true });
}));
