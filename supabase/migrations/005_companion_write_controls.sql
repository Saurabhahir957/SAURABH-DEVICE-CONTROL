-- Tighten owner-write policies: sensitive state changes must come from a paired companion credential.
drop policy if exists "permissions_owner_all" on public.device_permissions;
create policy "permissions_owner_read" on public.device_permissions
  for select to authenticated using (owner_id = auth.uid());

drop policy if exists "sessions_owner_update" on public.assistance_sessions;

create or replace function public.set_sdc_device_permission(
  p_device_id uuid, p_token_hash text, p_permission text, p_status text, p_purpose text
) returns jsonb
language plpgsql security definer set search_path = public
as $$
declare result_row public.device_permissions;
begin
  if not exists (
    select 1 from public.device_credentials c
    join public.devices d on d.id=c.device_id and d.owner_id=c.owner_id
    where c.device_id=p_device_id and c.owner_id=auth.uid()
      and c.token_hash=p_token_hash and c.revoked_at is null and d.status <> 'revoked'
  ) then raise exception 'Valid paired device credential required'; end if;
  if p_permission not in ('camera','microphone','location','media','notifications')
    or p_status not in ('granted','denied','revoked','limited','unavailable')
    or length(trim(p_purpose)) < 3 or length(p_purpose) > 240
  then raise exception 'Invalid permission update'; end if;
  insert into public.device_permissions(device_id,owner_id,permission,status,purpose,updated_at)
  values(p_device_id,auth.uid(),p_permission,p_status,trim(p_purpose),now())
  on conflict(device_id,permission) do update
    set status=excluded.status,purpose=excluded.purpose,updated_at=now()
  returning * into result_row;
  return jsonb_build_object('id',result_row.id,'permission',result_row.permission,
    'status',result_row.status,'purpose',result_row.purpose,'updated_at',result_row.updated_at);
end;
$$;
revoke all on function public.set_sdc_device_permission(uuid,text,text,text,text) from public;
grant execute on function public.set_sdc_device_permission(uuid,text,text,text,text) to authenticated;

create or replace function public.decide_sdc_session(
  p_session_id uuid, p_device_id uuid, p_token_hash text, p_decision text
) returns jsonb
language plpgsql security definer set search_path = public
as $$
declare result_row public.assistance_sessions;
begin
  if p_decision not in ('approved','rejected') then raise exception 'Invalid decision'; end if;
  if not exists (
    select 1 from public.device_credentials c
    join public.devices d on d.id=c.device_id and d.owner_id=c.owner_id
    where c.device_id=p_device_id and c.owner_id=auth.uid()
      and c.token_hash=p_token_hash and c.revoked_at is null and d.status <> 'revoked'
  ) then raise exception 'Valid paired device credential required'; end if;
  update public.assistance_sessions s
    set status=p_decision,
        approved_at=case when p_decision='approved' then now() else null end
    where s.id=p_session_id and s.device_id=p_device_id
      and s.owner_id=auth.uid() and s.status='pending'
  returning * into result_row;
  if not found then raise exception 'Session is not pending or does not belong to this device'; end if;
  return jsonb_build_object('id',result_row.id,'status',result_row.status,
    'approved_at',result_row.approved_at,'device_id',result_row.device_id);
end;
$$;
revoke all on function public.decide_sdc_session(uuid,uuid,text,text) from public;
grant execute on function public.decide_sdc_session(uuid,uuid,text,text) to authenticated;

create or replace function public.end_sdc_session(p_session_id uuid)
returns jsonb language plpgsql security definer set search_path = public
as $$
declare result_row public.assistance_sessions;
begin
  update public.assistance_sessions s set status='ended',ended_at=now()
    where s.id=p_session_id and s.owner_id=auth.uid()
      and s.status in ('pending','approved','active')
  returning * into result_row;
  if not found then raise exception 'Session is not active or does not belong to this account'; end if;
  return jsonb_build_object('id',result_row.id,'status',result_row.status,'ended_at',result_row.ended_at);
end;
$$;
revoke all on function public.end_sdc_session(uuid) from public;
grant execute on function public.end_sdc_session(uuid) to authenticated;
