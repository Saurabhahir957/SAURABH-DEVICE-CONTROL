import { z } from 'zod';

export const DEFAULT_APP_CONFIG = Object.freeze({
  version: 1,
  brand: { name: 'SAURABH DEVICE CONTROL', tagline: 'Family safety, with clarity.' },
  messages: { dashboardNotice: '', supportMessage: '' },
  features: {
    deviceStatus: true, batteryStatus: true, screenTimeSummaries: true,
    locationSharing: false, safeZones: false, appUsageReports: false,
    appRestrictions: false, webFiltering: false, activityAlerts: true,
    selectedFileSharing: true, liveCamera: false, liveMicrophone: false,
    screenMirroring: false
  }
});

export const remoteConfigSchema = z.object({
  version: z.literal(1),
  brand: z.object({ name: z.string().trim().min(1).max(40), tagline: z.string().trim().max(100) }).strict(),
  messages: z.object({ dashboardNotice: z.string().trim().max(240), supportMessage: z.string().trim().max(240) }).strict(),
  features: z.object({
    deviceStatus: z.literal(true), batteryStatus: z.literal(true), screenTimeSummaries: z.literal(true),
    locationSharing: z.literal(false), safeZones: z.literal(false), appUsageReports: z.literal(false),
    appRestrictions: z.literal(false), webFiltering: z.literal(false), activityAlerts: z.literal(true),
    selectedFileSharing: z.literal(true),
    liveCamera: z.literal(false), liveMicrophone: z.literal(false), screenMirroring: z.literal(false)
  }).strict()
}).strict();
