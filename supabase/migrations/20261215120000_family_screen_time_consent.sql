create table if not exists public.family_screen_time_consents (
  device_id uuid primary key references public.devices(id) on delete cascade,
  child_user_id uuid not null references public.profiles(id) on delete cascade,
  status text not null default 'denied' check (status in ('granted','denied')),
  updated_at timestamptz not null default now(),
  constraint family_screen_time_consents_device_owner unique(device_id, child_user_id)
);
create index if not exists family_screen_time_consents_child_idx on public.family_screen_time_consents(child_user_id);
alter table public.family_screen_time_consents enable row level security;
revoke all on public.family_screen_time_consents from anon, authenticated;
grant all on public.family_screen_time_consents to service_role;
comment on table public.family_screen_time_consents is 'Child-controlled consent for sharing only a daily aggregate screen-time total.';
