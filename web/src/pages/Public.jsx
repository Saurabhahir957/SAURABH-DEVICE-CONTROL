import React from 'react'; import { Link, useLocation } from 'react-router-dom'; import { useMe } from '../App.jsx';
const EMAIL = import.meta.env.VITE_CONTACT_EMAIL;
const PAGES = {
  about: ['About SDC', ['SAURABH DEVICE CONTROL is a consent-based platform for managing your own devices and getting remote help when you ask for it.', 'Nothing is collected in the background. Every capability starts from a permission you grant on your device and can take back at any moment.']],
  features: ['Features', ['Device registry with real online/offline status from live heartbeats.', 'Permission center showing what the device itself reports for camera, microphone, location, media and notifications.', 'Photo and video sync that you start, pause, stop and delete, with limited-access mode supported.', 'Assistance sessions that only begin after you approve them, with a one-tap End Session.', 'Full activity history for every sensitive action, on both the user and admin side.']],
  'how-it-works': ['How it works', ['Create an account and verify your email.', 'In the portal choose Add device. You get a QR code and a code that works for 5 minutes, once.', 'Sign in to the SDC Companion app on the same account and scan it. The device appears in your portal.', 'Grant only the permissions you want, in Android’s own permission dialogs.', 'If an admin asks for a camera or microphone session, you see the request and choose Approve or Deny.']],
  security: ['Security', ['Pairing codes are random, hashed on our servers, single-use and expire in 5 minutes.', 'Admin access is checked on the server against a role table that users cannot edit. Database rules stop users reading each other’s data.', 'Media is stored in a private bucket. Admins see only files you have synced, through links that expire in 60 seconds.', 'Every admin view of a device or file is written to an audit log.', 'Revoking a permission or disconnecting a device stops sync jobs and ends sessions immediately.']],
  privacy: ['Privacy policy', ['Draft for your legal review before launch.', 'We store your account email, the devices you register, the permission states they report, files you choose to sync, and activity logs of actions on your account.', 'We do not access your camera, microphone, location or files unless you grant the permission on the device and start the feature.', 'You can delete uploaded files at any time, and deleting your account removes your data and uploaded media.']],
  terms: ['Terms and conditions', ['Draft for your legal review before launch.', 'Use SDC only on devices you own or are authorised to manage, and only with the consent of the device’s user.', 'Covert monitoring, bypassing OS permissions and accessing another person’s device without their approval are prohibited and grounds for account removal.']],
  contact: ['Contact', [EMAIL ? 'Email us and we will reply as soon as we can.' : 'Contact email is not configured yet (set VITE_CONTACT_EMAIL).']],
};
export function Public({ page, children }) {
  const { me } = useMe(); const loc = useLocation(); const [t, body] = PAGES[page] || [];
  return (<div className="pub"><header className="nav"><Link to="/" className="brand">SDC</Link>
    <nav>{['features', 'how-it-works', 'security', 'about', 'contact'].map(p => <Link key={p} to={'/' + p} className={loc.pathname === '/' + p ? 'on' : ''}>{PAGES[p][0]}</Link>)}</nav>
    <div>{me ? <Link className="btn" to="/app">Open portal</Link> : <><Link to="/login">Log in</Link> <Link className="btn" to="/register">Create account</Link></>}</div></header>
    <div className="pubmain">{children || <article className="prose"><h1>{t}</h1>{page === 'how-it-works' ? <ol>{body.map(b => <li key={b}>{b}</li>)}</ol> : body.map(b => <p key={b}>{b}</p>)}{page === 'contact' && EMAIL && <p><a className="btn" href={`mailto:${EMAIL}`}>{EMAIL}</a></p>}</article>}</div>
    <footer><span>© SAURABH DEVICE CONTROL</span><span><Link to="/privacy">Privacy</Link> <Link to="/terms">Terms</Link> <Link to="/security">Security</Link></span></footer></div>);
}
export function Home() {
  return (<>
    <section className="hero"><div><h1>Your devices. Your say.</h1>
      <p className="lead">SDC lets you manage your own Android devices and get remote help, and nothing happens on a device until its owner allows it.</p>
      <p><Link className="btn" to="/register">Create account</Link> <Link className="btn ghost" to="/how-it-works">See how pairing works</Link></p></div>
      <div className="ledger" aria-label="How an assistance session starts"><h2>How a session starts</h2><ol>
        <li><b>Admin requests</b><span>Camera or microphone, only if you already granted it on the device.</span></li>
        <li><b>You decide</b><span>Approve or deny. No answer within 5 minutes and it expires.</span></li>
        <li><b>Indicator stays on</b><span>The session is visible for as long as it runs.</span></li>
        <li><b>You end it</b><span>One tap, from either side, at any time.</span></li></ol></div></section>
    <section className="grid3">
      <div className="card"><h3>Consent first</h3><p>Registering an account is not consent. Each permission is granted separately on the device, in Android’s own dialogs.</p></div>
      <div className="card"><h3>Honest status</h3><p>Online means the device checked in within the last 90 seconds, not that it exists in a database.</p></div>
      <div className="card"><h3>You keep control</h3><p>Pause sync, delete uploads, revoke access or disconnect a device in one step.</p></div></section>
    <section className="prose"><h2>Security and consent</h2><p>Pairing codes are single-use and expire in 5 minutes. Admins see only files you chose to sync, and every admin action is logged. <Link to="/security">Read the security overview</Link>.</p></section></>);
}
