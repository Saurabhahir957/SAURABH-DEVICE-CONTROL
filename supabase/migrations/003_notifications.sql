-- In-app notification inbox and indexes for operational dashboards.
create table if not exists public.notifications (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  kind text not null check (kind in ('session','device','media','account','system')),
  title text not null check (length(title) between 1 and 120),
  body text not null check (length(body) between 1 and 500),
  read_at timestamptz,
  created_at timestamptz not null default now()
);
create index if not exists notifications_user_created_idx on public.notifications(user_id,created_at desc);
alter table public.notifications enable row level security;
create policy "notifications_read_self" on public.notifications for select to authenticated using (user_id=auth.uid());
create policy "notifications_insert_self" on public.notifications for insert to authenticated with check (user_id=auth.uid());
create policy "notifications_update_self" on public.notifications for update to authenticated using (user_id=auth.uid()) with check (user_id=auth.uid());
