import { Router } from 'express';
import { createHash, randomBytes } from 'node:crypto';
import { z } from 'zod';
import { db } from '../db.js';
import { wrap, requireAuth, audit, notify, HttpError } from '../middleware.js';

export const r = Router();
r.use(requireAuth);

const hash = value => createHash('sha256').update(value).digest('hex');
const activeLink = async (id, userId, role = 'parent') => {
  const column = role === 'parent' ? 'parent_user_id' : 'child_user_id';
  const { data, error } = await db.from('family_links').select('*')
    .eq('id', id).eq(column, userId).eq('status', 'active').maybeSingle();
  if (error) throw error;
  if (!data) throw new HttpError(404, 'Active family link not found');
  return data;
};

// Parent creates a short-lived invitation. Child must sign in to a separate account
// and explicitly accept it. The QR contains only this high-entropy one-time token.
r.post('/invites', wrap(async (req, res) => {
  const token = randomBytes(32).toString('base64url');
  const expiresAt = new Date(Date.now() + 10 * 60_000).toISOString();
  const { data, error } = await db.from('family_invites').insert({
    parent_user_id: req.user.id, token_hash: hash(token), expires_at: expiresAt
  }).select('id,expires_at').single();
  if (error) throw error;
  await audit(req, 'family.invite_created', { expires_at: expiresAt });
  res.status(201).json({ id: data.id, token, expires_at: data.expires_at });
}));

// Child account accepts. Parent and child must be different authenticated users.
r.post('/accept', wrap(async (req, res) => {
  const { token } = z.object({ token: z.string().min(40).max(60) }).parse(req.body);
  const tokenHash = hash(token);
  const now = new Date().toISOString();
  const { data: invite, error: lookupError } = await db.from('family_invites')
    .select('id,parent_user_id,expires_at,claimed_at,child_user_id')
    .eq('token_hash', tokenHash).maybeSingle();
  if (lookupError) throw lookupError;
  if (!invite) throw new HttpError(410, 'Family invitation is invalid, expired, or already used');
  // If the first acceptance succeeded but the app lost the response, let the same
  // child retry safely instead of reporting a used invitation.
  if (invite.claimed_at) {
    if (invite.child_user_id === req.user.id) {
      const { data: priorLink, error: priorLinkError } = await db.from('family_links').select('id,status,accepted_at')
        .eq('parent_user_id', invite.parent_user_id).eq('child_user_id', req.user.id).maybeSingle();
      if (priorLinkError) throw priorLinkError;
      if (priorLink?.status === 'active') {
        return res.status(200).json({ id: priorLink.id, status: priorLink.status, accepted_at: priorLink.accepted_at });
      }
    }
    throw new HttpError(410, 'Family invitation is invalid, expired, or already used');
  }
  if (new Date(invite.expires_at).getTime() <= Date.now()) {
    throw new HttpError(410, 'Family invitation has expired. Ask the parent to create a new one.');
  }
  if (invite.parent_user_id === req.user.id) throw new HttpError(400, 'Use a separate child account to accept this invitation');

  const { data: claimed, error: claimError } = await db.from('family_invites')
    .update({ claimed_at: now, child_user_id: req.user.id })
    .eq('id', invite.id).is('claimed_at', null).gt('expires_at', now)
    .select('id,parent_user_id').maybeSingle();
  if (claimError) throw claimError;
  if (!claimed) throw new HttpError(410, 'Family invitation was already used or expired');

  const { data: existing, error: existingError } = await db.from('family_links').select('*')
    .eq('parent_user_id', claimed.parent_user_id).eq('child_user_id', req.user.id).maybeSingle();
  if (existingError) throw existingError;
  let link = existing;
  if (existing?.status === 'revoked') {
    const { data, error } = await db.from('family_links').update({
      status: 'active', accepted_at: now, revoked_at: null
    }).eq('id', existing.id).select().single();
    if (error) throw error;
    link = data;
  } else if (!existing) {
    const { data, error } = await db.from('family_links').insert({
      parent_user_id: claimed.parent_user_id, child_user_id: req.user.id, status: 'active'
    }).select().single();
    if (error) {
      // Do not burn the one-time invite if link creation failed.
      await db.from('family_invites').update({ claimed_at: null, child_user_id: null })
        .eq('id', invite.id).eq('child_user_id', req.user.id);
      throw error;
    }
    link = data;
  }
  await notify(claimed.parent_user_id, 'Family link accepted', 'A child account accepted your SDC family invitation.');
  await audit(req, 'family.invite_accepted', { family_link_id: link.id });
  res.status(201).json({ id: link.id, status: link.status, accepted_at: link.accepted_at });
}));

