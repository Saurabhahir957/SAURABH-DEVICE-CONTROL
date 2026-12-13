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

-- Avoid recursive profiles RLS evaluation in administrator policies.
create or replace function public.is_sdc_admin()
returns boolean language sql stable security definer set search_path = public
as $$ select exists (select 1 from public.profiles where id = auth.uid() and role = 'admin'); $$;
revoke all on function public.is_sdc_admin() from public;
grant execute on function public.is_sdc_admin() to authenticated;
drop policy if exists "admin_profiles_read" on public.profiles;
drop policy if exists "admin_devices_read" on public.devices;
drop policy if exists "admin_sessions_read" on public.assistance_sessions;
drop policy if exists "admin_audit_read" on public.audit_logs;
create policy "admin_profiles_read" on public.profiles for select to authenticated using (public.is_sdc_admin());
create policy "admin_devices_read" on public.devices for select to authenticated using (public.is_sdc_admin());
create policy "admin_sessions_read" on public.assistance_sessions for select to authenticated using (public.is_sdc_admin());
create policy "admin_audit_read" on public.audit_logs for select to authenticated using (public.is_sdc_admin());

create or replace function public.consume_sdc_pairing_code(p_token_hash text)
returns boolean language plpgsql security definer set search_path = public
as $$
declare changed integer;
begin
  update public.device_pairing_codes set consumed_at = now()
  where token_hash = p_token_hash and owner_id = auth.uid() and consumed_at is null and expires_at > now();
  get diagnostics changed = row_count;
  return changed = 1;
end;
$$;
revoke all on function public.consume_sdc_pairing_code(text) from public;
grant execute on function public.consume_sdc_pairing_code(text) to authenticated;

-- The authenticated owner may mint an opaque hash; the raw code is never stored.
create policy "pairing_owner_insert" on public.device_pairing_codes
  for insert to authenticated with check (owner_id = auth.uid() and consumed_at is null);
-- Users may append audit events only for their own account.
create policy "audit_owner_insert" on public.audit_logs
  for insert to authenticated with check (actor_id = auth.uid() and owner_id = auth.uid());
