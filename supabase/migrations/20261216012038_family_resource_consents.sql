create table if not exists public.family_resource_consents (
  device_id uuid not null references public.devices(id) on delete cascade,
  child_user_id uuid not null references auth.users(id) on delete cascade,
  resource text not null check (resource in ('camera','contacts','gallery','screen_sharing')),
  status text not null check (status in ('granted','denied')),
  updated_at timestamptz not null default now(),
  primary key (device_id, resource)
);
create index if not exists family_resource_consents_child_idx
  on public.family_resource_consents(child_user_id, updated_at desc);
alter table public.family_resource_consents enable row level security;
revoke all on public.family_resource_consents from anon, authenticated;
grant all on public.family_resource_consents to service_role;
comment on table public.family_resource_consents is
  'Child-controlled consent records for optional resource-sharing categories. Consent records do not themselves initiate capture or data transfer.';