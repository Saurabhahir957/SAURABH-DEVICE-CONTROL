import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { Routes, Route, Navigate, Outlet, Link, useLocation } from 'react-router-dom';
import { api, tokens } from './api.js';
import ConsentPage from './pages/Consent.jsx';
import GuardianPage from './pages/Guardian.jsx';
import { Login, Register } from './pages/Auth.jsx';
import { Public, Home } from './pages/Public.jsx';
import {
  Devices as PortalDevices, DeviceDetail as PortalDeviceDetail, Sessions as PortalSessions,
  MyMedia, BrowserPerms, Notifications, SecurityPage, Account, ConsentRequests
} from './pages/Portal.jsx';
import {
  Overview, Devices as AdminDevices, DeviceDetail as AdminDeviceDetail,
  Users, Sessions as AdminSessions, SecurityCenter, Audit, RemoteConfig
} from './pages/Admin.jsx';

const MeContext = createContext(null);
export const useMe = () => useContext(MeContext);

function MeProvider({ children }) {
  const [me, setMe] = useState(null);
  const [ready, setReady] = useState(false);
  const loadMe = useCallback(async () => {
    const profile = await api('/me');
    setMe(profile);
    return profile;
  }, []);
  const logout = useCallback(() => {
    tokens.clear();
    setMe(null);
  }, []);
  useEffect(() => {
    let alive = true;
    if (!tokens.has()) { setReady(true); return () => { alive = false; }; }
    api('/me').then(profile => { if (alive) setMe(profile); })
      .catch(() => { if (alive) { tokens.clear(); setMe(null); } })
      .finally(() => { if (alive) setReady(true); });
    return () => { alive = false; };
  }, []);
  return <MeContext.Provider value={{ me, loadMe, logout, ready }}>{children}</MeContext.Provider>;
}

function RequireAuth() {
  const { me, ready } = useMe();
  if (!ready) return <div className="center">Loading your secure workspace…</div>;
  return me ? <Outlet /> : <Navigate to="/login" replace />;
}
function RequireAdmin() {
  const { me } = useMe();
  return me?.role ? <Outlet /> : <Navigate to="/app" replace />;
}
function PortalLayout() {
  const { me, logout } = useMe();
  const loc = useLocation();
  const links = [
    ['/app','Overview'], ['/app/devices','Devices'], ['/app/sessions','Assistance sessions'],
    ['/app/consent','Consent links'], ['/app/media','Selected files'], ['/app/permissions','Browser permissions'],
    ['/app/notifications','Notifications'], ['/app/security','Security'], ['/app/account','Account']
  ];
  return <div className="shell">
    <aside className="side"><Link to="/app" className="brand">SDC · PORTAL</Link>
      <small>{me?.email || 'Signed in'}</small>
      <nav>{links.map(([to,label]) => <Link key={to} to={to} className={loc.pathname === to ? 'active' : ''}>{label}</Link>)}</nav>
      <div className="spacer" />
      {me?.role && <Link to="/admin">Admin console</Link>}
      <button className="link" onClick={logout}>Sign out</button>
    </aside>
    <main className="content"><Outlet /></main>
  </div>;
}
function AdminLayout() {
  const { me, logout } = useMe();
  const loc = useLocation();
  const links = [
    ['/admin','Overview'], ['/admin/devices','Devices'], ['/admin/users','Users'],
    ['/admin/sessions','Sessions'], ['/admin/security','Security center'], ['/admin/audit','Audit logs'], ['/admin/settings','Cloud settings']
  ];
  return <div className="shell">
    <aside className="side"><Link to="/admin" className="brand">SDC · ADMIN</Link>
      <small>{me?.email}</small><nav>{links.map(([to,label]) => <Link key={to} to={to} className={loc.pathname === to ? 'active' : ''}>{label}</Link>)}</nav>
      <div className="spacer" /><Link to="/app">User portal</Link><button className="link" onClick={logout}>Sign out</button>
    </aside>
    <main className="content"><Outlet /></main>
  </div>;
}
function PortalOverview() {
  const { me } = useMe();
  return <><h1>Welcome{me?.display_name ? ', ' + me.display_name : ''}</h1>
    <p className="lead">Your devices, family links and approved assistance activity in one place.</p>
    <div className="grid3">
      <div className="card"><h3>Devices</h3><p>Register and manage your connected devices.</p><Link to="/app/devices">Open devices →</Link></div>
      <div className="card"><h3>Consent links</h3><p>Ask another device owner for a specific, time-limited permission.</p><Link to="/app/consent">Create request →</Link></div>
      <div className="card"><h3>Security</h3><p>Review account activity and connected device status.</p><Link to="/app/security">Review security →</Link></div>
    </div>
  </>;
}
function PublicPage({ page }) { return <Public page={page} />; }

export default function App() {
  return <MeProvider><Routes>
    <Route path="/" element={<Public page="home"><Home /></Public>} />
    <Route path="/features" element={<PublicPage page="features" />} />
    <Route path="/how-it-works" element={<PublicPage page="how-it-works" />} />
    <Route path="/security" element={<PublicPage page="security" />} />
    <Route path="/about" element={<PublicPage page="about" />} />
    <Route path="/privacy" element={<PublicPage page="privacy" />} />
    <Route path="/terms" element={<PublicPage page="terms" />} />
    <Route path="/contact" element={<PublicPage page="contact" />} />
    <Route path="/login" element={<Login />} />
    <Route path="/register" element={<Register />} />
    <Route path="/consent/:token" element={<ConsentPage />} />
    <Route path="/guardian" element={<GuardianPage />} />
    <Route element={<RequireAuth />}>
      <Route path="/app" element={<PortalLayout />}>
        <Route index element={<PortalOverview />} />
        <Route path="devices" element={<PortalDevices />} />
        <Route path="device/:id" element={<PortalDeviceDetail />} />
        <Route path="sessions" element={<PortalSessions />} />
        <Route path="consent" element={<ConsentRequests />} />
        <Route path="media" element={<MyMedia />} />
        <Route path="permissions" element={<BrowserPerms />} />
        <Route path="notifications" element={<Notifications />} />
        <Route path="security" element={<SecurityPage />} />
        <Route path="account" element={<Account />} />
      </Route>
      <Route element={<RequireAdmin />}>
        <Route path="/admin" element={<AdminLayout />}>
          <Route index element={<Overview />} />
          <Route path="devices" element={<AdminDevices />} />
          <Route path="device/:id" element={<AdminDeviceDetail />} />
          <Route path="users" element={<Users />} />
          <Route path="sessions" element={<AdminSessions />} />
          <Route path="security" element={<SecurityCenter />} />
          <Route path="audit" element={<Audit />} />
          <Route path="settings" element={<RemoteConfig />} />
        </Route>
      </Route>
    </Route>
    <Route path="*" element={<Navigate to="/" replace />} />
  </Routes></MeProvider>;
}
