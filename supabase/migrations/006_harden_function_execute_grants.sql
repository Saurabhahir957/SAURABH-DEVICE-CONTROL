-- SDC migration 006: tighten SECURITY DEFINER function grants and pin trigger search paths.
-- All API RPCs below require an authenticated caller and validate auth.uid()/paired credentials.
-- Trigger-only helpers must not be callable directly through PostgREST.
revoke all on function public.handle_new_user() from public, anon, authenticated;
revoke all on function public.prevent_client_role_change() from public, anon, authenticated;
revoke all on function public.set_updated_at() from public, anon, authenticated;

create or replace function public.prevent_client_role_change()
returns trigger language plpgsql
set search_path = public
as $$
begin
  if auth.role() <> 'service_role' and new.role is distinct from old.role then
    raise exception 'Profile role changes require trusted server-side administration';
  end if;
  return new;
end;
$$;

create or replace function public.set_updated_at()
returns trigger language plpgsql
set search_path = public
as $$
begin
  new.updated_at = now();
  return new;
end;
$$;

-- Revoke broad defaults explicitly, then grant only the signed-in role needed by the API/RLS.
revoke all on function public.is_sdc_admin() from public, anon;
grant execute on function public.is_sdc_admin() to authenticated;

revoke all on function public.consume_sdc_pairing_code(text) from public, anon;
grant execute on function public.consume_sdc_pairing_code(text) to authenticated;

revoke all on function public.validate_sdc_device_token(uuid,text) from public, anon;
grant execute on function public.validate_sdc_device_token(uuid,text) to authenticated;

revoke all on function public.revoke_sdc_device(uuid) from public, anon;
grant execute on function public.revoke_sdc_device(uuid) to authenticated;

revoke all on function public.set_sdc_device_permission(uuid,text,text,text,text) from public, anon;
grant execute on function public.set_sdc_device_permission(uuid,text,text,text,text) to authenticated;

revoke all on function public.decide_sdc_session(uuid,uuid,text,text) from public, anon;
grant execute on function public.decide_sdc_session(uuid,uuid,text,text) to authenticated;

revoke all on function public.end_sdc_session(uuid) from public, anon;
grant execute on function public.end_sdc_session(uuid) to authenticated;
