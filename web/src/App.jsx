import React from 'react';
import { Routes, Route, Navigate, Link } from 'react-router-dom';
import ConsentPage from './pages/Consent.jsx';

function Landing() {
  return <main className="consent-wrap"><section className="consent-card">
    <div className="consent-brand">SAURABH DEVICE CONTROL</div>
    <h1>Private, permission-first assistance</h1>
    <p>Use a temporary consent link to review a request. You can approve selected items or decline everything.</p>
    <p>This release only records consent decisions. It does not access or share the recipient's location, files, camera or microphone.</p>
    <p className="consent-note">If someone sent you a consent link, open that exact link to review it. Never approve a request you do not understand.</p>
  </section></main>;
}
export default function App() {
  return <Routes>
    <Route path="/" element={<Landing />} />
    <Route path="/consent/:token" element={<ConsentPage />} />
    <Route path="*" element={<Navigate to="/" replace />} />
  </Routes>;
}
