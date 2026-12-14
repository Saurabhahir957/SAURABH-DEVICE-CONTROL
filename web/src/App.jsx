import React, { useEffect, useState, createContext, useContext } from 'react';
import { Routes, Route, Navigate, Link, NavLink, useNavigate, Outlet } from 'react-router-dom';
import { api, tokens } from './api.js';
import { Public, Home } from './pages/Public.jsx';
import { Login, Register } from './pages/Auth.jsx';
import * as P from './pages/Portal.jsx';
import * as A from './pages/Admin.jsx';
import Consent from './pages/Consent.jsx';

const Ctx = createContext(null);
export const useMe = () => useContext(Ctx);

function Shell({ links, title, admin }) {
  const [open, setOpen] = useState(false);
  const { me, logout } = useMe();
  return (<div className="shell">
    <aside className={open ? 'side open' : 'side'}>
      <Link to="/" className="brand">SDC</Link>
      <p className="muted small">{title}</p>
      <nav onClick={() => setOpen(false)}>{links.map(([to, label, end]) => <NavLink key={to} to={to} end={end}>{label}</NavLink>)}</nav>
      <div className="spacer" />
      {me.role && <NavLink to={admin ? '/app' : '/admin'}>{admin ? 'User portal' : 'Admin dashboard'}</NavLink>}
      <button className="link" onClick={logout}>Log out</button>
    </aside>
    <main>
      <header className="top">
        <button className="menu" aria-label="Menu" onClick={() => setOpen(!open)}>☰</button>
        <span className="muted small">{me.email}{me.role ? ` · ${me.role}` : ''}</span>
      </header>
      <div className="content"><Outlet /></div>
    </main>
  </div>);
}

function Guard({ admin, children }) {
  const { me } = useMe();
  if (!me) return <Navigate to="/login" replace />;
  if (admin && !me.role) return <Navigate to="/app" replace />;
  return children;
}

export default function App() {
  const [me, setMe] = useState(null), [ready, setReady] = useState(false);
  const nav = useNavigate();
  const loadMe = () => api('/me').then(setMe).catch(() => { tokens.clear(); setMe(null); }).finally(() => setReady(true));
  useEffect(() => { tokens.has() ? loadMe() : setReady(true); }, []);
  const logout = async () => {
    await api('/auth/logout', { method: 'POST' }).catch(() => {});
    tokens.clear(); setMe(null); nav('/');
  };
  if (!ready) return <p className="center muted">Loading…</p>;
  return (<Ctx.Provider value={{ me, logout, loadMe }}><Routes>
    <Route path="/consent" element={<Consent />} />
    <Route path="/" element={<Public><Home /></Public>} />
    {['about', 'features', 'how-it-works', 'security', 'privacy', 'terms', 'contact'].map(p => <Route key={p} path={p} element={<Public page={p} />} />)}
    <Route path="/login" element={<Public><Login /></Public>} />
    <Route path="/register" element={<Public><Register /></Public>} />
    <Route path="/app" element={<Guard><Shell title="User portal" links={[
      ['/app', 'Devices', true], ['/app/sessions', 'Assistance'], ['/app/media', 'My media'],
      ['/app/browser', 'This browser'], ['/app/notifications', 'Notifications'],
      ['/app/security', 'Security'], ['/app/account', 'Account']
    ]} /></Guard>}>
      <Route index element={<P.Devices />} />
      <Route path="device/:id" element={<P.DeviceDetail />} />
      <Route path="sessions" element={<P.Sessions />} />
      <Route path="media" element={<P.MyMedia />} />
      <Route path="browser" element={<P.BrowserPerms />} />
      <Route path="notifications" element={<P.Notifications />} />
      <Route path="security" element={<P.SecurityPage />} />
      <Route path="account" element={<P.Account />} />
    </Route>
    <Route path="/admin" element={<Guard admin><Shell admin title="Owner admin" links={[
      ['/admin', 'Overview', true], ['/admin/devices', 'Devices'], ['/admin/users', 'Users'],
      ['/admin/sessions', 'Sessions'], ['/admin/security', 'Security center'], ['/admin/audit', 'Activity logs']
    ]} /></Guard>}>
      <Route index element={<A.Overview />} />
      <Route path="devices" element={<A.Devices />} />
      <Route path="device/:id" element={<A.DeviceDetail />} />
      <Route path="users" element={<A.Users />} />
      <Route path="sessions" element={<A.Sessions />} />
      <Route path="security" element={<A.SecurityCenter />} />
      <Route path="audit" element={<A.Audit />} />
    </Route>
    <Route path="*" element={<Navigate to="/" />} />
  </Routes></Ctx.Provider>);
}
