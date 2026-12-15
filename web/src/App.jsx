import React from 'react';
import { Routes, Route, Navigate } from 'react-router-dom';
import ConsentPage from './pages/Consent.jsx';
import GuardianPage from './pages/Guardian.jsx';

function Landing() {
  return <main className="consent-wrap"><section className="consent-card">
    <div className="consent-brand">SAURABH DEVICE CONTROL</div>
    <h1>Private, permission-first family safety</h1>
    <p>Review a family permission request or open the child-device Guardian status page.</p>
    <p className="consent-note">The Guardian page is currently a preview. Family pairing and live device status are not connected yet.</p>
    <p><a href="#/guardian">Open Child Guardian status</a></p>
  </section></main>;
}
export default function App() {
  return <Routes>
    <Route path="/" element={<Landing />} />
    <Route path="/consent/:token" element={<ConsentPage />} />
    <Route path="/guardian" element={<GuardianPage />} />
    <Route path="*" element={<Navigate to="/" replace />} />
  </Routes>;
}
