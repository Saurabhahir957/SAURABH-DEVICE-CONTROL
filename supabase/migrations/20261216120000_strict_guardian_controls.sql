-- SDC strict guardian controls.
-- Parent-set rules (app blocking, daily limit, bedtime), per-app usage reports,
-- installed-app inventory, last known location, remote commands, extra-time
-- requests and tamper alerts. All monitoring is visible on the child phone
-- (persistent notification + transparency screen) as required by the
-- Google Play monitoring-app policy. Tables are service-role only.

create table if not exists public.guardian_policies (
  link_id uuid primary key references public.family_links(id) on delete cascade,
  parent_user_id uuid not null references public.profiles(id) on delete cascade,
  child_user_id uuid not null references public.profiles(id) on delete cascade,
  strict_mode boolean not null default true,
  daily_limit_minutes integer check (daily_limit_minutes is null or daily_limit_minutes between 0 and 1440),
  bedtime_start time,
  bedtime_end time,
  blocked_packages text[] not null default '{}',
  location_enabled boolean not null default true,
  updated_at timestamptz not null default now(),
  constraint guardian_policies_bedtime_pair check ((bedtime_start is null) = (bedtime_end is null)),
  constraint guardian_policies_blocked_max check (cardinality(blocked_packages) <= 300)
);
create index if not exists guardian_policies_child_idx on public.guardian_policies(child_user_id);

create table if not exists public.guardian_usage_daily (
  device_id uuid not null references public.devices(id) on delete cascade,
  child_user_id uuid not null references public.profiles(id) on delete cascade,
  report_date date not null,
  total_minutes integer not null check (total_minutes between 0 and 1440),
  apps jsonb not null default '[]',
  collected_at timestamptz not null default now(),
  primary key (device_id, report_date)
);
create index if not exists guardian_usage_child_date_idx on public.guardian_usage_daily(child_user_id, report_date desc);

create table if not exists public.guardian_device_state (
  device_id uuid primary key references public.devices(id) on delete cascade,
  child_user_id uuid not null references public.profiles(id) on delete cascade,
  installed_apps jsonb not null default '[]',
  installed_at timestamptz,
  location jsonb,
  location_at timestamptz,
  protection jsonb not null default '{}',
  updated_at timestamptz not null default now()
);
create index if not exists guardian_device_state_child_idx on public.guardian_device_state(child_user_id);

create table if not exists public.guardian_commands (
  id uuid primary key default gen_random_uuid(),
  link_id uuid not null references public.family_links(id) on delete cascade,
  child_user_id uuid not null references public.profiles(id) on delete cascade,
  device_id uuid references public.devices(id) on delete cascade,
  type text not null check (type in ('lock','ring','sync_now')),
  status text not null default 'pending' check (status in ('pending','done','failed','expired')),
  result text,
  created_by uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null default now() + interval '10 minutes',
  acked_at timestamptz
);
create index if not exists guardian_commands_child_pending_idx on public.guardian_commands(child_user_id, status, created_at desc);

create table if not exists public.guardian_time_requests (
  id uuid primary key default gen_random_uuid(),
  child_user_id uuid not null references public.profiles(id) on delete cascade,
  device_id uuid not null references public.devices(id) on delete cascade,
  for_date date not null,
  minutes integer not null check (minutes between 5 and 180),
  reason text check (reason is null or char_length(reason) <= 140),
  status text not null default 'pending' check (status in ('pending','approved','denied')),
  decided_by uuid references public.profiles(id) on delete set null,
  decided_at timestamptz,
  created_at timestamptz not null default now()
);
create index if not exists guardian_time_requests_child_idx on public.guardian_time_requests(child_user_id, created_at desc);

create table if not exists public.guardian_tamper_events (
  id uuid primary key default gen_random_uuid(),
  child_user_id uuid not null references public.profiles(id) on delete cascade,
  device_id uuid references public.devices(id) on delete cascade,
  event text not null check (char_length(event) between 1 and 60),
  details text check (details is null or char_length(details) <= 200),
  created_at timestamptz not null default now()
);
create index if not exists guardian_tamper_child_idx on public.guardian_tamper_events(child_user_id, created_at desc);

alter table public.guardian_policies enable row level security;
alter table public.guardian_usage_daily enable row level security;
alter table public.guardian_device_state enable row level security;
alter table public.guardian_commands enable row level security;
alter table public.guardian_time_requests enable row level security;
alter table public.guardian_tamper_events enable row level security;
revoke all on public.guardian_policies, public.guardian_usage_daily, public.guardian_device_state,
  public.guardian_commands, public.guardian_time_requests, public.guardian_tamper_events from anon, authenticated;
grant all on public.guardian_policies, public.guardian_usage_daily, public.guardian_device_state,
  public.guardian_commands, public.guardian_time_requests, public.guardian_tamper_events to service_role;

comment on table public.guardian_policies is 'Parent-set rules for a linked child. Enforced by the visible SDC Child Guardian app.';
comment on table public.guardian_usage_daily is 'Per-app foreground minutes per day (package, label, minutes). No message content, keystrokes, screenshots or recordings.';
comment on table public.guardian_device_state is 'Installed launchable apps, last known location and protection status reported by the visible guardian app.';
