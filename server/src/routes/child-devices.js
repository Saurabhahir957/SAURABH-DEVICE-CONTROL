import { Router } from 'express';
import { z } from 'zod';
import { db } from '../db.js';
import { wrap, requireAuth, audit, HttpError } from '../middleware.js';

export const r = Router();
r.use(requireAuth);

const deviceInfo = z.object({
  manufacturer: z.string().max(80).optional(),
  model: z.string().max(80).optional(),
  os_version: z.string().max(40).optional(),
  app_version: z.string().max(40).optional(),
  screen: z.string().max(30).optional(),
  battery_pct: z.number().int().min(0).max(100).optional(),
  storage_free_mb: z.number().int().min(0).optional()
});

r.post('/register', wrap(async (req, res) => {
  const body = deviceInfo.extend({ name: z.string().trim().min(1).max(60) }).parse(req.body);
  // Auto-approval is only for child phones that belong to an accepted family link.
  // Everything else must use /devices/pairing, which honours REQUIRE_PAIRING_APPROVAL.
  const { data: links, error: linkError } = await db.from('family_links').select('id')
    .eq('child_user_id', req.user.id).eq('status', 'active').limit(1);
  if (linkError) throw linkError;
  if (!links?.length) throw new HttpError(409, 'Accept a parent invitation before registering this phone');
  const { count, error: countError } = await db.from('devices').select('id', { count: 'exact', head: true })
    .eq('user_id', req.user.id).is('revoked_at', null);
  if (countError) throw countError;
  if ((count ?? 0) >= 5) throw new HttpError(409, 'This account already has 5 registered phones. Remove one first.');
  const { data, error } = await db.from('devices').insert({
    ...body, user_id: req.user.id, approved: true, last_seen_at: new Date().toISOString()
  }).select('id,name,manufacturer,model,os_version,app_version,battery_pct,storage_free_mb,approved,last_seen_at').single();
  if (error) throw error;
  await audit(req, 'child_device.registered', { name: data.name }, data.id);
  res.status(201).json(data);
}));
