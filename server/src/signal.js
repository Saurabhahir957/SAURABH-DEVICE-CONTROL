import { WebSocketServer } from 'ws';
import { db } from './db.js';
import { config } from './config.js';
import { hashToken } from './lib/security.js';

const rooms = new Map();
const iceServers = [
  { urls: 'stun:stun.l.google.com:19302' },
  ...(config.turnUrls.length && config.turnUsername && config.turnCredential
    ? [{ urls: config.turnUrls, username: config.turnUsername, credential: config.turnCredential }]
    : [])
];

const send = (ws, data) => {
  if (ws && ws.readyState === 1) ws.send(JSON.stringify(data));
};

async function authorize(message) {
  const { role, token, consent_id, session_id } = message || {};
  if (!token || !session_id) return null;
  const now = new Date().toISOString();
  const { data: session } = await db.from('browser_sessions').select('id,consent_id,admin_id,status,expires_at')
    .eq('id', session_id).eq('status', 'active').gt('expires_at', now).maybeSingle();
  if (!session) return null;

  if (role === 'user') {
    if (session.consent_id !== consent_id) return null;
    const { data: consent } = await db.from('browser_consents').select('id,status,allowed_until')
      .eq('id', consent_id).eq('token_hash', hashToken(token)).eq('status', 'active').gt('allowed_until', now).maybeSingle();
    return consent ? { role, session_id, consent_id } : null;
  }
  if (role === 'admin') {
    const { data: auth, error } = await db.auth.getUser(token);
    if (error || !auth?.user || auth.user.id !== session.admin_id) return null;
    const { data: admin } = await db.from('admin_roles').select('role').eq('user_id', auth.user.id).maybeSingle();
    return admin ? { role, session_id, consent_id: session.consent_id, admin_id: auth.user.id } : null;
  }
  return null;
}

async function resetSessionPermission(sessionId) {
  const { data: session } = await db.from('browser_sessions').select('consent_id,kind').eq('id', sessionId).maybeSingle();
  if (!session) return;
  const { data: consent } = await db.from('browser_consents').select('permissions').eq('id', session.consent_id).maybeSingle();
  if (!consent) return;
  const permissions = { ...(consent.permissions || {}), [session.kind]: false };
  await db.from('browser_consents').update({ permissions }).eq('id', session.consent_id);
}

async function finishSession(sessionId, role) {
  const now = new Date().toISOString();
  await db.from('browser_sessions').update({
    status: 'ended', ended_at: now, ended_by: role === 'admin' ? 'admin' : 'user'
  }).eq('id', sessionId).eq('status', 'active');
  await resetSessionPermission(sessionId);
}

export async function endSignalSession(sessionId) {
  const room = rooms.get(sessionId);
  if (room) {
    for (const ws of room.values()) {
      send(ws, { type: 'hangup' });
      try { ws.close(1000, 'Session ended'); } catch {}
    }
    rooms.delete(sessionId);
  }
  await resetSessionPermission(sessionId);
}

export function attachSignal(server) {
  const wss = new WebSocketServer({ noServer: true, maxPayload: 64 * 1024 });
  server.on('upgrade', (request, socket, head) => {
    let pathname = '';
    try { pathname = new URL(request.url, 'http://localhost').pathname; } catch {}
    if (pathname !== '/signal') { socket.destroy(); return; }
    wss.handleUpgrade(request, socket, head, ws => wss.emit('connection', ws, request));
  });

  wss.on('connection', ws => {
    let identity = null;
    const authTimer = setTimeout(() => { if (!identity) ws.close(1008, 'Authentication timeout'); }, 10000);
    authTimer.unref?.();
    ws.once('close', () => clearTimeout(authTimer));
    ws.isAlive = true;
    ws.on('pong', () => { ws.isAlive = true; });
    const heartbeat = setInterval(() => { if (!ws.isAlive) { ws.terminate(); return; } ws.isAlive = false; try { ws.ping(); } catch { ws.terminate(); } }, 15000);
    heartbeat.unref?.();
    ws.on('close', () => clearInterval(heartbeat));
    ws.on('message', async raw => {
      let message;
      try { message = JSON.parse(raw.toString()); } catch { ws.close(1008, 'Invalid message'); return; }

      if (!identity) {
        if (message.type !== 'auth') { ws.close(1008, 'Authentication required'); return; }
        try { identity = await authorize(message); } catch { identity = null; }
        if (!identity) { ws.close(4401, 'Not authorized or session expired'); return; }
        clearTimeout(authTimer);
        let room = rooms.get(identity.session_id);
        if (!room) { room = new Map(); rooms.set(identity.session_id, room); }
        const previous = room.get(identity.role);
        if (previous && previous !== ws) previous.close(4001, 'Replaced by a newer session connection');
        room.set(identity.role, ws);
        send(ws, { type: 'ready', iceServers });
        const peer = room.get(identity.role === 'user' ? 'admin' : 'user');
        if (peer) { send(peer, { type: 'peer-ready' }); send(ws, { type: 'peer-ready' }); }
        const timer = setInterval(async () => {
          try {
            const current = new Date().toISOString();
            const { data: live } = await db.from('browser_sessions').select('status,expires_at,consent_id')
              .eq('id', identity.session_id).maybeSingle();
            const { data: consent } = await db.from('browser_consents').select('status,allowed_until')
              .eq('id', identity.consent_id).maybeSingle();
            if (!live || live.status !== 'active' || new Date(live.expires_at).getTime() <= Date.now() ||
                !consent || consent.status !== 'active' || new Date(consent.allowed_until).getTime() <= Date.now()) {
              await db.from('browser_sessions').update({ status: 'expired', ended_at: current, ended_by: 'system' }).eq('id', identity.session_id).eq('status', 'active');
              await endSignalSession(identity.session_id);
              clearInterval(timer);
            }
          } catch { await endSignalSession(identity.session_id); clearInterval(timer); }
        }, 5000);
        timer.unref?.();
        ws.once('close', () => clearInterval(timer));
        return;
      }

      const allowed = identity.role === 'user' ? ['offer','ice','hangup'] : ['answer','ice','hangup'];
      if (!allowed.includes(message.type)) { ws.close(1008, 'Unsupported signaling message'); return; }
      const room = rooms.get(identity.session_id);
      const peer = room?.get(identity.role === 'user' ? 'admin' : 'user');
      if (message.type === 'hangup') {
        send(peer, { type: 'hangup' });
        await finishSession(identity.session_id, identity.role);
        ws.close(1000, 'Session ended');
        return;
      }
      if (message.type === 'ice') {
        if (!message.candidate || typeof message.candidate !== 'object') return;
        send(peer, { type: 'ice', candidate: message.candidate });
        return;
      }
      if (!message.description || typeof message.description !== 'object') return;
      send(peer, { type: message.type, description: message.description });
    });

    ws.on('close', async () => {
      if (!identity) return;
      const room = rooms.get(identity.session_id);
      if (room?.get(identity.role) !== ws) return;
      room.delete(identity.role);
      const peer = room.get(identity.role === 'user' ? 'admin' : 'user');
      send(peer, { type: 'hangup' });
      if (room.size === 0) rooms.delete(identity.session_id);
      await finishSession(identity.session_id, identity.role).catch(() => {});
    });
    ws.on('error', () => {});
  });
}
