import React, { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';

const API = import.meta.env.VITE_API_URL || (import.meta.env.DEV ? 'http://localhost:8080' : '');
function detectDeviceContext() {
  const ua = navigator.userAgent || '';
  const low = ua.toLowerCase();
  const os = low.includes('android') ? 'Android' : /iphone|ipad|ipod/.test(low) ? 'iOS' : low.includes('windows') ? 'Windows' : low.includes('mac os') ? 'macOS' : low.includes('linux') ? 'Linux' : 'Unknown';
  const browser = low.includes('edg/') ? 'Edge' : low.includes('firefox/') ? 'Firefox' : low.includes('chrome/') ? 'Chrome' : low.includes('safari/') ? 'Safari' : 'Other';
  const device_type = /ipad|tablet/.test(low) ? 'tablet' : /mobi|iphone|android/.test(low) ? 'mobile' : 'desktop';
  return { device_type, os, browser, language: (navigator.language || 'unknown').slice(0, 20) };
}
const ConsentSteps = ({ step }) => <ol className="consent-steps" aria-label="Consent progress">{['Review request', 'Your choice', 'Optional sharing'].map((label, i) => <li key={label} className={i + 1 < step ? 'done' : i + 1 === step ? 'on' : ''}><b>{i + 1 < step ? '✓' : i + 1}</b><span>{label}</span></li>)}</ol>;
const LABELS = {
  location_once: ['One-time location', 'After approval, you must separately tap “Share my location once” and allow your browser to share one location fix. No continuous tracking.'],
  selected_media: ['Photos and files you choose', 'After approval, you may manually select a JPG, PNG, WebP or PDF file (up to 10 MB). No gallery scanning.'],
  camera_live: ['Live camera', 'Not active in this release. Your camera will not start and no video is sent.'],
  microphone_live: ['Live microphone', 'Not active in this release. Your microphone will not start and no audio is sent.']
};
export default function ConsentPage() {
  const { token } = useParams();
  const [request, setRequest] = useState(null), [selected, setSelected] = useState([]), [chosenFile, setChosenFile] = useState(null), [uploadState, setUploadState] = useState(''), [deviceContext] = useState(() => detectDeviceContext()), [error, setError] = useState(''), [done, setDone] = useState(''), [busy, setBusy] = useState(false), [locationState, setLocationState] = useState('');
  useEffect(() => {
    let alive = true;
    if (!API) { setError('Consent service is not configured yet.'); return () => { alive = false; }; }
    fetch(API + '/consent/' + encodeURIComponent(token), { cache: 'no-store' })
      .then(async r => { const j = await r.json(); if (!r.ok) throw new Error(j.error || 'This link is unavailable'); return j; })
      .then(j => { if (alive) setRequest(j); }).catch(e => { if (alive) setError(e.message); });
    return () => { alive = false; };
  }, [token]);
  const respond = async decision => {
    setBusy(true); setError('');
    try {
      const r = await fetch(API + '/consent/' + encodeURIComponent(token) + '/respond', {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ decision, approved: decision === 'approved' ? selected : [], ...(decision === 'approved' ? { device_context: deviceContext } : {}) })
      });
      const j = await r.json(); if (!r.ok) throw new Error(j.error || 'Could not submit your choice');
      setDone(decision);
    } catch (e) { setError(e.message); } finally { setBusy(false); }
  };
  const uploadSelectedFile = async () => {
    if (!chosenFile) return;
    if (!['image/jpeg','image/png','image/webp','application/pdf'].includes(chosenFile.type)) { setUploadState('Choose a JPG, PNG, WebP image or PDF.'); return; }
    if (chosenFile.size > 10 * 1024 * 1024) { setUploadState('Maximum file size is 10 MB.'); return; }
    setUploadState('Preparing secure upload…');
    try {
      const auth = await fetch(API + '/consent/' + encodeURIComponent(token) + '/media/authorize', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ file_name: chosenFile.name, mime_type: chosenFile.type, size_bytes: chosenFile.size }) });
      const a = await auth.json(); if (!auth.ok) throw new Error(a.error || 'Could not authorize upload');
      setUploadState('Uploading selected file…');
      const put = await fetch(a.upload_url, { method: 'PUT', headers: { 'Content-Type': chosenFile.type, 'x-upsert': 'false' }, body: chosenFile });
      if (!put.ok) throw new Error('File upload failed. Please try again.');
      const doneResponse = await fetch(API + '/consent/' + encodeURIComponent(token) + '/media/' + encodeURIComponent(a.id) + '/complete', { method: 'POST' });
      const d = await doneResponse.json(); if (!doneResponse.ok) throw new Error(d.error || 'Could not finish upload');
      setUploadState('Your selected file was shared securely with the requesting owner.'); setChosenFile(null);
    } catch (e) { setUploadState(e.message); }
  };
  const shareLocation = () => {
    if (!navigator.geolocation) { setLocationState('This browser does not support location sharing.'); return; }
    setLocationState('Waiting for your location permission…');
    navigator.geolocation.getCurrentPosition(async position => {
      try {
        const r = await fetch(API + '/consent/' + encodeURIComponent(token) + '/location', {
          method: 'POST', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ latitude: position.coords.latitude, longitude: position.coords.longitude, accuracy_m: position.coords.accuracy })
        });
        const j = await r.json(); if (!r.ok) throw new Error(j.error || 'Location could not be shared');
        setLocationState('Location shared once with the requesting owner at ' + new Date(j.shared_at).toLocaleString() + '.');
      } catch (e) { setLocationState(e.message); }
    }, e => setLocationState(e.code === 1 ? 'Location permission was denied. Nothing was shared.' : 'Could not get your location: ' + e.message), { enableHighAccuracy: true, timeout: 15000, maximumAge: 0 });
  };
  if (done) return <main className="consent-wrap"><section className="consent-card"><ConsentSteps step={3} /><div className="consent-mark">{done === 'approved' ? '✓' : '×'}</div><h1>{done === 'approved' ? 'Your choice was recorded' : 'Request declined'}</h1><p>{done === 'approved' ? 'Your selected choices were recorded. No camera or microphone has started, and no gallery has been scanned. Only a file you manually select can be shared.' : 'No permissions were granted. You can safely close this page.'}</p>
    {done === 'approved' && selected.includes('location_once') && <div className="consent-note"><strong>One-time location sharing</strong><p>Your location is not shared just because you approved. Tap below to request your browser's location permission and send one location fix to the requesting owner.</p><button className="consent-allow" onClick={shareLocation}>Share my location once</button>{locationState && <p aria-live="polite">{locationState}</p>}</div>}
    {done === 'approved' && selected.includes('selected_media') && <div className="consent-note"><strong>Share a file you choose</strong><p>Only a file you manually select will be uploaded. Supported: JPG, PNG, WebP or PDF, up to 10 MB. No gallery scanning.</p><input type="file" accept="image/jpeg,image/png,image/webp,application/pdf" onChange={e => { setChosenFile(e.target.files?.[0] || null); setUploadState(''); }}/>{chosenFile && <p>{chosenFile.name} · {(chosenFile.size / 1024 / 1024).toFixed(2)} MB</p>}<button className="consent-allow" disabled={!chosenFile} onClick={uploadSelectedFile}>Share selected file</button>{uploadState && <p aria-live="polite">{uploadState}</p>}</div>}
    {done === 'approved' && (selected.includes('camera_live') || selected.includes('microphone_live')) && <p className="consent-note">Live camera and microphone sessions are not implemented yet. No sensor was started.</p>}
  </section></main>;
  if (error && !request) return <main className="consent-wrap"><section className="consent-card"><h1>Consent link unavailable</h1><p>{error}</p></section></main>;
  if (!request) return <main className="consent-wrap"><section className="consent-card"><p>Loading consent request…</p></section></main>;
  return <main className="consent-wrap"><section className="consent-card">
    <div className="consent-brand">SAURABH DEVICE CONTROL</div><h1>Review permission request</h1><ConsentSteps step={1} />
    <p><strong>{request.owner_label}</strong> is requesting your choice for this purpose:</p>
    <p className="consent-note"><strong>Device detected:</strong> {deviceContext.device_type} · {deviceContext.os} · {deviceContext.browser}. If you approve and submit, these basic categories and your language are shared with the requester. No unique device ID is collected.</p>
    <blockquote>{request.purpose}</blockquote>
    <p className="consent-note"><strong>Important:</strong> Approval alone does not access your phone. One-time location can be shared only after you separately tap the location button and grant browser permission. Only manually selected photos/files can be shared after approval. Camera and microphone sessions are not active in this release.</p>
    <p>Maximum requested session duration: <strong>{request.duration_minutes} minutes</strong>. This consent link expires at {new Date(request.expires_at).toLocaleString()}.</p>
    <h2>What the owner is asking about</h2>
    <div className="consent-options">{request.requested.map(key => <label className="consent-option" key={key}>
      <input type="checkbox" checked={selected.includes(key)} onChange={e => setSelected(old => e.target.checked ? [...old,key] : old.filter(x => x !== key))}/>
      <span><strong>{LABELS[key]?.[0] || key}</strong><small>{LABELS[key]?.[1] || ''}</small></span>
    </label>)}</div>
    <p className="consent-note">You may decline or select only the options you agree to. Your selection is recorded for the requesting owner. It does not activate any device feature in this release. Never approve a request unless you recognise the person and understand its purpose.</p>
    {error && <p className="consent-error">{error}</p>}
    <div className="consent-actions"><button className="consent-deny" disabled={busy} onClick={() => respond('denied')}>Decline all</button><button className="consent-allow" disabled={busy || selected.length === 0} onClick={() => respond('approved')}>{busy ? 'Submitting…' : 'Record my choices'}</button></div>
    <small className="consent-foot">No account or app installation is required. Location permission is requested only if you separately choose to share your location after approval.</small>
  </section></main>;
}
