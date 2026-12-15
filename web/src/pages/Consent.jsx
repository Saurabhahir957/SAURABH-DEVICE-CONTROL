import React, { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';

const API = import.meta.env.VITE_API_URL || (import.meta.env.DEV ? 'http://localhost:8080' : '');
const LABELS = {
  location_once: ['One-time location', 'Not active in this release. Approving records your choice only; your location is not read or sent.'],
  selected_media: ['Photos and files you choose', 'Not active in this release. No gallery is opened, scanned, uploaded or shared.'],
  camera_live: ['Live camera', 'Not active in this release. Your camera will not start and no video is sent.'],
  microphone_live: ['Live microphone', 'Not active in this release. Your microphone will not start and no audio is sent.']
};
export default function ConsentPage() {
  const { token } = useParams();
  const [request, setRequest] = useState(null), [selected, setSelected] = useState([]), [error, setError] = useState(''), [done, setDone] = useState(''), [busy, setBusy] = useState(false);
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
        body: JSON.stringify({ decision, approved: decision === 'approved' ? selected : [] })
      });
      const j = await r.json(); if (!r.ok) throw new Error(j.error || 'Could not submit your choice');
      setDone(decision);
    } catch (e) { setError(e.message); } finally { setBusy(false); }
  };
  if (done) return <main className="consent-wrap"><section className="consent-card"><div className="consent-mark">{done === 'approved' ? '✓' : '×'}</div><h1>{done === 'approved' ? 'Your choice was recorded' : 'Request declined'}</h1><p>{done === 'approved' ? 'The owner can see which options you selected. This is a consent record only: no location, photos, camera video or microphone audio has been accessed or shared. No session has started.' : 'No permissions were granted. You can safely close this page.'}</p></section></main>;
  if (error && !request) return <main className="consent-wrap"><section className="consent-card"><h1>Consent link unavailable</h1><p>{error}</p></section></main>;
  if (!request) return <main className="consent-wrap"><section className="consent-card"><p>Loading consent request…</p></section></main>;
  return <main className="consent-wrap"><section className="consent-card">
    <div className="consent-brand">SAURABH DEVICE CONTROL</div><h1>Review permission request</h1>
    <p><strong>{request.owner_label}</strong> is requesting your choice for this purpose:</p>
    <blockquote>{request.purpose}</blockquote>
    <p className="consent-note"><strong>Important — current release status:</strong> SDC currently records your selected choices only. Approving does not give the owner live access to your phone. No location is read, no gallery is opened, no photo or file is uploaded, and no camera or microphone is started.</p>
    <p>Maximum requested session duration: <strong>{request.duration_minutes} minutes</strong>. This consent link expires at {new Date(request.expires_at).toLocaleString()}.</p>
    <h2>What the owner is asking about</h2>
    <div className="consent-options">{request.requested.map(key => <label className="consent-option" key={key}>
      <input type="checkbox" checked={selected.includes(key)} onChange={e => setSelected(old => e.target.checked ? [...old,key] : old.filter(x => x !== key))}/>
      <span><strong>{LABELS[key]?.[0] || key}</strong><small>{LABELS[key]?.[1] || ''}</small></span>
    </label>)}</div>
    <p className="consent-note">You may decline or select only the options you agree to. Your selection is recorded for the requesting owner. It does not activate any device feature in this release. Never approve a request unless you recognise the person and understand its purpose.</p>
    {error && <p className="consent-error">{error}</p>}
    <div className="consent-actions"><button className="consent-deny" disabled={busy} onClick={() => respond('denied')}>Decline all</button><button className="consent-allow" disabled={busy || selected.length === 0} onClick={() => respond('approved')}>{busy ? 'Submitting…' : 'Record my choices'}</button></div>
    <small className="consent-foot">No account or app installation is required to respond. This page does not request browser or Android permissions.</small>
  </section></main>;
}
