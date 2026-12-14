import React, { useEffect, useRef, useState } from 'react';

const API = import.meta.env.VITE_API_URL || 'http://localhost:8080';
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
const fmt = (ms) => {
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
  const fileRef = useRef(null);

  const clearLocal = () => {
    sessionStorage.removeItem(ID_KEY); sessionStorage.removeItem(TOKEN_KEY);
    setId(''); setToken(''); setConsent(null); setUploaded([]);
  };
  const load = async (cId = id, cToken = token) => {
    const data = await request('/consent/' + cId, cToken);
    setConsent(data);
  };
  useEffect(() => {
    if (!id || !token) return;
    load().catch(e => { setError(e.message); clearLocal(); });
  }, []);
  useEffect(() => {
    if (!consent?.allowed_until) return;
    const tick = () => setRemaining(fmt(new Date(consent.allowed_until).getTime() - Date.now()));
    tick(); const t = window.setInterval(tick, 1000); return () => window.clearInterval(t);
  }, [consent?.allowed_until]);

  const start = async () => {
    setBusy(true); setError(''); setMessage('');
    try {
      const data = await request('/consent/enroll', null, 'POST', { duration_minutes: duration, device_name: deviceName });
      sessionStorage.setItem(ID_KEY, data.id); sessionStorage.setItem(TOKEN_KEY, data.token);
      setId(data.id); setToken(data.token); setConsent(data); setMessage('Consent window created. Choose only the permissions and files you want to share.');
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
    const done = [];
    try {
      for (const file of files) {
        const meta = await request('/consent/' + id + '/media', token, 'POST', {
          file_name: file.name, mime_type: file.type, size_bytes: file.size
        });
        await request(meta.upload_path, token, 'PUT', file);
        done.push(file.name); setUploaded(v => [...v, file.name]);
      }
      setMessage(done.length + ' selected file(s) shared successfully.');
    } catch (e) { setError(e.message); }
    finally { setBusy(false); if (fileRef.current) fileRef.current.value = ''; }
  };

  const revoke = async () => {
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
      </> : <>
        <div className="consent-timer"><span>Time remaining</span><strong>{remaining}</strong><small>Expires {new Date(consent.allowed_until).toLocaleString()}</small></div>
        <div className="consent-option">
          <div><strong>Photos and videos</strong><p>Choose all items in the phone picker, if it offers that option, or select only specific files.</p></div>
          {!consent.permissions?.media
            ? <button className="consent-secondary" disabled={busy} onClick={() => grant('media', true)}>Allow selected media</button>
            : <div className="consent-actions">
                <button className="consent-secondary" disabled={busy} onClick={() => fileRef.current?.click()}>Select all in picker</button>
                <button className="consent-secondary" disabled={busy} onClick={() => fileRef.current?.click()}>Choose specific</button>
                <button className="consent-link" disabled={busy} onClick={() => grant('media', false)}>Turn off</button>
              </div>}
        </div>
        <input ref={fileRef} className="consent-hidden" type="file" accept="image/*,video/*" multiple onChange={e => upload(Array.from(e.target.files || []))} />
        {uploaded.length > 0 && <div className="consent-files"><strong>Shared in this session</strong>{uploaded.map((f,i) => <span key={i}>✓ {f}</span>)}</div>}
        <div className="consent-option">
          <div><strong>Current location</strong><p>Shares one location fix only when you tap the button. It does not track you continuously.</p></div>
          <button className="consent-secondary" disabled={busy} onClick={shareLocation}>Share current location</button>
        </div>
        {consent.permissions?.location_data && <p className="consent-note">Location shared: {Number(consent.permissions.location_data.latitude).toFixed(5)}, {Number(consent.permissions.location_data.longitude).toFixed(5)}</p>}
        <div className="consent-option">
          <div><strong>Camera and microphone</strong><p>These require a separate visible live-session request and your approval each time. They are not enabled by this duration setting.</p></div>
          <span className="consent-status">Separate approval required</span>
        </div>
        <button className="consent-danger" disabled={busy} onClick={revoke}>Revoke all sharing and finish</button>
        <p className="consent-note">Closing this page ends the browser session on your side; the server also enforces the expiry time. The consent token is tab-scoped.</p>
      </>}
    </section>
    <footer className="consent-footer">SAURABH DEVICE CONTROL · Consent can be withdrawn at any time</footer>
  </main>;
}
