-- SDC cloud-managed configuration. Only service_role can access this table.
create table if not exists public.app_remote_config (
  id text primary key default 'global' check (id = 'global'),
  config jsonb not null default '{}'::jsonb,
  updated_by uuid references public.profiles(id) on delete set null,
  updated_at timestamptz not null default now()
);
alter table public.app_remote_config enable row level security;
revoke all on public.app_remote_config from anon, authenticated;
grant all on public.app_remote_config to service_role;
comment on table public.app_remote_config is 'Non-sensitive SDC presentation settings and safe feature availability flags. No device permissions are granted by this configuration.';
