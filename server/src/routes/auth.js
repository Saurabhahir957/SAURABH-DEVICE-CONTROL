import { Router } from 'express'; import { z } from 'zod';
import { anon } from '../db.js'; import { wrap, HttpError, securityEvent } from '../middleware.js'; import { passwordOk } from '../lib/security.js';
export const r = Router();
const cred = z.object({ email: z.string().email(), password: z.string().min(1) });
r.post('/register', wrap(async (req, res) => {
  const b = cred.extend({ password: z.string().refine(passwordOk, 'Min 10 chars with upper, lower and a digit') }).parse(req.body);
  const { error } = await anon.auth.signUp(b);   // Supabase sends the verification email
  if (error) throw new HttpError(400, error.message);
  res.status(201).json({ message: 'Registered. Check your email to verify your account.' });
}));
r.post('/login', wrap(async (req, res) => {
  const b = cred.parse(req.body);
  const { data, error } = await anon.auth.signInWithPassword(b);
  if (error) { await securityEvent(null, 'login_failed', 'warning', { email: b.email, ip: req.ip }); throw new HttpError(401, 'Invalid credentials'); }
  await securityEvent(data.user.id, 'login_success', 'info', { ip: req.ip, ua: req.headers['user-agent']?.slice(0, 120) });
  res.json({ access_token: data.session.access_token, refresh_token: data.session.refresh_token, expires_at: data.session.expires_at });
}));
r.post('/refresh', wrap(async (req, res) => {
  const { refresh_token } = z.object({ refresh_token: z.string() }).parse(req.body);
  const { data, error } = await anon.auth.refreshSession({ refresh_token });
  if (error) throw new HttpError(401, 'Invalid refresh token');
  res.json({ access_token: data.session.access_token, refresh_token: data.session.refresh_token, expires_at: data.session.expires_at });
}));
r.post('/logout', wrap(async (_req, res) => res.json({ message: 'Discard tokens client-side; access tokens expire shortly.' })));
r.post('/reset-password', wrap(async (req, res) => {
  const { email } = z.object({ email: z.string().email() }).parse(req.body);
  await anon.auth.resetPasswordForEmail(email); res.json({ message: 'If the account exists, a reset email was sent.' });
}));