r.get('/links', wrap(async (req, res) => {
  const [asParent, asChild] = await Promise.all([
    db.from('family_links').select('id,child_user_id,status,created_at,accepted_at,revoked_at')
      .eq('parent_user_id', req.user.id).order('created_at', { ascending: false }),
    db.from('family_links').select('id,parent_user_id,status,created_at,accepted_at,revoked_at')
      .eq('child_user_id', req.user.id).order('created_at', { ascending: false })
  ]);
  if (asParent.error) throw asParent.error;
  if (asChild.error) throw asChild.error;
  res.set('Cache-Control', 'no-store');
  res.json({ parent_links: asParent.data || [], child_links: asChild.data || [] });
}));

// Either side may unlink. Parent loses all child-device visibility immediately.
r.post('/links/:id/revoke', wrap(async (req, res) => {
  const { data: link, error: findError } = await db.from('family_links').select('*')
    .eq('id', req.params.id).eq('status', 'active')
    .or(`parent_user_id.eq.${req.user.id},child_user_id.eq.${req.user.id}`).maybeSingle();
  if (findError) throw findError;
  if (!link) throw new HttpError(404, 'Active family link not found');

  // Revoke access first. Once this succeeds, all protected family endpoints
  // reject the link immediately, even if optional cleanup/notifications fail.
  const { data: revoked, error: revokeError } = await db.from('family_links').update({
    status: 'revoked', revoked_at: new Date().toISOString()
  }).eq('id', link.id).eq('status', 'active').select('id').maybeSingle();
  if (revokeError) throw revokeError;
  if (!revoked) throw new HttpError(409, 'Family link was already ended. Refresh the dashboard.');

  const other = link.parent_user_id === req.user.id ? link.child_user_id : link.parent_user_id;
  res.set('Cache-Control', 'no-store');
  res.json({ ok: true, status: 'revoked', id: link.id });

  // Best-effort housekeeping must never turn a successful unlink into a
  // misleading failure response on the client.
  Promise.allSettled([
    db.from('family_checkins').delete()
      .eq('parent_user_id', link.parent_user_id).eq('child_user_id', link.child_user_id),
    (async () => {
      const { data, error } = await db.from('family_links').select('id')
        .eq('child_user_id', link.child_user_id).eq('status', 'active');
      if (error) throw error;
      if (!data?.length) {
        const result = await db.from('screen_time_daily').delete().eq('child_user_id', link.child_user_id);
        if (result.error) throw result.error;
      }
    })(),
    notify(other, 'Family link ended', 'The SDC family connection was ended. Shared device access is no longer available.'),
    audit(req, 'family.link_revoked', { family_link_id: link.id })
  ]).catch(() => {});
}));

r.get('/links/:id/devices', wrap(async (req, res) => {
  const link = await activeLink(req.params.id, req.user.id, 'parent');
  const { data: devices, error } = await db.from('devices').select(
    'id,name,manufacturer,model,os_version,app_version,battery_pct,storage_free_mb,approved,last_seen_at,revoked_at,created_at'
  ).eq('user_id', link.child_user_id).is('revoked_at', null).order('last_seen_at', { ascending: false, nullsFirst: false });
  if (error) throw error;
  const ids = (devices || []).map(d => d.id);
  let permissions = [];
  if (ids.length) {
    const result = await db.from('device_permissions').select('device_id,permission,status,updated_at').in('device_id', ids);
    if (result.error) throw result.error;
    permissions = result.data || [];
  }
  const consents = ids.length ? await db.from('family_screen_time_consents')
    .select('device_id,status,updated_at').in('device_id', ids) : { data: [], error: null };
  if (consents.error) throw consents.error;
  const resourceConsents = ids.length ? await db.from('family_resource_consents')
    .select('device_id,resource,status,updated_at').in('device_id', ids).order('resource') : { data: [], error: null };
  if (resourceConsents.error) throw resourceConsents.error;
  res.set('Cache-Control', 'no-store');
  res.json({ devices: devices || [], permissions, screen_time_consents: consents.data || [], resource_consents: resourceConsents.data || [] });
}));

