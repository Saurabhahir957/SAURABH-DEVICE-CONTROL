import express from 'express';
import helmet from 'helmet';
import cors from 'cors';
import rateLimit from 'express-rate-limit';
import { config } from './config.js';
import { errorHandler } from './middleware.js';
import { r as auth } from './routes/auth.js';
import { r as devices } from './routes/devices.js';
import { r as childDevices } from './routes/child-devices.js';
import { r as sessions } from './routes/sessions.js';
import { r as media } from './routes/media.js';
import { r as admin } from './routes/admin.js';
import { r as me } from './routes/me.js';
import { r as family } from './routes/family.js';
import { r as consent } from './routes/consent.js';
import { r as guardian } from './routes/guardian.js';

export const app = express();
app.set('trust proxy', 1);
app.use(helmet());
app.use(cors({
  origin(origin, callback) {
    if (!origin || config.cors.includes(origin)) return callback(null, true);
    return callback(new Error('Origin not allowed by CORS'));
  },
  methods: ['GET', 'POST', 'PATCH', 'PUT', 'DELETE', 'OPTIONS'],
  allowedHeaders: ['Content-Type', 'Authorization'],
  maxAge: 600
}));
app.use(express.json({ limit: '100kb' }));
app.use(rateLimit({ windowMs: 60_000, limit: 180, standardHeaders: 'draft-7', legacyHeaders: false }));
app.get('/health', (_req, res) => res.json({ ok: true, service: 'sdc-consent-api' }));

app.use('/auth', rateLimit({ windowMs: 15 * 60_000, limit: 20, standardHeaders: 'draft-7', legacyHeaders: false }), auth);
app.use('/devices', devices);
app.use('/child-devices', childDevices);
app.use('/sessions', sessions);
app.use('/media', media);
app.use('/admin', admin);
app.use('/me', me);
app.use('/family', rateLimit({ windowMs: 15 * 60_000, limit: 30, standardHeaders: 'draft-7', legacyHeaders: false }), family);
app.use('/guardian', rateLimit({
  windowMs: 15 * 60_000,
  limit: 120,
  standardHeaders: 'draft-7',
  legacyHeaders: false,
  message: { error: 'Too many guardian requests. Please try again later.' }
}), guardian);
app.use('/consent', rateLimit({ windowMs: 15 * 60_000, limit: 20, standardHeaders: 'draft-7', legacyHeaders: false }), consent);

app.use((_req, res) => res.status(404).json({ error: 'Not found' }));
app.use(errorHandler);
