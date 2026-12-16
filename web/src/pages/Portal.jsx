import React, { useEffect, useRef, useState } from 'react'; import { Link, useParams, useNavigate } from 'react-router-dom'; import QRCode from 'qrcode';
import { api, ago, fmtBytes, tokens } from '../api.js'; import { useApi } from '../hooks.js'; import { Err, Badge, Card, Table } from '../ui.jsx'; import { useMe } from '../App.jsx';
const PURPOSE = { camera: 'Lets you start a camera assistance session.', microphone: 'Lets you start a voice assistance session.', location: 'Reported to you so you know whether location is available.', media: 'Allows photo and video sync that you start yourself.', notifications: 'Lets the app alert you to requests and sync status.' };
const STATUS = { granted: 'Granted', limited: 'Limited access', denied: 'Denied', unavailable: 'Unavailable' };

export function Devices() {
  const { data, error, reload } = useApi('/devices'); const [pair, setPair] = useState(null), [qr, setQr] = useState(''), [e, setE] = useState(''), [adding, setAdding] = useState(false);
  const add = async () => { if (adding) return; setAdding(true); setE(''); try { const p = await api('/devices/pairing', { method: 'POST' }); setPair(p); setQr(await QRCode.toDataURL('sdc://pair?code=' + p.token, { margin: 1, width: 220 })); await reload(); } catch (x) { setE(x.message); } finally { setAdding(false); } };
  useEffect(() => { if (!pair) return; const t = setTimeout(() => setPair(null), pair.expires_in * 1000); return () => clearTimeout(t); }, [pair]);
  return (<><h1>My devices</h1><Err e={error || e} /><p><button className="btn" disabled={adding} onClick={add}>{adding ? "Creating…" : "Add device"}</button></p>
    {pair && <Card title="Pair a device" right={<button className="link" onClick={() => setPair(null)}>Close</button>}>
      <div className="pair"><img src={qr} alt="Pairing QR code" width="220" height="220" /><div><p>Open SDC Companion, sign in with this account and scan the code, or enter it manually. Works once, for 5 minutes.</p><code className="code">{pair.token}</code></div></div></Card>}
    <Table rows={data} empty="No devices yet. Choose Add device to pair your first one." cols={[['Name', d => <Link to={'/app/device/' + d.id}>{d.name}</Link>], ['Model', d => [d.manufacturer, d.model].filter(Boolean).join(' ') || '—'], ['Status', d => !d.approved ? <Badge>Awaiting approval</Badge> : <Badge on={d.online}>{d.online ? 'Online' : 'Offline'}</Badge>], ['Last active', d => ago(d.last_seen_at)]]} /></>);
}
export function DeviceDetail() {
  const { id } = useParams(), nav = useNavigate(); const { data: d, error, reload } = useApi('/devices/' + id); const { data: hist } = useApi(`/devices/${id}/permissions/history`, 30000);
  const [name, setName] = useState(''), [e, setE] = useState(''), [busy, setBusy] = useState(false);
  const act = (fn) => async (ev) => { ev?.preventDefault(); if (busy) return; setBusy(true); setE(''); try { await fn(ev); } catch (x) { setE(x.message); } finally { setBusy(false); } };
  if (!d) return <Err e={error} />;
  return (<><p><Link to="/app">← Devices</Link></p><h1>{d.name} <Badge on={d.online}>{d.online ? 'Online' : 'Offline'}</Badge></h1><Err e={e} />
    <div className="grid2"><Card title="Device information"><dl>{[['Manufacturer', d.manufacturer], ['Model', d.model], ['Android version', d.os_version], ['App version', d.app_version], ['Screen', d.screen], ['Battery', d.battery_pct != null && d.battery_pct + '%'], ['Free storage', d.storage_free_mb != null && fmtBytes(d.storage_free_mb * 1e6)], ['Last active', ago(d.last_seen_at)], ['Registered', new Date(d.created_at).toLocaleDateString()]].map(([k, v]) => <React.Fragment key={k}><dt>{k}</dt><dd>{v || 'Not reported'}</dd></React.Fragment>)}</dl></Card>
      <Card title="Manage"><form className="inline" onSubmit={act(async (ev) => { await api('/devices/' + id, { method: 'PATCH', body: { name } }); setName(''); reload(); })}><input placeholder="New device name" value={name} required maxLength={60} onChange={x => setName(x.target.value)} /><button className="btn" disabled={busy}>{busy ? "Saving…" : "Rename"}</button></form>
        <p className="small muted">Disconnecting stops sync, ends any session and removes the device from your account.</p>
        <button className="btn danger" onClick={act(async () => { if (confirm('Disconnect this device?')) { await api(`/devices/${id}/disconnect`, { method: 'POST' }); nav('/app'); } })}>Disconnect device</button></Card></div>
    <Card title="Permissions reported by the device"><p className="small muted">These are read from the device itself. To change one, use Android’s app settings; the change shows here.</p>
      <Table rows={['camera', 'microphone', 'location', 'media', 'notifications'].map(p => ({ id: p, p, s: d.permissions.find(x => x.permission === p) }))} cols={[['Permission', r => r.p], ['Status', r => r.s ? <Badge on={['granted', 'limited'].includes(r.s.status)}>{STATUS[r.s.status]}</Badge> : <Badge>Not reported</Badge>], ['Why it matters', r => PURPOSE[r.p]], ['Updated', r => ago(r.s?.updated_at)]]} /></Card>
    <Card title="Permission history"><Table rows={hist} empty="No changes recorded." cols={[['When', r => new Date(r.created_at).toLocaleString()], ['Permission', r => r.metadata.permission], ['New status', r => r.metadata.status]]} /></Card></>);
}
export function Sessions() {
  const { me } = useMe(); const { data, error, reload } = useApi('/sessions', 5000); const [e, setE] = useState(''), [busyPath, setBusyPath] = useState('');
  const call = async (path, body) => { if (busyPath) return; setBusyPath(path); setE(''); try { await api(path, { method: 'POST', body }); await reload(); } catch (x) { setE(x.message); } finally { setBusyPath(''); } };
  const active = (data || []).filter(s => s.status === 'active');
  return (<><h1>Assistance sessions</h1><Err e={error || e} />
    {active.map(s => <div key={s.id} className="live" role="status"><span><b>● {s.kind} session is live.</b> You can end it at any time.</span><button className="btn danger" disabled={!!busyPath} onClick={() => call(`/sessions/${s.id}/end`)}>{busyPath ? "Ending…" : "End session"}</button></div>)}
    <Table rows={data} empty="No assistance requests." cols={[['Requested', s => new Date(s.requested_at).toLocaleString()], ['Type', s => s.kind], ['Status', s => s.status],
      ['Action', s => s.status === 'requested' && s.user_id === me.id ? <span className="inline"><button className="btn" disabled={!!busyPath} onClick={() => call(`/sessions/${s.id}/approve`, { approve: true })}>{busyPath ? "Working…" : "Approve"}</button><button className="btn ghost" disabled={!!busyPath} onClick={() => call(`/sessions/${s.id}/approve`, { approve: false })}>Deny</button></span> : ['approved', 'active'].includes(s.status) ? <button className="btn ghost" disabled={!!busyPath} onClick={() => call(`/sessions/${s.id}/end`)}>End</button> : '—']]} /></>);
}
function Thumb({ m, path = '/media/' }) {
  const [u, setU] = useState(''); useEffect(() => { if (m.mime_type?.startsWith('image/')) api(path + m.id + '/url').then(r => setU(r.url)).catch(() => {}); }, [m.id]);
  return u ? <img className="thumb" src={u} alt={m.file_name} loading="lazy" /> : <span className="thumb ph">{m.mime_type?.startsWith('video/') ? 'Video' : 'File'}</span>;
}
export { Thumb };
export function MyMedia() {
  const { data, error, reload } = useApi('/media'); const [e, setE] = useState(''), [deletingId, setDeletingId] = useState('');
  return (<><h1>My synced media</h1><p className="muted">Only files you chose to sync appear here. Deleting removes the uploaded copy; the original stays on your device.</p><Err e={error || e} />
    <Table rows={data} empty="No synced media." cols={[['Preview', m => <Thumb m={m} />], ['File', m => m.file_name], ['Size', m => fmtBytes(m.size_bytes)], ['Status', m => m.status], ['Uploaded', m => ago(m.uploaded_at)],
      ['', m => <button className="btn ghost" disabled={!!deletingId} onClick={async () => { if (confirm('Delete uploaded copy?')) { setDeletingId(m.id); try { await api('/media/' + m.id, { method: 'DELETE' }); await reload(); } catch (x) { setE(x.message); } finally { setDeletingId(''); } } }}>{deletingId === m.id ? 'Deleting…' : 'Delete'}</button>]]} /></>);
}
export function BrowserPerms() {
  const [st, setSt] = useState({}), [stream, setStream] = useState(null), [e, setE] = useState(''), [info, setInfo] = useState({}), v = useRef();
  const names = { camera: 'camera', microphone: 'microphone', geolocation: 'location', notifications: 'notifications' };
  const refresh = async () => { const o = {}; for (const n of Object.keys(names)) { try { o[n] = (await navigator.permissions.query({ name: n })).state; } catch { o[n] = 'unavailable'; } } setSt(o); };
  useEffect(() => { refresh(); const i = { Browser: navigator.userAgent, Screen: `${screen.width}×${screen.height}` }; (async () => { try { const b = await navigator.getBattery(); i.Battery = Math.round(b.level * 100) + '%'; } catch { } try { const s = await navigator.storage.estimate(); i.Storage = fmtBytes(s.quota - s.usage) + ' free for this site'; } catch { } setInfo(i); })(); return () => stream?.getTracks().forEach(t => t.stop()); }, []);
  useEffect(() => { if (v.current) v.current.srcObject = stream; }, [stream]);
  const preview = async () => { setE(''); try { setStream(await navigator.mediaDevices.getUserMedia({ video: true })); refresh(); } catch (x) { setE('Camera not available: ' + x.message); refresh(); } };
  const stop = () => { stream?.getTracks().forEach(t => t.stop()); setStream(null); };
  const ask = async (n) => { setE(''); try { if (n === 'microphone') (await navigator.mediaDevices.getUserMedia({ audio: true })).getTracks().forEach(t => t.stop()); else if (n === 'geolocation') await new Promise((a, b) => navigator.geolocation.getCurrentPosition(a, b)); else if (n === 'notifications') await Notification.requestPermission(); else return preview(); } catch (x) { setE(x.message); } refresh(); };
  return (<><h1>This browser</h1><p className="muted">Permissions for this browser only. Nothing is sent anywhere; the camera preview stays on your screen.</p><Err e={e} />
    <Table rows={Object.keys(names).map(k => ({ id: k, k }))} cols={[['Permission', r => names[r.k]], ['Browser status', r => <Badge on={st[r.k] === 'granted' ? true : st[r.k] === 'denied' ? false : undefined}>{st[r.k] || '…'}</Badge>], ['', r => st[r.k] === 'denied' ? <span className="small muted">Change in browser site settings</span> : <button className="btn ghost" onClick={() => ask(r.k)}>Request</button>]]} />
    {stream && <Card title="Local camera preview" right={<button className="btn danger" onClick={stop}>Stop camera</button>}><video ref={v} autoPlay playsInline muted className="video" /></Card>}
    <Card title="Browser and screen"><dl>{Object.entries(info).map(([k, val]) => <React.Fragment key={k}><dt>{k}</dt><dd>{val}</dd></React.Fragment>)}</dl></Card></>);
}
export function Notifications() {
  const { data, error, reload } = useApi('/me/notifications', 15000); const [busyId, setBusyId] = useState(''), [e, setE] = useState('');
  return (<><h1>Notifications</h1><Err e={error || e} /><Table rows={data} empty="No notifications." cols={[['When', n => ago(n.created_at)], ['Message', n => <><b>{n.title}</b><br />{n.body}</>], ['', n => !n.read_at && <button className="btn ghost" disabled={!!busyId} onClick={async () => { setBusyId(n.id); setE(''); try { await api('/me/notifications/' + n.id + '/read', { method: 'POST' }); await reload(); } catch (x) { setE(x.message); } finally { setBusyId(''); } }}>{busyId === n.id ? 'Saving…' : 'Mark read'}</button>]]} /></>);
}
export function SecurityPage() {
  const { data, error } = useApi('/me/security', 30000); const { data: devs } = useApi('/devices', 30000);
  return (<><h1>Security</h1><Err e={error} />
    <Card title="Connected devices"><Table rows={devs} empty="No devices." cols={[['Device', d => d.name], ['Last active', d => ago(d.last_seen_at)], ['', d => <Link to={'/app/device/' + d.id}>Manage</Link>]]} /></Card>
    <Card title="Recent logins"><Table rows={data?.logins} cols={[['When', l => new Date(l.created_at).toLocaleString()], ['Browser', l => l.metadata?.ua || '—']]} /></Card>
    <Card title="Account activity"><Table rows={data?.activity} cols={[['When', a => new Date(a.created_at).toLocaleString()], ['Action', a => a.action]]} /></Card></>);
}
export function Account() {
  const { me, loadMe, logout } = useMe(); const [n, setN] = useState(me.display_name || ''), [c, setC] = useState(''), [e, setE] = useState(''), [m, setM] = useState(''), [busy, setBusy] = useState(false);
  return (<><h1>Account</h1><Err e={e} />{m && <p className="ok">{m}</p>}
    <Card title="Profile"><p>{me.email} · {me.email_verified ? 'Email verified' : 'Email not verified'}</p><form className="inline" onSubmit={async (ev) => { ev.preventDefault(); if (busy) return; setBusy(true); setE(''); try { await api('/me', { method: 'PATCH', body: { display_name: n } }); await loadMe(); setM('Profile saved.'); } catch (x) { setE(x.message); } finally { setBusy(false); } }}><input value={n} required maxLength={60} placeholder="Display name" onChange={x => setN(x.target.value)} /><button className="btn" disabled={busy}>{busy ? "Saving…" : "Save changes"}</button></form></Card>
    <Card title="Delete account"><p className="small muted">Deletes your account, devices, logs and uploaded media permanently.</p><form className="inline" onSubmit={async (ev) => { ev.preventDefault(); try { await api('/me', { method: 'DELETE', body: { confirm: c } }); tokens.clear(); logout(); } catch (x) { setE(x.message); } }}><input placeholder="Type DELETE" value={c} onChange={x => setC(x.target.value)} /><button className="btn danger" disabled={c !== 'DELETE'}>Delete account</button></form></Card></>);
}