// Child-controlled consent for optional sharing categories. This records permission only;
// it does not start camera, contacts, gallery or screen capture by itself.
const resourceSchema = z.enum(['camera', 'contacts', 'gallery', 'screen_sharing']);
r.get('/resource-consents', wrap(async (req, res) => {
  const deviceId = z.string().uuid().parse(req.query.device_id);
  const { data: device, error: deviceError } = await db.from('devices').select('id')
    .eq('id', deviceId).eq('user_id', req.user.id).is('revoked_at', null).maybeSingle();
  if (deviceError) throw deviceError;
  if (!device) throw new HttpError(404, 'Your registered device was not found');
  const { data, error } = await db.from('family_resource_consents')
    .select('device_id,resource,status,updated_at').eq('device_id', deviceId)
    .eq('child_user_id', req.user.id).order('resource');
  if (error) throw error;
  res.set('Cache-Control', 'no-store');
  res.json(data || []);
}));

r.post('/resource-consents', wrap(async (req, res) => {
  const body = z.object({
    device_id: z.string().uuid(),
    resource: resourceSchema,
    status: z.enum(['granted', 'denied'])
  }).parse(req.body);
  const { data: device, error: deviceError } = await db.from('devices').select('id')
    .eq('id', body.device_id).eq('user_id', req.user.id).is('revoked_at', null).maybeSingle();
  if (deviceError) throw deviceError;
  if (!device) throw new HttpError(404, 'Your registered device was not found');
  if (body.status === 'granted') {
    const { data: links, error: linksError } = await db.from('family_links').select('id')
      .eq('child_user_id', req.user.id).eq('status', 'active');
    if (linksError) throw linksError;
    if (!links?.length) throw new HttpError(409, 'Connect to a parent before allowing sharing');
  }
  const now = new Date().toISOString();
  const { data, error } = await db.from('family_resource_consents').upsert({
    device_id: body.device_id, child_user_id: req.user.id,
    resource: body.resource, status: body.status, updated_at: now
  }, { onConflict: 'device_id,resource' })
    .select('device_id,resource,status,updated_at').single();
  if (error) throw error;
  await audit(req, 'family.resource_consent_changed', {
    device_id: body.device_id, resource: body.resource, status: body.status
  });
  res.set('Cache-Control', 'no-store');
  res.json(data);
}));

r.get('/links/:id/screen-time', wrap(async (req, res) => {
  const link = await activeLink(req.params.id, req.user.id, 'parent');
  const since = new Date(Date.now() - 30 * 86400_000).toISOString().slice(0, 10);
  const { data, error } = await db.from('screen_time_daily')
    .select('device_id,report_date,total_minutes,collected_at')
    .eq('child_user_id', link.child_user_id).gte('report_date', since)
    .order('report_date', { ascending: false }).limit(90);
  if (error) throw error;
  res.set('Cache-Control', 'no-store');
  res.json(data || []);
}));

// Child reads and changes consent for daily aggregate screen-time sharing.
r.get('/screen-time-consent', wrap(async (req, res) => {
  const deviceId = z.string().uuid().parse(req.query.device_id);
  const { data: device, error: deviceError } = await db.from('devices').select('id')
    .eq('id', deviceId).eq('user_id', req.user.id).is('revoked_at', null).maybeSingle();
  if (deviceError) throw deviceError;
  if (!device) throw new HttpError(404, 'Your registered device was not found');
  const { data, error } = await db.from('family_screen_time_consents').select('status,updated_at')
    .eq('device_id', deviceId).eq('child_user_id', req.user.id).maybeSingle();
  if (error) throw error;
  res.set('Cache-Control', 'no-store');
  res.json({ status: data?.status || 'denied', updated_at: data?.updated_at || null });
}));

