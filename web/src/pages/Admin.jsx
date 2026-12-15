import React, { useEffect, useState } from 'react'; import { Link, useParams } from 'react-router-dom'; import { api, ago, fmtBytes } from '../api.js'; import { useApi } from '../hooks.js'; import { Err, Badge, Card, Table } from '../ui.jsx'; import { Thumb } from './Portal.jsx';
export function Overview() {
  const { data: s, error } = useApi('/admin/stats', 10000); if (!s) return <Err e={error} />;
  const cards = [['Registered users', s.users], ['Registered devices', s.devices], ['Online now', s.online], ['Offline', s.offline], ['Active sessions', s.active_sessions], ['Pending approvals', s.pending_pairings], ['Authorized media', fmtBytes(s.media_bytes)]];
  return (<><h1>Overview</h1><div className="stats">{cards.map(([k, v]) => <div className="stat" key={k}><b>{v}</b><span>{k}</span></div>)}</div>
    <Card title="Recent security events"><Table rows={s.recent_security_events} empty="No security events." cols={[['When', e => ago(e.created_at)], ['Event', e => e.type], ['Severity', e => <Badge on={e.severity === 'info' ? undefined : false}>{e.severity}</Badge>]]} /></Card></>);
}
export function Devices() {
  const { data, error, reload } = useApi('/admin/devices'); const [q, setQ] = useState(''), [f, setF] = useState('all');
  const rows = (data || []).filter(d => (f === 'all' || (f === 'online') === d.online) && [d.name, d.model, d.manufacturer].join(' ').toLowerCase().includes(q.toLowerCase()));
  return (<><h1>Devices</h1><Err e={error} /><div className="inline"><input placeholder="Search devices" value={q} onChange={x => setQ(x.target.value)} /><select value={f} onChange={x => setF(x.target.value)}><option value="all">All</option><option value="online">Online</option><option value="offline">Offline</option></select></div>
    <Table rows={rows} empty="No matching devices." cols={[['Name', d => <Link to={'/admin/device/' + d.id}>{d.name}</Link>], ['Model', d => [d.manufacturer, d.model].filter(Boolean).join(' ') || '—'], ['App', d => d.app_version || '—'], ['Status', d => !d.approved ? <Badge>Pending</Badge> : <Badge on={d.online}>{d.online ? 'Online' : 'Offline'}</Badge>], ['Last seen', d => ago(d.last_seen_at)],
      ['', d => !d.approved && <button className="btn" onClick={async () => { await api(`/admin/devices/${d.id}/approve`, { method: 'POST' }); reload(); }}>Approve</button>]]} /></>);
}
export function DeviceDetail() {
  const { id } = useParams(); const { data: d, error, reload } = useApi('/admin/devices/' + id); const [e, setE] = useState(''), [m, setM] = useState('');
  const request = async (kind) => { setE(''); setM(''); try { await api('/sessions', { method: 'POST', body: { device_id: id, kind } }); setM('Request sent. The user must approve it on their device.'); reload(); } catch (x) { setE(x.message); } };
  const view = async (mid) => { try { window.open((await api(`/admin/media/${mid}/url`)).url, '_blank', 'noopener'); } catch (x) { setE(x.message); } };
  if (!d) return <Err e={error} />; const perm = (p) => d.permissions.find(x => x.permission === p)?.status;
  return (<><p><Link to="/admin/devices">← Devices</Link></p><h1>{d.name} <Badge on={d.online}>{d.online ? 'Online' : 'Offline'}</Badge></h1><Err e={e} />{m && <p className="ok">{m}</p>}
    <div className="grid2"><Card title="Overview"><dl>{[['Manufacturer', d.manufacturer], ['Model', d.model], ['OS version', d.os_version], ['App version', d.app_version], ['Registered', new Date(d.created_at).toLocaleDateString()], ['Last seen', ago(d.last_seen_at)]].map(([k, v]) => <React.Fragment key={k}><dt>{k}</dt><dd>{v || 'Not reported'}</dd></React.Fragment>)}</dl></Card>
      <Card title="Permissions"><Table rows={['camera', 'microphone', 'location', 'media', 'notifications'].map(p => ({ id: p, p }))} cols={[['Permission', r => r.p], ['Status', r => <Badge on={['granted', 'limited'].includes(perm(r.p))}>{perm(r.p) || 'Not reported'}</Badge>]]} />
        <p className="small muted">A session can only be requested where the user granted the permission, and it starts only after they approve.</p>
        <span className="inline"><button className="btn" disabled={perm('camera') !== 'granted'} onClick={() => request('camera')}>Request camera session</button><button className="btn ghost" disabled={perm('microphone') !== 'granted'} onClick={() => request('microphone')}>Request microphone session</button></span></Card></div>
    <Card title="Authorized media"><Table rows={d.media} empty="The user has not synced any media." cols={[['Preview', x => <Thumb m={x} path="/admin/media/" />], ['File', x => x.file_name], ['Type', x => x.mime_type], ['Size', x => fmtBytes(x.size_bytes)], ['Uploaded', x => ago(x.uploaded_at)], ['', x => <button className="btn ghost" onClick={() => view(x.id)}>Open</button>]]} /></Card>
    <Card title="Session history"><Table rows={d.sessions} empty="No sessions." cols={[['Requested', s => new Date(s.requested_at).toLocaleString()], ['Type', s => s.kind], ['Status', s => s.status], ['Duration', s => s.started_at && s.ended_at ? Math.round((new Date(s.ended_at) - new Date(s.started_at)) / 60000) + ' min' : '—'], ['Approved', s => s.approved_at ? 'Yes' : 'No']]} /></Card></>);
}
export function Users() { const { data, error } = useApi('/admin/users', 0); return (<><h1>Users</h1><Err e={error} /><Table rows={data} cols={[['Email', u => u.email], ['Name', u => u.display_name || '—'], ['Joined', u => new Date(u.created_at).toLocaleDateString()]]} /></>); }
export function Sessions() {
  const { data, error, reload } = useApi('/sessions', 5000);
  return (<><h1>Live assistance sessions</h1><Err e={error} /><Table rows={data} empty="No sessions. Request one from a device page." cols={[['Requested', s => new Date(s.requested_at).toLocaleString()], ['Type', s => s.kind], ['Status', s => <Badge on={s.status === 'active' ? true : undefined}>{s.status}</Badge>], ['', s => ['requested', 'approved', 'active'].includes(s.status) && <button className="btn danger" onClick={async () => { await api(`/sessions/${s.id}/end`, { method: 'POST' }); reload(); }}>End</button>]]} /></>);
}
export function SecurityCenter() { const { data, error } = useApi('/admin/security-events', 15000); return (<><h1>Security center</h1><Err e={error} /><Table rows={data} empty="No security events." cols={[['When', e => new Date(e.created_at).toLocaleString()], ['Event', e => e.type], ['Severity', e => e.severity], ['Details', e => JSON.stringify(e.metadata)]]} /></>); }
export function Audit() { const { data, error } = useApi('/admin/audit-logs', 15000); return (<><h1>Activity logs</h1><Err e={error} /><Table rows={data} cols={[['When', a => new Date(a.created_at).toLocaleString()], ['Action', a => a.action], ['Details', a => JSON.stringify(a.metadata)], ['IP', a => a.ip || '—']]} /></>); }


