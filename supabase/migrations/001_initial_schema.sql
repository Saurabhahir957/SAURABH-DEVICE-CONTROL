-- SDC initial schema. Apply with Supabase SQL editor or Supabase CLI.
create extension if not exists pgcrypto;

create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  display_name text,
  role text not null default 'user' check (role in ('user','admin')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.devices (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references auth.users(id) on delete cascade,
  device_name text not null check (char_length(device_name) between 1 and 80),
  platform text not null check (platform in ('android','ios','web','other')),
  manufacturer text,
  model text,
  os_version text,
  app_version text,
  status text not null default 'offline' check (status in ('online','offline','revoked')),
  last_seen_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists devices_owner_idx on public.devices(owner_id);

create table if not exists public.device_permissions (
  id uuid primary key default gen_random_uuid(),
  device_id uuid not null references public.devices(id) on delete cascade,
  owner_id uuid not null references auth.users(id) on delete cascade,
  permission text not null check (permission in ('camera','microphone','location','media','notifications')),
  status text not null check (status in ('granted','denied','revoked','limited','unavailable')),
  purpose text not null,
  updated_at timestamptz not null default now(),
  unique(device_id, permission)
);

create table if not exists public.media_assets (
  id uuid primary key default gen_random_uuid(),
  device_id uuid not null references public.devices(id) on delete cascade,
  owner_id uuid not null references auth.users(id) on delete cascade,
  storage_path text not null unique,
  original_name text not null,
  mime_type text not null,
  size_bytes bigint not null check (size_bytes > 0),
  sync_consent_at timestamptz not null,
  created_at timestamptz not null default now()
);
create index if not exists media_assets_owner_idx on public.media_assets(owner_id, created_at desc);

create table if not exists public.assistance_sessions (
  id uuid primary key default gen_random_uuid(),
  device_id uuid not null references public.devices(id) on delete cascade,
  owner_id uuid not null references auth.users(id) on delete cascade,
  requested_by uuid not null references auth.users(id),
  session_type text not null check (session_type in ('camera','microphone','screen_share')),
  status text not null default 'pending' check (status in ('pending','approved','active','ended','rejected','expired')),
  requested_at timestamptz not null default now(),
  approved_at timestamptz,
  ended_at timestamptz
);

create table if not exists public.audit_logs (
  id uuid primary key default gen_random_uuid(),
  actor_id uuid references auth.users(id) on delete set null,
  owner_id uuid references auth.users(id) on delete cascade,
  device_id uuid references public.devices(id) on delete set null,
  action text not null,
  details jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);
create index if not exists audit_logs_owner_idx on public.audit_logs(owner_id, created_at desc);

alter table public.profiles enable row level security;
alter table public.devices enable row level security;
alter table public.device_permissions enable row level security;
alter table public.media_assets enable row level security;
alter table public.assistance_sessions enable row level security;
alter table public.audit_logs enable row level security;

-- Profiles can read/update their own non-role profile fields. No client role assignment.
create policy "profiles_read_self" on public.profiles for select to authenticated using (id = auth.uid());
create policy "profiles_update_self" on public.profiles for update to authenticated using (id = auth.uid()) with check (id = auth.uid());

create policy "devices_owner_read" on public.devices for select to authenticated using (owner_id = auth.uid());
create policy "devices_owner_insert" on public.devices for insert to authenticated with check (owner_id = auth.uid());
create policy "devices_owner_update" on public.devices for update to authenticated using (owner_id = auth.uid()) with check (owner_id = auth.uid());
create policy "devices_owner_delete" on public.devices for delete to authenticated using (owner_id = auth.uid());

create policy "permissions_owner_all" on public.device_permissions for all to authenticated
using (owner_id = auth.uid()) with check (owner_id = auth.uid());
create policy "media_owner_all" on public.media_assets for all to authenticated
using (owner_id = auth.uid()) with check (owner_id = auth.uid());
create policy "sessions_owner_read" on public.assistance_sessions for select to authenticated using (owner_id = auth.uid());
create policy "sessions_owner_insert" on public.assistance_sessions for insert to authenticated with check (owner_id = auth.uid() and requested_by = auth.uid());
create policy "sessions_owner_update" on public.assistance_sessions for update to authenticated using (owner_id = auth.uid()) with check (owner_id = auth.uid());
create policy "audit_owner_read" on public.audit_logs for select to authenticated using (owner_id = auth.uid());

-- Profiles are provisioned as ordinary users. Admin promotion must be done through trusted server-side operations.
create or replace function public.handle_new_user()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
  insert into public.profiles (id, display_name, role)
  values (new.id, coalesce(new.raw_user_meta_data->>'display_name',''), 'user')
  on conflict (id) do nothing;
  return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created after insert on auth.users
for each row execute procedure public.handle_new_user();

-- Private storage bucket; object paths must start with the authenticated user's UUID.
insert into storage.buckets (id, name, public, file_size_limit)
values ('sdc-user-media','sdc-user-media',false,52428800)
on conflict (id) do nothing;

create policy "media_storage_user_upload" on storage.objects for insert to authenticated
with check (bucket_id = 'sdc-user-media' and (storage.foldername(name))[1] = auth.uid()::text);
create policy "media_storage_user_read" on storage.objects for select to authenticated
using (bucket_id = 'sdc-user-media' and (storage.foldername(name))[1] = auth.uid()::text);
create policy "media_storage_user_delete" on storage.objects for delete to authenticated
using (bucket_id = 'sdc-user-media' and (storage.foldername(name))[1] = auth.uid()::text);


-- Prevent authenticated users from promoting themselves by editing profiles.role.
create or replace function public.prevent_client_role_change()
returns trigger language plpgsql
as $$
begin
  if auth.role() <> 'service_role' and new.role is distinct from old.role then
    raise exception 'Profile role changes require trusted server-side administration';
  end if;
  return new;
end;
$$;
drop trigger if exists protect_profile_role on public.profiles;
create trigger protect_profile_role before update on public.profiles
for each row execute procedure public.prevent_client_role_change();


-- Tenant-integrity constraints: a child row's owner must own its referenced device.
alter table public.devices add constraint devices_id_owner_unique unique (id, owner_id);
alter table public.device_permissions
  add constraint permissions_device_owner_fk
  foreign key (device_id, owner_id) references public.devices(id, owner_id) on delete cascade;
alter table public.media_assets
  add constraint media_device_owner_fk
  foreign key (device_id, owner_id) references public.devices(id, owner_id) on delete cascade;
alter table public.assistance_sessions
  add constraint sessions_device_owner_fk
  foreign key (device_id, owner_id) references public.devices(id, owner_id) on delete cascade;
