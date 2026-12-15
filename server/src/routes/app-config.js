import { Router } from 'express';
import { db } from '../db.js';
import { wrap, requireAuth } from '../middleware.js';

export const r = Router();
r.use(requireAuth);

export const DEFAULT_APP_CONFIG = Object.freeze({
  version: 1,
  brand: { name: 'SAURABH DEVICE CONTROL', tagline: 'Family safety, with clarity.' },
  messages: { dashboardNotice: '', supportMessage: '' },
  features: {
    deviceStatus: true,
    batteryStatus: true,
    screenTimeSummaries: true,
    locationSharing: false,
    safeZones: false,
    appUsageReports: false,
    appRestrictions: false,
    webFiltering: false,
    activityAlerts: true,
    selectedFileSharing: true,
    liveCamera: false,
    liveMicrophone: false,
    screenMirroring: false
  }
});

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
