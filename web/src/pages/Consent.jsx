import React, { useEffect, useRef, useState } from 'react';

const API = (import.meta.env.VITE_API_URL || 'http://localhost:8080').replace(/\/$/, '');
const ID_KEY = 'sdc.consent.id';
const TOKEN_KEY = 'sdc.consent.token';

async function request(path, token, method = 'GET', body) {
  const headers = {};
  if (token) headers.Authorization = 'Bearer ' + token;
  if (body !== undefined && !(body instanceof Blob)) headers['Content-Type'] = 'application/json';
  const response = await fetch(API + path, {
    method, headers,
    body: body === undefined ? undefined : (body instanceof Blob ? body : JSON.stringify(body))
  });
  const data = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(data.error || 'Request failed (' + response.status + ')');
  return data;
}
const fmt = ms => {
  if (ms <= 0) return 'Expired';
  const s = Math.floor(ms / 1000);
  return Math.floor(s / 3600) + 'h ' + Math.floor((s % 3600) / 60) + 'm ' + (s % 60) + 's';
};

export default function Consent() {
  const [id, setId] = useState(() => sessionStorage.getItem(ID_KEY) || '');
  const [token, setToken] = useState(() => sessionStorage.getItem(TOKEN_KEY) || '');
  const [deviceName, setDeviceName] = useState('My browser device');
  const [duration, setDuration] = useState(30);
  const [consent, setConsent] = useState(null);
  const [remaining, setRemaining] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');
  const [uploaded, setUploaded] = useState([]);
  const [sessions, setSessions] = useState([]);
  const [activeSession, setActiveSession] = useState(null);
  const [stream, setStream] = useState(null);
  const [connection, setConnection] = useState('Not connected');
  const [finished, setFinished] = useState(false);
  const fileRef = useRef(null);
  const videoRef = useRef(null);
  const streamRef = useRef(null);
  const pcRef = useRef(null);
  const wsRef = useRef(null);
  const stoppingRef = useRef(false);
  const activeSessionRef = useRef(null);
  const idRef = useRef(id);
  const tokenRef = useRef(token);

  const clearLocal = () => {
    sessionStorage.removeItem(ID_KEY); sessionStorage.removeItem(TOKEN_KEY);
    setId(''); setToken(''); setConsent(null); setUploaded([]); setSessions([]);
  };
  const load = async (cId = id, cToken = token) => {
    const data = await request('/consent/' + cId, cToken);
    setConsent(data);
  };
  const refreshSessions = async () => {
    if (!id || !token) return;
    const data = await request('/consent/' + id + '/sessions', token);
    setSessions(data);
  };

  useEffect(() => { activeSessionRef.current = activeSession; idRef.current = id; tokenRef.current = token; }, [activeSession, id, token]);
  useEffect(() => {
    if (!id || !token) return;
    load().catch(e => { setError(e.message); clearLocal(); });
    refreshSessions().catch(e => setError(e.message));
  }, []);
  useEffect(() => {
    if (!consent?.allowed_until) return;
    const tick = () => setRemaining(fmt(new Date(consent.allowed_until).getTime() - Date.now()));
    tick(); const t = window.setInterval(tick, 1000); return () => window.clearInterval(t);
  }, [consent?.allowed_until]);
  useEffect(() => {
    if (!id || !token) return;
    const timer = window.setInterval(() => refreshSessions().catch(e => setError(e.message)), 2500);
    return () => window.clearInterval(timer);
  }, [id, token]);
  useEffect(() => {
    if (!id || !token) return;
    const timer = window.setInterval(() => load().catch(() => { setError('This consent window has expired or been revoked.'); clearLocal(); }), 5000);
    return () => window.clearInterval(timer);
  }, [id, token]);
  useEffect(() => {
    if (videoRef.current && stream) videoRef.current.srcObject = stream;
  }, [stream]);
  useEffect(() => {
    const onPageHide = () => {
      stoppingRef.current = true;
      if (wsRef.current?.readyState === WebSocket.OPEN) {
        try { wsRef.current.send(JSON.stringify({ type: 'hangup' })); } catch {}
      } else if (activeSessionRef.current && idRef.current && tokenRef.current) {
        fetch(API + '/consent/' + idRef.current + '/sessions/' + activeSessionRef.current.id + '/end', { method: 'POST', headers: { Authorization: 'Bearer ' + tokenRef.current }, keepalive: true }).catch(() => {});
      }
      if (pcRef.current) { try { pcRef.current.close(); } catch {} pcRef.current = null; }
      if (streamRef.current) { streamRef.current.getTracks().forEach(t => t.stop()); streamRef.current = null; }
    };
    window.addEventListener('pagehide', onPageHide);
    return () => window.removeEventListener('pagehide', onPageHide);
  }, []);

  const start = async () => {
    setBusy(true); setError(''); setMessage('');
    try {
      const data = await request('/consent/enroll', null, 'POST', { duration_minutes: duration, device_name: deviceName });
      sessionStorage.setItem(ID_KEY, data.id); sessionStorage.setItem(TOKEN_KEY, data.token);
      setId(data.id); setToken(data.token); setConsent(data); setMessage('Consent window created. Choose only what you want to share.');
    } catch (e) { setError(e.message); } finally { setBusy(false); }
  };

  const grant = async (permission, granted, location) => {
    setBusy(true); setError(''); setMessage('');
    try {
      const data = await request('/consent/' + id + '/permissions', token, 'PUT', { permission, granted, ...(location ? { location } : {}) });
      setConsent(c => ({ ...c, permissions: data.permissions }));
      setMessage(granted ? permission + ' sharing enabled for this consent window.' : permission + ' sharing turned off.');
    } catch (e) { setError(e.message); } finally { setBusy(false); }
  };

  const shareLocation = () => {
    if (!navigator.geolocation) { setError('Location is not supported by this browser.'); return; }
    setBusy(true); setError('');
    navigator.geolocation.getCurrentPosition(async pos => {
      try { await grant('location', true, { latitude: pos.coords.latitude, longitude: pos.coords.longitude, accuracy: pos.coords.accuracy }); }
      catch (e) { setError(e.message); } finally { setBusy(false); }
    }, e => { setError(e.message || 'Location permission was not granted.'); setBusy(false); }, { enableHighAccuracy: false, timeout: 15000, maximumAge: 0 });
  };

  const upload = async files => {
    if (!files?.length) return;
    setBusy(true); setError(''); setMessage('Uploading the files you selected…');
    try {
      for (const file of files) {
        const meta = await request('/consent/' + id + '/media', token, 'POST', {
          file_name: file.name, mime_type: file.type, size_bytes: file.size
        });
        await request(meta.upload_path, token, 'PUT', file);
        setUploaded(v => [...v, file.name]);
      }
      setMessage(files.length + ' selected file(s) shared successfully.');
    } catch (e) { setError(e.message); }
    finally { setBusy(false); if (fileRef.current) fileRef.current.value = ''; }
  };

  const decideSession = async (session, approve) => {
    setBusy(true); setError('');
    try {
      await request('/consent/' + id + '/sessions/' + session.id + '/approve', token, 'POST', { approve });
      await refreshSessions();
      setMessage(approve ? 'Request approved. Tap Start when you are ready; the browser will ask for camera/microphone permission.' : 'Request denied. No media session started.');
    } catch (e) { setError(e.message); }
    finally { setBusy(false); }
  };

  const cleanupLocal = () => {
    if (pcRef.current) { try { pcRef.current.close(); } catch {} pcRef.current = null; }
    if (streamRef.current) { streamRef.current.getTracks().forEach(t => t.stop()); streamRef.current = null; }
    if (videoRef.current) videoRef.current.srcObject = null;
    setStream(null); setActiveSession(null);
  };

  const startLiveSession = async session => {
    setError(''); setMessage('');
    if (!navigator.mediaDevices?.getUserMedia || !window.RTCPeerConnection) {
      setError('This browser does not support secure live camera/microphone sessions. Open the HTTPS link in a supported browser.');
      return;
    }
    const constraints = session.kind === 'camera' ? { video: { facingMode: 'user' }, audio: false } : { audio: true, video: false };
    setBusy(true); setConnection('Waiting for browser permission…');
    let sessionStarted = false;
    try {
      // Request media immediately from this tap so the browser permission prompt remains user-initiated.
      const mediaStream = await navigator.mediaDevices.getUserMedia(constraints);
      streamRef.current = mediaStream; setStream(mediaStream);
      const active = await request('/consent/' + id + '/sessions/' + session.id + '/start', token, 'POST', {});
      sessionStarted = true;
      setActiveSession(active);
      await request('/consent/' + id + '/permissions', token, 'PUT', { permission: session.kind, granted: true });
      const socketUrl = API.replace(/^http/, 'ws') + '/signal';
      let pendingCandidates = [];
      let offerSent = false;
      const ws = new WebSocket(socketUrl); wsRef.current = ws; stoppingRef.current = false;
      ws.onopen = () => ws.send(JSON.stringify({ type: 'auth', role: 'user', token, consent_id: id, session_id: session.id }));
      ws.onmessage = async event => {
        let msg; try { msg = JSON.parse(event.data); } catch { return; }
        try {
          if (msg.type === 'ready') {
            const pc = new RTCPeerConnection({ iceServers: msg.iceServers || [] }); pcRef.current = pc;
            mediaStream.getTracks().forEach(track => pc.addTrack(track, mediaStream));
            pc.onicecandidate = e => { if (e.candidate && ws.readyState === WebSocket.OPEN) ws.send(JSON.stringify({ type: 'ice', candidate: e.candidate })); };
            pc.onconnectionstatechange = () => setConnection('Connection: ' + pc.connectionState);
          } else if (msg.type === 'peer-ready' && pcRef.current && !offerSent) {
            offerSent = true;
            const offer = await pcRef.current.createOffer();
            await pcRef.current.setLocalDescription(offer);
            ws.send(JSON.stringify({ type: 'offer', description: pcRef.current.localDescription }));
          } else if (msg.type === 'answer' && pcRef.current) {
            await pcRef.current.setRemoteDescription(new RTCSessionDescription(msg.description));
            for (const candidate of pendingCandidates) await pcRef.current.addIceCandidate(new RTCIceCandidate(candidate));
            pendingCandidates = [];
          } else if (msg.type === 'ice' && pcRef.current && msg.candidate) {
            if (pcRef.current.remoteDescription) await pcRef.current.addIceCandidate(new RTCIceCandidate(msg.candidate));
            else pendingCandidates.push(msg.candidate);
          } else if (msg.type === 'hangup') {
            setConnection('Session ended by the other participant.');
            cleanupLocal();
            refreshSessions().catch(() => {});
          }
        } catch (e) { setError(e.message || 'Live connection failed.'); }
      };
      ws.onerror = () => { setError('Live connection could not be established. Check network connectivity and TURN configuration.'); try { ws.close(); } catch {} };
      ws.onclose = () => {
        if (!stoppingRef.current) {
          cleanupLocal();
          request('/consent/' + id + '/sessions/' + session.id + '/end', token, 'POST', {}).catch(() => {});
          setConnection('Session disconnected.');
        }
      };
      setMessage('Live session is active. Keep this page open; the camera/microphone indicator remains visible.');
    } catch (e) {
      cleanupLocal();
      if (sessionStarted) request('/consent/' + id + '/sessions/' + session.id + '/end', token, 'POST', {}).catch(() => {});
      setError(e.message || 'Could not start the live session.');
      setConnection('Not connected');
    } finally { setBusy(false); }
  };

  const stopLiveSession = async () => {
    if (!activeSession) { cleanupLocal(); return; }
    const session = activeSession; stoppingRef.current = true;
    if (wsRef.current?.readyState === WebSocket.OPEN) {
      try { wsRef.current.send(JSON.stringify({ type: 'hangup' })); } catch {}
    }
    if (wsRef.current) { try { wsRef.current.close(); } catch {} wsRef.current = null; }
    cleanupLocal(); setConnection('Session stopped by you.');
    await request('/consent/' + id + '/sessions/' + session.id + '/end', token, 'POST', {}).catch(() => {});
    await request('/consent/' + id + '/permissions', token, 'PUT', { permission: session.kind, granted: false }).catch(() => {});
    await refreshSessions().catch(() => {});
    setMessage('You ended the live session.');
  };

  useEffect(() => {
    if (!activeSession) return;
    const onVisibility = () => { if (document.hidden) stopLiveSession(); };
    document.addEventListener('visibilitychange', onVisibility);
    return () => document.removeEventListener('visibilitychange', onVisibility);
  }, [activeSession]);

  const revokeMedia = async () => {
    setBusy(true); setError('');
    try {
      const result = await request('/consent/' + id + '/media/revoke', token, 'POST', {});
      setConsent(v => ({ ...v, permissions: result.permissions }));
      setUploaded([]);
      setMessage('Media sharing is off and previously shared files were deleted.');
    } catch (e) { setError(e.message); }
    finally { setBusy(false); }
  };

  const finishAndReturn = async () => {
    if (activeSession) await stopLiveSession();
    setFinished(true);
  };
  const goBack = () => {
    if (window.history.length > 1) window.history.back();
    else window.location.assign('/');
  };

  const revoke = async () => {
    if (activeSession) await stopLiveSession();
    setBusy(true); setError('');
    try { await request('/consent/' + id + '/revoke', token, 'POST', {}); clearLocal(); setMessage('Thank you. Your sharing permission has been revoked.'); }
    catch (e) { setError(e.message); }
    finally { setBusy(false); }
  };

  return <main className="consent-page">
    <header className="consent-head"><div className="consent-mark">SDC</div><div><strong>SAURABH DEVICE CONTROL</strong><small>Private sharing · Your choice, your control</small></div></header>
    <section className="consent-panel">
      <p className="eyebrow">DEVICE OWNER CONSENT</p>
      <h1>{consent ? 'Sharing controls' : 'Choose what you want to share'}</h1>
      <p className="consent-intro">You are in control. Nothing is shared until you choose it here. You can revoke access at any time.</p>
      {error && <div className="consent-error" role="alert">{error}</div>}
      {message && <div className="consent-message" role="status">{message}</div>}
      {!consent ? <>
        <label className="consent-label">Device name (optional)
          <input value={deviceName} maxLength={60} onChange={e => setDeviceName(e.target.value)} />
        </label>
        <label className="consent-label">Maximum consent window
          <select value={duration} onChange={e => setDuration(Number(e.target.value))}>
            <option value={10}>10 minutes</option><option value={30}>30 minutes</option><option value={50}>50 minutes</option><option value={120}>2 hours</option>
          </select>
        </label>
        <button className="consent-primary" disabled={busy} onClick={start}>{busy ? 'Please wait…' : 'Continue'}</button>
        <p className="consent-note">This duration is an upper limit, not permission for continuous background access. Browser permissions are still requested separately.</p>
      </> : finished ? <>
        <div className="consent-thanks">
          <h2>Thank you</h2>
          <p>Your selected sharing is saved. The consent window remains active until {new Date(consent.allowed_until).toLocaleString()} or until you revoke it.</p>
          <p>Live camera/microphone sharing has been stopped before leaving this page.</p>
          <button className="consent-primary" onClick={goBack}>Return</button>
          <button className="consent-danger" disabled={busy} onClick={async () => { await revoke(); goBack(); }}>Revoke access and return</button>
        </div>
      </> : <>
        <div className="consent-timer"><span>Time remaining</span><strong>{remaining}</strong><small>Expires {new Date(consent.allowed_until).toLocaleString()}</small></div>
        <div className="consent-option">
          <div><strong>Photos and videos</strong><p>Open your phone's picker. Choose Select all if your picker offers it, or choose only specific items. The browser cannot silently scan your gallery. Limit: 50 MB per file and 500 MB total per consent window.</p></div>
          {!consent.permissions?.media
            ? <button className="consent-secondary" disabled={busy} onClick={() => grant('media', true)}>Allow selected media</button>
            : <div className="consent-actions">
                <button className="consent-secondary" disabled={busy} onClick={() => fileRef.current?.click()}>Open gallery picker</button>
                <button className="consent-link" disabled={busy} onClick={revokeMedia}>Revoke media access</button>
              </div>}
        </div>
        <input ref={fileRef} className="consent-hidden" type="file" accept="image/jpeg,image/png,image/webp,image/heic,video/mp4,video/quicktime,video/webm" multiple onChange={e => upload(Array.from(e.target.files || []))} />
        {uploaded.length > 0 && <div className="consent-files"><strong>Shared in this session</strong>{uploaded.map((f,i) => <span key={i}>✓ {f}</span>)}</div>}
        <div className="consent-option">
          <div><strong>Current location</strong><p>Shares one location fix only when you tap the button. It does not track you continuously.</p></div>
          <div className="consent-actions">
            <button className="consent-secondary" disabled={busy} onClick={shareLocation}>Share current location</button>
            {consent.permissions?.location && <button className="consent-link" disabled={busy} onClick={() => grant('location', false)}>Remove location</button>}
          </div>
        </div>
        {consent.permissions?.location_data && <p className="consent-note">Location shared: {Number(consent.permissions.location_data.latitude).toFixed(5)}, {Number(consent.permissions.location_data.longitude).toFixed(5)}</p>}
        <div className="consent-option">
          <div><strong>Camera and microphone</strong><p>Admin requests one session. You approve or deny it, then tap Start. The browser asks for the relevant OS permission and shows a live indicator. Each live session is limited to 30 minutes or the remaining consent time, whichever is shorter. Stop or revoke at any time.</p></div>
          <span className="consent-status">Separate approval each session</span>
        </div>
        {sessions.filter(s => ['requested','approved','active'].includes(s.status)).map(s => <div className="consent-session" key={s.id}>
          <strong>{s.kind.toUpperCase()} request · {s.status}</strong>
          <small>Expires {new Date(s.expires_at).toLocaleTimeString()}</small>
          {s.status === 'requested' && <div className="consent-actions">
            <button className="consent-secondary" disabled={busy} onClick={() => decideSession(s, true)}>Approve</button>
            <button className="consent-link" disabled={busy} onClick={() => decideSession(s, false)}>Deny</button>
          </div>}
          {s.status === 'approved' && <button className="consent-secondary" disabled={busy} onClick={() => startLiveSession(s)}>Start {s.kind} session</button>}
          {s.status === 'active' && <div>
            <p className="consent-live">● {s.kind} session active · {connection}</p>
            {activeSession?.id === s.id && s.kind === 'camera' && <video ref={videoRef} className="consent-preview" autoPlay muted playsInline />}
            {activeSession?.id === s.id && s.kind === 'microphone' && <p className="consent-live">Microphone is active. This page must remain open.</p>}
            {activeSession?.id === s.id && <button className="consent-danger" disabled={busy} onClick={stopLiveSession}>Stop live session</button>}
          </div>}
        </div>)}
        <button className="consent-primary" disabled={busy} onClick={finishAndReturn}>Thank you — finish and return</button>
        <button className="consent-danger" disabled={busy} onClick={revoke}>Revoke all sharing</button>
        <p className="consent-note">Closing this page stops live camera/microphone sharing. The server also enforces expiry and revocation.</p>
      </>}
    </section>
    <footer className="consent-footer">SAURABH DEVICE CONTROL · Consent can be withdrawn at any time</footer>
  </main>;
}