const CONSENT_CHOICES = [
  ['location_once','One-time location'],
  ['selected_media','Files selected by recipient'],
  ['camera_live','Live camera (foreground only)'],
  ['microphone_live','Live microphone (foreground only)']
];
export function ConsentRequests() {
  const { data, error, reload } = useApi('/consent/mine', 10000);
  const [purpose, setPurpose] = useState('Temporary support session requested by the device owner');
  const [duration, setDuration] = useState(10);
  const [requested, setRequested] = useState(['location_once']);
  const [link, setLink] = useState('');
  const [busy, setBusy] = useState(false), [e, setE] = useState('');
  const create = async (ev) => {
    ev.preventDefault(); setBusy(true); setE(''); setLink('');
    try {
      const result = await api('/consent', { method: 'POST', body: { purpose, duration_minutes: Number(duration), requested } });
      setLink(window.location.origin + window.location.pathname + '#/consent/' + result.token);
      reload();
    } catch (x) { setE(x.message); } finally { setBusy(false); }
  };
  return (<><h1>Consent links</h1><p className="muted">Create a one-time link. The recipient chooses each permission. Approval never starts a sensor or shares a file by itself.</p><Err e={error || e} />
    <Card title="Create a permission request"><form onSubmit={create}>
      <label>Purpose / reason</label><input value={purpose} onChange={ev => setPurpose(ev.target.value)} minLength={5} maxLength={180} required />
      <label>Requested capabilities</label><div className="consent-options">{CONSENT_CHOICES.map(([key,label]) => <label className="consent-option" key={key}><input type="checkbox" checked={requested.includes(key)} onChange={ev => setRequested(old => ev.target.checked ? [...old,key] : old.filter(x => x !== key))}/><span><strong>{label}</strong></span></label>)}</div>
      <label>Maximum session duration</label><select value={duration} onChange={ev => setDuration(Number(ev.target.value))}><option value={1}>1 minute</option><option value={5}>5 minutes</option><option value={10}>10 minutes</option><option value={15}>15 minutes</option><option value={30}>30 minutes</option></select>
      <button className="btn" disabled={busy || requested.length === 0}>{busy ? 'Creating…' : 'Create consent link'}</button>
    </form></Card>
    {link && <Card title="Share this link"><p className="small muted">It expires in 15 minutes and can be answered once.</p><input readOnly value={link} onFocus={ev => ev.target.select()} /><button className="btn" onClick={async () => { try { await navigator.clipboard.writeText(link); setE('Link copied.'); } catch { setE('Select and copy the link manually.'); } }}>Copy link</button></Card>}
    <Card title="Recent consent requests"><Table rows={data} empty="No consent requests created yet." cols={[['Created', r => ago(r.created_at)], ['Purpose', r => r.purpose], ['Requested', r => r.requested.map(k => CONSENT_CHOICES.find(x => x[0] === k)?.[1] || k).join(', ')], ['Status', r => r.status], ['Approved', r => (r.approved || []).join(', ') || '—'], ['Expires', r => new Date(r.expires_at).toLocaleString()], ['', r => ['pending','approved'].includes(r.status) ? <button className="btn danger" onClick={async () => { try { await api('/consent/' + r.id + '/revoke', { method: 'POST' }); reload(); } catch (x) { setE(x.message); } }}>Revoke</button> : '—']]} /></Card>
  </>);
}
