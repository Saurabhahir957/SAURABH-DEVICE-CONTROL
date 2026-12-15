-- SDC transparent family linking and privacy-safe daily screen-time summaries.
create table if not exists public.family_invites (
  id uuid primary key default gen_random_uuid(),
  parent_user_id uuid not null references public.profiles(id) on delete cascade,
  token_hash text not null unique,
  expires_at timestamptz not null,
  claimed_at timestamptz,
  child_user_id uuid references public.profiles(id) on delete set null,
  created_at timestamptz not null default now(),
  constraint family_invites_not_self check (child_user_id is null or child_user_id <> parent_user_id)
);
create index if not exists family_invites_parent_created_idx on public.family_invites(parent_user_id, created_at desc);
create table if not exists public.family_links (
  id uuid primary key default gen_random_uuid(),
  parent_user_id uuid not null references public.profiles(id) on delete cascade,
  child_user_id uuid not null references public.profiles(id) on delete cascade,
  status text not null default 'active' check (status in ('active','revoked')),
  created_at timestamptz not null default now(),
  accepted_at timestamptz not null default now(),
  revoked_at timestamptz,
  constraint family_links_not_self check (parent_user_id <> child_user_id),
  constraint family_links_unique_pair unique(parent_user_id, child_user_id)
);
create index if not exists family_links_parent_status_idx on public.family_links(parent_user_id, status);
create index if not exists family_links_child_status_idx on public.family_links(child_user_id, status);
create table if not exists public.screen_time_daily (
  id uuid primary key default gen_random_uuid(),
  child_user_id uuid not null references public.profiles(id) on delete cascade,
  device_id uuid not null references public.devices(id) on delete cascade,
  report_date date not null,
  total_minutes integer not null check (total_minutes between 0 and 1440),
  collected_at timestamptz not null default now(),
  unique(device_id, report_date)
);
create index if not exists screen_time_daily_child_date_idx on public.screen_time_daily(child_user_id, report_date desc);
create table if not exists public.family_checkins (
  id uuid primary key default gen_random_uuid(),
  parent_user_id uuid not null references public.profiles(id) on delete cascade,
  child_user_id uuid not null references public.profiles(id) on delete cascade,
  message text not null default 'I am okay' check (char_length(message) between 1 and 120),
  created_at timestamptz not null default now(),
  constraint family_checkins_not_self check (parent_user_id <> child_user_id)
);
create index if not exists family_checkins_parent_created_idx on public.family_checkins(parent_user_id, created_at desc);
alter table public.family_invites enable row level security;
alter table public.family_links enable row level security;
alter table public.screen_time_daily enable row level security;
alter table public.family_checkins enable row level security;
revoke all on public.family_invites, public.family_links, public.screen_time_daily, public.family_checkins from anon, authenticated;
grant all on public.family_invites, public.family_links, public.screen_time_daily, public.family_checkins to service_role;
comment on table public.screen_time_daily is 'Daily aggregate screen-time minutes only; no app names, browsing content, keystrokes, or message data.';
comment on table public.family_links is 'A parent-child link created only after the child account explicitly accepts a short-lived invite.';
