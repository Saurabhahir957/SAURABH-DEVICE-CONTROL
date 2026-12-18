import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { Navigate, Route, Routes, Link, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { api, tokens } from './api.js';
import { Err } from './ui.jsx';
import { Login, Register } from './pages/Auth.jsx';
import {
  Devices, DeviceDetail, Sessions, MyMedia, BrowserPerms,
  Notifications, SecurityPage, Account, ConsentRequests
} from './pages/Portal.jsx';
import {
  Overview as AdminOverview, Devices as AdminDevices, DeviceDetail as AdminDeviceDetail,
  Users as AdminUsers, Sessions as AdminSessions, SecurityCenter, Audit
} from './pages/Admin.jsx';
import { Public, Home } from './pages/Public.jsx';
import ConsentPage from './pages/Consent.jsx';
import GuardianPage from './pages/Guardian.jsx';

const MeCtx = createContext({ me: null, loadMe: async () => null, logout: async () => {} });
export const useMe = () => useContext(MeCtx);

function MeProvider({ children }) {
  const [me, setMe] = useState(null);
  const [ready, setReady] = useState(false);

  const loadMe = useCallback(async () => {
    if (!tokens.has()) {
      setMe(null);
      setReady(true);
      return null;
    }
    try {
      const current = await api('/me');
      setMe(current);
      setReady(true);
      return current;
    } catch {
      tokens.clear();
      setMe(null);
      setReady(true);
      return null;
    }
  }, []);

  useEffect(() => { void loadMe(); }, [loadMe]);

  const logout = useCallback(async () => {
    try {
      if (tokens.has()) await api('/auth/logout', { method: 'POST' });
    } catch (_) {
      // Local credentials are always discarded, even if the API is unreachable.
    } finally {
      tokens.clear();
      setMe(null);
    }
  }, []);

  if (!ready) return <div className="auth"><p>Loading…</p></div>;
  return <MeCtx.Provider value={{ me, loadMe, logout }}>{children}</MeCtx.Provider>;
}

function RequireAuth({ children }) {
  const { me } = useMe();
  if (!me) return <Navigate to="/login" replace />;
  return children;
}

function RequireAdmin({ children }) {
  const { me } = useMe();
  if (!me) return <Navigate to="/login" replace />;
  if (!me.role) return <Navigate to="/app" replace />;
  return children;
}

function PortalShell() {
  const { me, logout } = useMe();
  const loc = useLocation();
  const nav = useNavigate();
  const links = [
    ['/app', 'Devices'],
    ['/app/sessions', 'Sessions'],
    ['/app/media', 'Media'],
    ['/app/consent', 'Consent links'],
    ['/app/browser', 'This browser'],
    ['/app/notifications', 'Notifications'],
    ['/app/security', 'Security'],
    ['/app/account', 'Account']
  ];
  return (
    <div className="shell">
      <header className="nav">
        <Link to="/app" className="brand">SDC</Link>
        <nav>
          {links.map(([to, label]) => (
            <Link key={to} to={to} className={loc.pathname === to || (to !== '/app' && loc.pathname.startsWith(to)) ? 'on' : ''}>
              {label}
            </Link>
          ))}
          {me?.role && <Link to="/admin">Admin</Link>}
        </nav>
        <div>
          <span className="small muted">{me?.email}</span>{' '}
          <button className="link" type="button" onClick={async () => { await logout(); nav('/'); }}>Log out</button>
        </div>
      </header>
      <main className="main"><Outlet /></main>
    </div>
  );
}

function AdminShell() {
  const { me, logout } = useMe();
  const loc = useLocation();
  const nav = useNavigate();
  const links = [
    ['/admin', 'Overview'],
    ['/admin/devices', 'Devices'],
    ['/admin/users', 'Users'],
    ['/admin/sessions', 'Sessions'],
    ['/admin/security', 'Security'],
    ['/admin/audit', 'Audit']
  ];
  return (
    <div className="shell">
      <header className="nav">
        <Link to="/admin" className="brand">SDC Admin</Link>
        <nav>
          {links.map(([to, label]) => (
            <Link key={to} to={to} className={loc.pathname === to ? 'on' : ''}>{label}</Link>
          ))}
          <Link to="/app">Portal</Link>
        </nav>
        <div>
          <span className="small muted">{me?.email}</span>{' '}
          <button className="link" type="button" onClick={async () => { await logout(); nav('/'); }}>Log out</button>
        </div>
      </header>
      <main className="main"><Outlet /></main>
    </div>
  );
}

function PublicPage({ page, children }) {
  return <Public page={page}>{children}</Public>;
}

export default function App() {
  return (
    <MeProvider>
      <Routes>
        <Route path="/" element={<PublicPage><Home /></PublicPage>} />
        <Route path="/about" element={<PublicPage page="about" />} />
        <Route path="/features" element={<PublicPage page="features" />} />
        <Route path="/how-it-works" element={<PublicPage page="how-it-works" />} />
        <Route path="/security" element={<PublicPage page="security" />} />
        <Route path="/privacy" element={<PublicPage page="privacy" />} />
        <Route path="/terms" element={<PublicPage page="terms" />} />
        <Route path="/contact" element={<PublicPage page="contact" />} />
        <Route path="/login" element={<Login />} />
        <Route path="/register" element={<Register />} />
        <Route path="/consent/:token" element={<ConsentPage />} />
        <Route path="/guardian" element={<GuardianPage />} />

        <Route path="/app" element={<RequireAuth><PortalShell /></RequireAuth>}>
          <Route index element={<Devices />} />
          <Route path="device/:id" element={<DeviceDetail />} />
          <Route path="sessions" element={<Sessions />} />
          <Route path="media" element={<MyMedia />} />
          <Route path="consent" element={<ConsentRequests />} />
          <Route path="browser" element={<BrowserPerms />} />
          <Route path="notifications" element={<Notifications />} />
          <Route path="security" element={<SecurityPage />} />
          <Route path="account" element={<Account />} />
        </Route>

        <Route path="/admin" element={<RequireAdmin><AdminShell /></RequireAdmin>}>
          <Route index element={<AdminOverview />} />
          <Route path="devices" element={<AdminDevices />} />
          <Route path="device/:id" element={<AdminDeviceDetail />} />
          <Route path="users" element={<AdminUsers />} />
          <Route path="sessions" element={<AdminSessions />} />
          <Route path="security" element={<SecurityCenter />} />
          <Route path="audit" element={<Audit />} />
        </Route>

        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </MeProvider>
  );
}
