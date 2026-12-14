import { createHash } from 'node:crypto';
import { ZodError } from 'zod';
import { db } from './db.js';
export const wrap = (fn) => (req, res, next) => Promise.resolve(fn(req, res, next)).catch(next);
export class HttpError extends Error { constructor(status, msg) { super(msg); this.status = status; } }
export const requireAuth = wrap(async (req, _res, next) => {
  const t = (req.headers.authorization || '').replace(/^Bearer /, '');
  if (!t) throw new HttpError(401, 'Missing token');
  const { data, error } = await db.auth.getUser(t);
  if (error || !data?.user) { await securityEvent(null, 'invalid_token', 'warning', { ip: req.ip }); throw new HttpError(401, 'Invalid or expired token'); }
  req.user = data.user; next();
});
export const requireAdmin = wrap(async (req, _res, next) => {
  const { data } = await db.from('admin_roles').select('role').eq('user_id', req.user.id).maybeSingle();
  if (!data) { await securityEvent(req.user.id, 'unauthorized_admin_access', 'warning', { path: req.path, ip: req.ip }); throw new HttpError(403, 'Admin only'); }
  req.admin = data; next();
});
export const audit = (req, action, metadata = {}, deviceId = null) =>
  db.from('activity_logs').insert({ actor_id: req.user?.id ?? null, device_id: deviceId, action, metadata, ip: req.ip });
export const securityEvent = (userId, type, severity = 'info', metadata = {}) =>
  db.from('security_events').insert({ user_id: userId, type, severity, metadata });
export const notify = (userId, title, body) => db.from('notifications').insert({ user_id: userId, title, body });
export const ownDevice = async (userId, id) => {
  const { data } = await db.from('devices').select('*').eq('id', id).eq('user_id', userId).is('revoked_at', null).maybeSingle();
  if (!data) throw new HttpError(404, 'Device not found');
  return data;
};
export const errorHandler = (err, _req, res, _next) => {
  if (err instanceof ZodError) return res.status(400).json({ error: 'Validation failed', details: err.issues.map(i => `${i.path.join('.')}: ${i.message}`) });
  if (err instanceof HttpError) return res.status(err.status).json({ error: err.message });
  console.error(err); res.status(500).json({ error: 'Internal server error' });
};

export const requireOwnerInstall = wrap(async (req, _res, next) => {
  const token = (req.headers.authorization || '').replace(/^Bearer /, '');
  if (!token || token.length < 40 || token.length > 100) throw new HttpError(401, 'Owner installation is not enrolled');
  const tokenHash = createHash('sha256').update(token).digest('hex');
  const { data, error } = await db.from('owner_installations').select('id,label')
    .eq('token_hash', tokenHash).is('revoked_at', null).maybeSingle();
  if (error) throw error;
  if (!data) throw new HttpError(401, 'Owner installation token is invalid or revoked');
  req.ownerInstall = data;
  await db.from('owner_installations').update({ last_used_at: new Date().toISOString() }).eq('id', data.id);
  next();
});
