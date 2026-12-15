import { randomBytes, createHash } from 'node:crypto';
export const newPairingToken = () => randomBytes(24).toString('base64url');
export const hashToken = (t) => createHash('sha256').update(String(t)).digest('hex');
export const ONLINE_WINDOW_MS = 90_000;
export const isOnline = (lastSeen, now = Date.now()) => {
  if (!lastSeen) return false;
  const seenAt = new Date(lastSeen).getTime();
  const age = now - seenAt;
  return Number.isFinite(seenAt) && age >= 0 && age < ONLINE_WINDOW_MS;
};
export const ALLOWED_MIME = ['image/jpeg','image/png','image/webp','image/heic','video/mp4','video/quicktime','video/webm'];
export const mimeAllowed = (m) => ALLOWED_MIME.includes(String(m).toLowerCase());
export const safeName = (n) => String(n).replace(/[^\w.\- ]/g, '_').slice(0, 120);
export const passwordOk = (p) => typeof p === 'string' && p.length >= 10 && /[a-z]/.test(p) && /[A-Z]/.test(p) && /\d/.test(p);
