import { randomBytes, createHash } from 'node:crypto';
export const newPairingToken = () => randomBytes(24).toString('base64url');
export const hashToken = (t) => createHash('sha256').update(String(t)).digest('hex');
export const ONLINE_WINDOW_MS = 90_000;
export const isOnline = (lastSeen, now = Date.now()) => !!lastSeen && now - new Date(lastSeen).getTime() < ONLINE_WINDOW_MS;
export const ALLOWED_MIME = ['image/jpeg','image/png','image/webp','image/heic','video/mp4','video/quicktime','video/webm'];
export const mimeAllowed = (m) => ALLOWED_MIME.includes(String(m).toLowerCase());
export const safeName = (n) => String(n).replace(/[^\w.\- ]/g, '_').slice(0, 120);
export const passwordOk = (p) => typeof p === 'string' && p.length >= 10 && /[a-z]/.test(p) && /[A-Z]/.test(p) && /\d/.test(p);

export const mediaSignatureAllowed = (buffer, mime) => {
  if (!Buffer.isBuffer(buffer) || buffer.length < 12) return false;
  const type = String(mime).toLowerCase();
  if (type === 'image/jpeg') return buffer[0] === 0xff && buffer[1] === 0xd8 && buffer[2] === 0xff;
  if (type === 'image/png') return buffer.subarray(0, 8).equals(Buffer.from([0x89,0x50,0x4e,0x47,0x0d,0x0a,0x1a,0x0a]));
  if (type === 'image/webp') return buffer.toString('ascii', 0, 4) === 'RIFF' && buffer.toString('ascii', 8, 12) === 'WEBP';
  if (type === 'image/heic') return buffer.toString('ascii', 4, 8) === 'ftyp' && ['heic','heix','hevc','hevx','mif1','msf1'].includes(buffer.toString('ascii', 8, 12));
  if (type === 'video/webm') return buffer.subarray(0, 4).equals(Buffer.from([0x1a,0x45,0xdf,0xa3]));
  if (type === 'video/mp4') return buffer.toString('ascii', 4, 8) === 'ftyp' && ['isom','iso2','mp41','mp42','avc1','M4V ','M4A '].includes(buffer.toString('ascii', 8, 12));
  if (type === 'video/quicktime') return buffer.toString('ascii', 4, 8) === 'ftyp' && buffer.toString('ascii', 8, 12) === 'qt  ';
  return false;
};
