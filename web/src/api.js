const BASE = import.meta.env.VITE_API_URL || 'http://localhost:8080';
const ls = sessionStorage; // tab-scoped; cleared on close
export const tokens = { set: (t) => { ls.setItem('at', t.access_token); ls.setItem('rt', t.refresh_token); }, clear: () => { ls.removeItem('at'); ls.removeItem('rt'); }, has: () => !!ls.getItem('at') };
async function refresh() {
  const rt = ls.getItem('rt'); if (!rt) return false;
  const r = await fetch(BASE + '/auth/refresh', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ refresh_token: rt }) });
  if (!r.ok) { tokens.clear(); return false; } tokens.set(await r.json()); return true;
}
export async function api(path, { method = 'GET', body } = {}) {
  const go = () => fetch(BASE + path, { method, headers: { 'Content-Type': 'application/json', ...(ls.getItem('at') ? { Authorization: 'Bearer ' + ls.getItem('at') } : {}) }, body: body ? JSON.stringify(body) : undefined });
  let r = await go();
  if (r.status === 401 && path !== '/auth/login' && (await refresh())) r = await go();
  const j = await r.json().catch(() => ({}));
  if (!r.ok) { const e = new Error(j.details?.join('; ') || j.error || 'Request failed'); e.status = r.status; throw e; }
  return j;
}
export const fmtBytes = (n) => n > 1e9 ? (n / 1e9).toFixed(2) + ' GB' : n > 1e6 ? (n / 1e6).toFixed(1) + ' MB' : Math.round(n / 1e3) + ' KB';
export const ago = (t) => { if (!t) return 'never'; const s = (Date.now() - new Date(t)) / 1000; return s < 60 ? 'just now' : s < 3600 ? Math.floor(s / 60) + ' min ago' : s < 86400 ? Math.floor(s / 3600) + ' h ago' : new Date(t).toLocaleDateString(); };
