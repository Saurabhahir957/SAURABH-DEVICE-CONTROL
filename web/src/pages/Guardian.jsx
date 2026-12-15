import React from 'react';

const rows = [
  ['Device status and battery', 'Designed for routine status updates', 'Available after pairing'],
  ['Screen-time summaries', 'Summary reports only', 'Requires Android usage-access approval'],
  ['Location', 'Visible foreground sharing', 'Not connected in this preview'],
  ['Camera and screen sharing', 'Child-started visible sessions', 'Not connected in this preview'],
  ['Photos and files', 'Only items deliberately selected', 'No background gallery access'],
  ['Call activity', 'No silent call-log collection', 'Privacy-safe summaries only']
];

export default function GuardianPage() {
  return (
    <main className="guardian-wrap">
      <section className="guardian-shell">
        <header className="guardian-header">
          <div className="consent-brand">SAURABH DEVICE CONTROL · CHILD DEVICE</div>
          <h1>Family Guardian</h1>
          <p className="guardian-subtitle">A clear view of what family features are designed to share from this device.</p>
        </header>

        <section className="guardian-monitor" aria-live="polite">
          <div className="guardian-monitor-icon">i</div>
          <div>
            <strong>Parent monitoring status</strong>
            <p><b>Not connected yet</b> — this preview is not linked to a parent account.</p>
            <small>When a family link is active, this notice will remain visible and show the current sharing status.</small>
          </div>
        </section>

        <section className="guardian-card">
          <h2>Sharing status</h2>
          <p className="guardian-muted">No information is being shared from this preview page.</p>
          <div className="guardian-list">
            {rows.map(([name, detail, status]) => (
              <article className="guardian-row" key={name}>
                <div><strong>{name}</strong><small>{detail}</small></div>
                <span className="guardian-state">{status}</span>
              </article>
            ))}
          </div>
        </section>

        <section className="guardian-card guardian-safety">
          <h2>Your privacy and safety</h2>
          <ul>
            <li>Camera and screen sessions must be started visibly on this device.</li>
            <li>Location sharing must show an ongoing Android indicator.</li>
            <li>Android permission prompts cannot be bypassed by pairing.</li>
            <li>Every family link and sharing session must be recorded in an activity history.</li>
          </ul>
        </section>
        <footer className="guardian-footer">SDC Guardian preview · Pairing and live family status are not connected in this build.</footer>
      </section>
    </main>
  );
}
