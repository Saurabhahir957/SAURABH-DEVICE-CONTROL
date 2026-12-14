-- SDC schema. Writes happen via the server (service role); clients get read-only RLS access to their own data.
create extension if not exists pgcrypto;

create table profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  email text not null, display_name text,
  created_at timestamptz not null default now()
);
create table admin_roles (
  user_id uuid primary key references profiles(id) on delete cascade,
  role text not null check (role in ('owner','admin')),
  granted_by uuid references profiles(id), created_at timestamptz not null default now()
);
create table devices (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references profiles(id) on delete cascade,
  name text not null, manufacturer text, model text, os_version text, app_version text,
  screen text, battery_pct int, storage_free_mb bigint,
  approved boolean not null default true,
  last_seen_at timestamptz, revoked_at timestamptz,
  created_at timestamptz not null default now()
);
create index on devices(user_id);
create index on devices(last_seen_at);
create table device_pairings (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references profiles(id) on delete cascade,
  token_hash text not null unique,
  expires_at timestamptz not null, used_at timestamptz,
  device_id uuid references devices(id) on delete set null,
  created_at timestamptz not null default now()
);
create index on device_pairings(user_id);
create table device_permissions (
  id uuid primary key default gen_random_uuid(),
  device_id uuid not null references devices(id) on delete cascade,
  permission text not null check (permission in ('camera','microphone','location','media','notifications')),
  status text not null check (status in ('granted','denied','limited','unavailable')),
  updated_at timestamptz not null default now(),
  unique (device_id, permission)
);
create table media_files (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references profiles(id) on delete cascade,
  device_id uuid not null references devices(id) on delete cascade,
  storage_path text not null unique, file_name text not null, mime_type text not null,
  size_bytes bigint not null check (size_bytes > 0),
  status text not null default 'pending' check (status in ('pending','synced','failed')),
  created_at timestamptz not null default now(), uploaded_at timestamptz
);
create index on media_files(user_id); create index on media_files(device_id);
create table media_sync_jobs (
  id uuid primary key default gen_random_uuid(),
  device_id uuid not null references devices(id) on delete cascade,
  user_id uuid not null references profiles(id) on delete cascade,
  status text not null default 'running' check (status in ('running','paused','completed','cancelled','failed')),
  total int not null default 0, completed int not null default 0,
  created_at timestamptz not null default now(), updated_at timestamptz not null default now()
);
create table assistance_sessions (
  id uuid primary key default gen_random_uuid(),
  device_id uuid not null references devices(id) on delete cascade,
  user_id uuid not null references profiles(id) on delete cascade,
  admin_id uuid not null references profiles(id),
  kind text not null check (kind in ('camera','microphone')),
  status text not null default 'requested' check (status in ('requested','approved','active','ended','expired','denied')),
  requested_at timestamptz not null default now(), approved_at timestamptz,
  started_at timestamptz, ended_at timestamptz, ended_by uuid references profiles(id),
  expires_at timestamptz not null
);
create index on assistance_sessions(device_id); create index on assistance_sessions(status);
create table session_approvals (
  id uuid primary key default gen_random_uuid(),
  session_id uuid not null references assistance_sessions(id) on delete cascade,
  user_id uuid not null references profiles(id),
  decision text not null check (decision in ('approved','denied')),
  decided_at timestamptz not null default now(), ip text
);
create table notifications (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references profiles(id) on delete cascade,
  title text not null, body text, read_at timestamptz,
  created_at timestamptz not null default now()
);
create index on notifications(user_id, created_at desc);
create table activity_logs (
  id uuid primary key default gen_random_uuid(),
  actor_id uuid references profiles(id) on delete set null,
  device_id uuid references devices(id) on delete set null,
  action text not null, metadata jsonb not null default '{}', ip text,
  created_at timestamptz not null default now()
);
create index on activity_logs(actor_id, created_at desc); create index on activity_logs(device_id, created_at desc);
create table security_events (
  id uuid primary key default gen_random_uuid(),
  user_id uuid references profiles(id) on delete set null,
  type text not null, severity text not null default 'info' check (severity in ('info','warning','critical')),
  metadata jsonb not null default '{}', created_at timestamptz not null default now()
);

-- helpers
create or replace function is_admin() returns boolean language sql stable security definer set search_path = public as
$$ select exists (select 1 from admin_roles where user_id = auth.uid()) $$;
create or replace function expire_sessions() returns void language sql security definer set search_path = public as
$$ update assistance_sessions set status='expired', ended_at=now()
   where status in ('requested','approved','active') and expires_at < now() $$;
revoke all on function expire_sessions() from public, anon, authenticated;

create or replace function handle_new_user() returns trigger language plpgsql security definer set search_path = public as
$$ begin insert into profiles(id,email) values (new.id,new.email); return new; end $$;
create trigger on_auth_user_created after insert on auth.users for each row execute function handle_new_user();

-- RLS: deny by default; no insert/update policies for clients (server uses service role). admin_roles has no client policy at all.
alter table profiles enable row level security;            alter table admin_roles enable row level security;
alter table devices enable row level security;             alter table device_pairings enable row level security;
alter table device_permissions enable row level security;  alter table media_files enable row level security;
alter table media_sync_jobs enable row level security;     alter table assistance_sessions enable row level security;
alter table session_approvals enable row level security;   alter table notifications enable row level security;
alter table activity_logs enable row level security;       alter table security_events enable row level security;

create policy own_profile on profiles for select using (id = auth.uid() or is_admin());
create policy own_devices on devices for select using (user_id = auth.uid() or is_admin());
create policy own_pairings on device_pairings for select using (user_id = auth.uid());
create policy own_perms on device_permissions for select using (exists (select 1 from devices d where d.id = device_id and (d.user_id = auth.uid() or is_admin())));
-- admins only ever see media the user has synced (authorized)
create policy own_media on media_files for select using (user_id = auth.uid() or (is_admin() and status = 'synced'));
create policy delete_own_media on media_files for delete using (user_id = auth.uid());
create policy own_jobs on media_sync_jobs for select using (user_id = auth.uid() or is_admin());
create policy own_sessions on assistance_sessions for select using (user_id = auth.uid() or admin_id = auth.uid() or is_admin());
create policy own_approvals on session_approvals for select using (user_id = auth.uid() or is_admin());
create policy own_notifs on notifications for select using (user_id = auth.uid());
create policy own_logs on activity_logs for select using (actor_id = auth.uid() or is_admin());
create policy admin_sec on security_events for select using (is_admin() or user_id = auth.uid());

-- private storage bucket
insert into storage.buckets (id, name, public) values ('media','media',false) on conflict (id) do nothing;
-- No storage.objects policies: all access goes through server-issued signed URLs.