const REMOTE_DEFAULTS = {
  version: 1,
  brand: { name: 'SAURABH DEVICE CONTROL', tagline: 'Family safety, with clarity.' },
  messages: { dashboardNotice: '', supportMessage: '' },
  features: {
    deviceStatus: true, batteryStatus: true, screenTimeSummaries: true,
    locationSharing: false, safeZones: false, appUsageReports: false,
    appRestrictions: false, webFiltering: false, activityAlerts: true,
    selectedFileSharing: true, liveCamera: false, liveMicrophone: false,
    screenMirroring: false
  }
};
const REMOTE_FEATURE_STATUS = [
  ['deviceStatus','Device status'], ['batteryStatus','Battery status'],
  ['screenTimeSummaries','Screen-time summaries'], ['locationSharing','Location sharing'],
  ['safeZones','Safe zones'], ['appUsageReports','App usage reports'],
  ['appRestrictions','App restrictions'], ['webFiltering','Web filtering'],
  ['activityAlerts','Activity alerts'], ['selectedFileSharing','Child-selected file sharing']
];
export function RemoteConfig() {
  const [config, setConfig] = useState(null), [error, setError] = useState(''), [message, setMessage] = useState(''), [busy, setBusy] = useState(false);
  useEffect(() => {
    let alive = true;
    api('/admin/app-config').then(r => {
      if (!alive) return;
      setConfig({ ...REMOTE_DEFAULTS, ...(r.config || {}),
        brand: { ...REMOTE_DEFAULTS.brand, ...(r.config?.brand || {}) },
        messages: { ...REMOTE_DEFAULTS.messages, ...(r.config?.messages || {}) },
        features: { ...REMOTE_DEFAULTS.features, ...(r.config?.features || {}) }
      });
    }).catch(e => { if (alive) setError(e.message); });
    return () => { alive = false; };
  }, []);
  const setPart = (part, key, value) => setConfig(old => ({ ...old, [part]: { ...old[part], [key]: value } }));
  const save = async (ev) => {
    ev.preventDefault(); setBusy(true); setError(''); setMessage('');
    try {
      const result = await api('/admin/app-config', { method: 'PUT', body: config });
      setConfig({ ...config, ...result.config }); setMessage('Cloud configuration saved. Supported app notices update on the next refresh.');
    } catch (e) { setError(e.message); }
    finally { setBusy(false); }
  };
  if (!config) return <><h1>Cloud configuration</h1><Err e={error || 'Loading configuration…'} /></>;
  return <><h1>Cloud configuration</h1>
    <p className="muted">Manage supported branding, notices and feature availability remotely. These switches do not grant Android permissions or turn on features that are not implemented in the installed app.</p>
    <Err e={error} />{message && <p className="ok" role="status">{message}</p>}
    <form onSubmit={save}>
      <Card title="Branding">
        <label>App name<input maxLength={40} value={config.brand.name} onChange={e => setPart('brand','name',e.target.value)} required /></label>
        <label>Tagline<input maxLength={100} value={config.brand.tagline} onChange={e => setPart('brand','tagline',e.target.value)} /></label>
      </Card>
      <Card title="Cloud messages">
        <label>Dashboard notice<input maxLength={240} value={config.messages.dashboardNotice} onChange={e => setPart('messages','dashboardNotice',e.target.value)} placeholder="Optional notice shown in Parent and Child apps" /></label>
        <label>Support message<input maxLength={240} value={config.messages.supportMessage} onChange={e => setPart('messages','supportMessage',e.target.value)} placeholder="Optional support information" /></label>
      </Card>
      <Card title="Feature availability">
        <div className="grid2">{REMOTE_FEATURE_STATUS.map(([key,label]) => <div className="consent-option" key={key}><span><strong>{label}</strong></span><span className={'badge ' + (config.features[key] ? 'ok' : '')}>{config.features[key] ? 'Available in app' : 'Not available yet'}</span></div>)}</div>
        <p className="small muted">This registry is informational in this release. Only branding and dashboard messages can currently be changed remotely. Feature availability will become configurable only after each capability is implemented and tested in the app.</p>
      </Card>
      <button className="btn" disabled={busy}>{busy ? 'Saving…' : 'Save cloud settings'}</button>
    </form>
  </>;
}
