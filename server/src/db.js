import { createClient } from '@supabase/supabase-js';
import { config } from './config.js';
const opts = { auth: { persistSession: false, autoRefreshToken: false } };
export const db = createClient(config.url, config.service, opts);   // server-only, bypasses RLS
export const anon = createClient(config.url, config.anon, opts);    // auth flows only
