import { Router } from 'express';
import { db } from '../db.js';
import { wrap, requireAuth } from '../middleware.js';
import { DEFAULT_APP_CONFIG } from '../lib/remote-config.js';

export const r = Router();
r.use(requireAuth);

r.get('/', wrap(async (_req, res) => {
  const { data, error } = await db.from('app_remote_config')
    .select('config,updated_at').eq('id', 'global').maybeSingle();
  if (error) throw error;
  res.set('Cache-Control', 'no-store');
  res.json({
    ...DEFAULT_APP_CONFIG,
    ...(data?.config || {}),
    features: { ...DEFAULT_APP_CONFIG.features, ...(data?.config?.features || {}) },
    brand: { ...DEFAULT_APP_CONFIG.brand, ...(data?.config?.brand || {}) },
    messages: { ...DEFAULT_APP_CONFIG.messages, ...(data?.config?.messages || {}) },
    updated_at: data?.updated_at || null
  });
}));
