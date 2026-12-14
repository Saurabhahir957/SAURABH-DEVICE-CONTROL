create table if not exists public.browser_sessions (
  id uuid primary key default gen_random_uuid(),
  consent_id uuid not null references public.browser_consents(id) on delete cascade,
  admin_id uuid not null references public.profiles(id),
  kind text not null check (kind in ('camera','microphone')),
  status text not null default 'requested' check (status in ('requested','approved','denied','active','ended','expired')),
  requested_at timestamptz not null default now(),
  approved_at timestamptz,
  started_at timestamptz,
  ended_at timestamptz,
  ended_by text check (ended_by in ('user','admin','system')),
  expires_at timestamptz not null
);
create index if not exists browser_sessions_consent_idx on public.browser_sessions(consent_id, requested_at desc);
create index if not exists browser_sessions_active_expiry_idx on public.browser_sessions(status, expires_at);
alter table public.browser_sessions enable row level security;
revoke all on public.browser_sessions from anon, authenticated;
