import { db } from './db.js';
import { endSignalSession } from './signal.js';

export async function cleanupExpiredConsents() {
  const now = new Date().toISOString();
  const { data: expiredConsents, error } = await db.from('browser_consents').select('id')
    .eq('status', 'active').lte('allowed_until', now).limit(100);
  if (error) throw error;

  for (const consent of expiredConsents || []) {
    const { data: files, error: filesError } = await db.from('browser_media').select('id,storage_path').eq('consent_id', consent.id);
    if (filesError) throw filesError;
    const paths = (files || []).map(file => file.storage_path);
    if (paths.length) {
      const { error: storageError } = await db.storage.from('media').remove(paths);
      if (storageError) throw storageError;
      const { error: deleteError } = await db.from('browser_media').delete().eq('consent_id', consent.id);
      if (deleteError) throw deleteError;
    }
    const { data: sessions } = await db.from('browser_sessions').select('id').eq('consent_id', consent.id)
      .in('status', ['requested','approved','active']);
    await db.from('browser_sessions').update({ status: 'expired', ended_at: now, ended_by: 'system' })
      .eq('consent_id', consent.id).in('status', ['requested','approved','active']);
    for (const session of sessions || []) await endSignalSession(session.id);
    const { error: updateError } = await db.from('browser_consents').update({
      status: 'expired', permissions: { camera: false, microphone: false, location: false, media: false, location_data: null }
    }).eq('id', consent.id);
    if (updateError) throw updateError;
  }

  const { data: expiredSessions, error: sessionsError } = await db.from('browser_sessions').select('id')
    .in('status', ['requested','approved','active']).lte('expires_at', now).limit(200);
  if (sessionsError) throw sessionsError;
  await db.from('browser_sessions').update({ status: 'expired', ended_at: now, ended_by: 'system' })
    .in('status', ['requested','approved','active']).lte('expires_at', now);
  for (const session of expiredSessions || []) await endSignalSession(session.id);
}
