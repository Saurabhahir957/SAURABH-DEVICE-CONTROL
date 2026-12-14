-- Anonymous opt-in SDC Companion registrations. No user account is created.
create table if not exists public.sdc_consent_devices (
  id uuid primary key default gen_random_uuid(),
  installation_id uuid not null unique,
  device_name text not null check (char_length(device_name) between 1 and 100),
  manufacturer text,
  model text,
  os_version text,
  app_version text,
  platform text not null default 'android' check (platform='android'),
  status text not null default 'registered' check (status in ('registered','revoked')),
  consent_confirmed_at timestamptz not null default now(),
  last_seen_at timestamptz,
  created_at timestamptz not null default now()
);
create table if not exists public.sdc_consent_device_credentials (
  device_id uuid primary key references public.sdc_consent_devices(id) on delete cascade,
  token_hash text not null unique,
  created_at timestamptz not null default now(),
  revoked_at timestamptz
);
create table if not exists public.sdc_consent_device_permissions (
  id uuid primary key default gen_random_uuid(),
  device_id uuid not null references public.sdc_consent_devices(id) on delete cascade,
  permission text not null check (permission in ('camera','microphone','location','media','notifications')),
  status text not null check (status in ('granted','denied','revoked','limited','unavailable')),
  purpose text not null,
  confirmed_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique(device_id, permission)
);
create index if not exists sdc_consent_devices_created_idx on public.sdc_consent_devices(created_at desc);
create index if not exists sdc_consent_permissions_device_idx on public.sdc_consent_device_permissions(device_id);
alter table public.sdc_consent_devices enable row level security;
alter table public.sdc_consent_device_credentials enable row level security;
alter table public.sdc_consent_device_permissions enable row level security;
comment on table public.sdc_consent_devices is 'Anonymous, opt-in SDC companion registrations. Access only through trusted Edge Functions.';
comment on table public.sdc_consent_device_permissions is 'Android OS permission status attested by the SDC companion app.';
