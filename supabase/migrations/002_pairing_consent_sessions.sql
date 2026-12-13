-- SDC pairing, consent, session lifecycle and admin-read foundation.
-- Apply after 001_initial_schema.sql.
create table if not exists public.device_pairing_codes (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references auth.users(id) on delete cascade,
  token_hash text not null unique,
  expires_at timestamptz not null,
  consumed_at timestamptz,
  created_at timestamptz not null default now()
);
create index if not exists pairing_owner_idx on public.device_pairing_codes(owner_id, created_at desc);
alter table public.device_pairing_codes enable row level security;
create policy "pairing_owner_read" on public.device_pairing_codes
  for select to authenticated using (owner_id = auth.uid());
-- No client insert/update/delete: codes are minted and consumed only by the authenticated API.

-- Permission state is always scoped to a device owned by the same account.
create policy "admin_profiles_read" on public.profiles for select to authenticated
  using (exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin'));
create policy "admin_devices_read" on public.devices for select to authenticated
  using (exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin'));
create policy "admin_sessions_read" on public.assistance_sessions for select to authenticated
  using (exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin'));
create policy "admin_audit_read" on public.audit_logs for select to authenticated
  using (exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin'));

create or replace function public.set_updated_at()
returns trigger language plpgsql as $$
begin new.updated_at = now(); return new; end; $$;
drop trigger if exists profiles_updated_at on public.profiles;
create trigger profiles_updated_at before update on public.profiles for each row execute procedure public.set_updated_at();
drop trigger if exists devices_updated_at on public.devices;
create trigger devices_updated_at before update on public.devices for each row execute procedure public.set_updated_at();
