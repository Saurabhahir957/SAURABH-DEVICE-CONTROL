-- Login-free owner installation enrollment and one-time consent links.
-- The bootstrap secret is held only in the API environment; installation tokens are hashed.
create table if not exists public.owner_installations (
  id uuid primary key default gen_random_uuid(),
  token_hash text not null unique,
  label text not null default 'My SDC owner app',
  created_at timestamptz not null default now(),
  last_used_at timestamptz,
  revoked_at timestamptz
);
alter table public.owner_installations enable row level security;

create table if not exists public.consent_requests (
  id uuid primary key default gen_random_uuid(),
  owner_install_id uuid not null references public.owner_installations(id) on delete cascade,
  owner_label text not null default 'Device owner',
  token_hash text not null unique,
  purpose text not null check (char_length(purpose) between 5 and 180),
  requested text[] not null check (
    cardinality(requested) between 1 and 4 and
    requested <@ array['location_once','selected_media','camera_live','microphone_live']::text[]
  ),
  approved text[] not null default '{}',
  duration_minutes int not null check (duration_minutes between 1 and 30),
  status text not null default 'pending' check (status in ('pending','approved','denied','revoked','expired')),
  created_at timestamptz not null default now(),
  expires_at timestamptz not null,
  decided_at timestamptz,
  check (approved <@ requested)
);
create index if not exists consent_requests_owner_created on public.consent_requests(owner_install_id, created_at desc);
create index if not exists consent_requests_expiry on public.consent_requests(expires_at) where status = 'pending';
alter table public.consent_requests enable row level security;
-- No client policies: all access is mediated by the server using its service role.

revoke all on public.owner_installations, public.consent_requests from anon, authenticated;
grant all on public.owner_installations, public.consent_requests to service_role;
