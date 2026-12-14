create table if not exists public.browser_consents (
  id uuid primary key default gen_random_uuid(),
  token_hash text not null unique,
  device_name text not null default 'Browser device',
  user_agent text,
  status text not null default 'active' check (status in ('active','revoked','expired')),
  allowed_until timestamptz not null,
  permissions jsonb not null default '{"camera":false,"microphone":false,"location":false,"media":false,"location_data":null}'::jsonb,
  created_at timestamptz not null default now(),
  last_seen_at timestamptz not null default now(),
  revoked_at timestamptz
);
alter table public.browser_consents alter column permissions set default '{"camera":false,"microphone":false,"location":false,"media":false,"location_data":null}'::jsonb;
create index if not exists browser_consents_active_expiry_idx on public.browser_consents(status, allowed_until desc);
create table if not exists public.browser_media (
  id uuid primary key default gen_random_uuid(),
  consent_id uuid not null references public.browser_consents(id) on delete cascade,
  storage_path text not null unique,
  file_name text not null,
  mime_type text not null,
  size_bytes bigint not null check (size_bytes > 0),
  status text not null default 'pending' check (status in ('pending','synced','failed')),
  created_at timestamptz not null default now(),
  uploaded_at timestamptz
);
create index if not exists browser_media_consent_idx on public.browser_media(consent_id, created_at desc);
alter table public.browser_consents enable row level security;
alter table public.browser_media enable row level security;
revoke all on public.browser_consents from anon, authenticated;
revoke all on public.browser_media from anon, authenticated;