r.post('/screen-time-consent', wrap(async (req, res) => {
  const body = z.object({ device_id: z.string().uuid(), status: z.enum(['granted','denied']) }).parse(req.body);
  const { data: device, error: deviceError } = await db.from('devices').select('id')
    .eq('id', body.device_id).eq('user_id', req.user.id).is('revoked_at', null).maybeSingle();
  if (deviceError) throw deviceError;
  if (!device) throw new HttpError(404, 'Your registered device was not found');
  const { data: links, error: linksError } = await db.from('family_links').select('id')
    .eq('child_user_id', req.user.id).eq('status', 'active');
  if (linksError) throw linksError;
  if (body.status === 'granted' && !links?.length) throw new HttpError(409, 'Connect to a parent before granting screen-time sharing');
  const { data, error } = await db.from('family_screen_time_consents').upsert({
    device_id: body.device_id, child_user_id: req.user.id,
    status: body.status, updated_at: new Date().toISOString()
  }, { onConflict: 'device_id' }).select('device_id,status,updated_at').single();
  if (error) throw error;
  if (body.status === 'denied') {
    await db.from('screen_time_daily').delete().eq('device_id', body.device_id);
  }
  await audit(req, 'family.screen_time_consent_changed', { device_id: body.device_id, status: body.status });
  res.set('Cache-Control', 'no-store');
  res.json(data);
}));

r.post('/screen-time', wrap(async (req, res) => {
  const body = z.object({
    device_id: z.string().uuid(),
    report_date: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
    total_minutes: z.number().int().min(0).max(1440)
  }).parse(req.body);
  const date = new Date(`${body.report_date}T00:00:00.000Z`);
  if (Number.isNaN(date.getTime()) || date.toISOString().slice(0, 10) !== body.report_date) {
    throw new HttpError(400, 'Invalid report date');
  }
  // Accept the child's local calendar date (including UTC+14) while rejecting future reports.
  const latestAllowed = new Date(Date.now() + 14 * 60 * 60_000).toISOString().slice(0, 10);
  const oldest = new Date(Date.now() - 30 * 86400_000).toISOString().slice(0, 10);
  if (body.report_date > latestAllowed || body.report_date < oldest) throw new HttpError(400, 'Report date must be within the last 30 days');
  const { data: device, error: deviceError } = await db.from('devices').select('id,user_id')
    .eq('id', body.device_id).eq('user_id', req.user.id).is('revoked_at', null).maybeSingle();
  if (deviceError) throw deviceError;
  if (!device) throw new HttpError(404, 'Your linked device was not found');
  const { data: consent, error: consentError } = await db.from('family_screen_time_consents')
    .select('status').eq('device_id', body.device_id).eq('child_user_id', req.user.id).maybeSingle();
  if (consentError) throw consentError;
  if (consent?.status !== 'granted') throw new HttpError(403, 'Screen-time sharing has not been approved by the child');
  const { data, error } = await db.from('screen_time_daily').upsert({
    child_user_id: req.user.id, device_id: body.device_id,
    report_date: body.report_date, total_minutes: body.total_minutes, collected_at: new Date().toISOString()
  }, { onConflict: 'device_id,report_date' }).select('device_id,report_date,total_minutes,collected_at').single();
  if (error) throw error;
  res.set('Cache-Control', 'no-store');
  res.json(data);
}));

r.post('/check-in', wrap(async (req, res) => {
  const { message } = z.object({ message: z.string().trim().min(1).max(120).default('I am okay') }).parse(req.body);
  const { data: links, error } = await db.from('family_links').select('id,parent_user_id')
    .eq('child_user_id', req.user.id).eq('status', 'active');
  if (error) throw error;
  if (!links?.length) throw new HttpError(409, 'No active family link');
  const rows = links.map(link => ({ parent_user_id: link.parent_user_id, child_user_id: req.user.id, message }));
  const { error: insertError } = await db.from('family_checkins').insert(rows);
  if (insertError) throw insertError;
  await Promise.all(links.map(link => notify(link.parent_user_id, 'Child check-in', message)));
  await audit(req, 'family.check_in_sent', { recipients: links.length });
  res.status(201).json({ ok: true, sent_to: links.length });
}));

r.get('/links/:id/check-ins', wrap(async (req, res) => {
  const link = await activeLink(req.params.id, req.user.id, 'parent');
  const { data, error } = await db.from('family_checkins').select('id,message,created_at')
    .eq('parent_user_id', req.user.id).eq('child_user_id', link.child_user_id)
    .order('created_at', { ascending: false }).limit(100);
  if (error) throw error;
  res.set('Cache-Control', 'no-store');
  res.json(data || []);
}));
