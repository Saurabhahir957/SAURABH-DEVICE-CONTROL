const need = (k) => { const v = process.env[k]; if (!v) throw new Error(`Missing env var ${k} (see .env.example)`); return v; };
export const config = {
  port: Number(process.env.PORT || 8080),
  url: need('SUPABASE_URL'), anon: need('SUPABASE_ANON_KEY'), service: need('SUPABASE_SERVICE_ROLE_KEY'),
  cors: (process.env.CORS_ORIGINS || '').split(',').filter(Boolean),
  requirePairingApproval: process.env.REQUIRE_PAIRING_APPROVAL === 'true',
  maxUploadBytes: Number(process.env.MAX_UPLOAD_MB || 50) * 1024 * 1024,
};
