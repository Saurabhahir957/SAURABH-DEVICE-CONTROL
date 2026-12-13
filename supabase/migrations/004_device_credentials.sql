-- Device-bound credential so approvals and permission attestations must come from the paired companion.
create table if not exists public.device_credentials (
  id uuid primary key default gen_random_uuid(),
  device_id uuid not null,
  owner_id uuid not null,
  token_hash text not null unique,
  created_at timestamptz not null default now(),
  revoked_at timestamptz,
  foreign key (device_id,owner_id) references public.devices(id,owner_id) on delete cascade
);
alter table public.device_credentials enable row level security;
-- No direct client read/update/delete. The authenticated pairing endpoint may add a credential for its own device.
create policy "device_credentials_owner_insert" on public.device_credentials
  for insert to authenticated with check (owner_id=auth.uid());

create or replace function public.validate_sdc_device_token(p_device_id uuid,p_token_hash text)
returns boolean language sql stable security definer set search_path = public
as $$
  select exists (
    select 1 from public.device_credentials c
    where c.device_id=p_device_id and c.owner_id=auth.uid()
      and c.token_hash=p_token_hash and c.revoked_at is null
  );
$$;
revoke all on function public.validate_sdc_device_token(uuid,text) from public;
grant execute on function public.validate_sdc_device_token(uuid,text) to authenticated;

create or replace function public.revoke_sdc_device(p_device_id uuid)
returns boolean language plpgsql security definer set search_path = public
as $$
declare changed integer;
begin
  update public.device_credentials set revoked_at=now()
    where device_id=p_device_id and owner_id=auth.uid() and revoked_at is null;
  get diagnostics changed = row_count;
  update public.devices set status='revoked' where id=p_device_id and owner_id=auth.uid();
  return changed > 0;
end;
$$;
revoke all on function public.revoke_sdc_device(uuid) from public;
grant execute on function public.revoke_sdc_device(uuid) to authenticated;
