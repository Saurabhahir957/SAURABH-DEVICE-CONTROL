-- Make Parent–Child invitation acceptance atomic and safe to retry.
-- Existing production data was checked for duplicate parent/child pairs before
-- adding this uniqueness guarantee.
create unique index if not exists family_links_parent_child_uidx
  on public.family_links(parent_user_id, child_user_id);

create or replace function public.accept_family_invite(
  p_token_hash text,
  p_child_user_id uuid
) returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_invite public.family_invites%rowtype;
  v_link public.family_links%rowtype;
  v_now timestamptz := now();
begin
  select * into v_invite
    from public.family_invites
   where token_hash = p_token_hash
   for update;

  if not found then
    raise exception using message = 'INVITE_INVALID', errcode = 'P0001';
  end if;

  if v_invite.claimed_at is not null then
    if v_invite.child_user_id = p_child_user_id then
      select * into v_link
        from public.family_links
       where parent_user_id = v_invite.parent_user_id
         and child_user_id = p_child_user_id
         and status = 'active'
       limit 1;
      if found then
        return jsonb_build_object(
          'id', v_link.id, 'status', v_link.status,
          'accepted_at', v_link.accepted_at,
          'parent_user_id', v_link.parent_user_id
        );
      end if;
    end if;
    raise exception using message = 'INVITE_INVALID', errcode = 'P0001';
  end if;

  if v_invite.expires_at <= v_now then
    raise exception using message = 'INVITE_EXPIRED', errcode = 'P0001';
  end if;

  if v_invite.parent_user_id = p_child_user_id then
    raise exception using message = 'INVITE_SELF_ACCEPT', errcode = 'P0001';
  end if;

  -- Serialize simultaneous invitations for the same parent/child pair.
  perform pg_advisory_xact_lock(
    hashtextextended(v_invite.parent_user_id::text || ':' || p_child_user_id::text, 0)
  );

  select * into v_link
    from public.family_links
   where parent_user_id = v_invite.parent_user_id
     and child_user_id = p_child_user_id
   limit 1
   for update;

  if found then
    if v_link.status = 'revoked' then
      update public.family_links
         set status = 'active', accepted_at = v_now, revoked_at = null
       where id = v_link.id
       returning * into v_link;
    end if;
  else
    insert into public.family_links(parent_user_id, child_user_id, status, accepted_at)
    values (v_invite.parent_user_id, p_child_user_id, 'active', v_now)
    returning * into v_link;
  end if;

  update public.family_invites
     set claimed_at = v_now, child_user_id = p_child_user_id
   where id = v_invite.id;

  return jsonb_build_object(
    'id', v_link.id, 'status', v_link.status,
    'accepted_at', v_link.accepted_at,
    'parent_user_id', v_link.parent_user_id
  );
end;
$$;

revoke all on function public.accept_family_invite(text, uuid) from public, anon, authenticated;
grant execute on function public.accept_family_invite(text, uuid) to service_role;
