create table if not exists public.consent_shared_files (
  id uuid primary key default gen_random_uuid(),
  consent_request_id uuid not null references public.consent_requests(id) on delete cascade,
  storage_path text not null unique,
  file_name text not null,
  mime_type text not null,
  size_bytes bigint not null check (size_bytes > 0 and size_bytes <= 10485760),
  status text not null default 'pending' check (status in ('pending','uploaded','failed')),
  created_at timestamptz not null default now(),
  uploaded_at timestamptz
);
create index if not exists consent_shared_files_request_idx on public.consent_shared_files(consent_request_id, created_at desc);
alter table public.consent_shared_files enable row level security;
revoke all on public.consent_shared_files from public, anon, authenticated;
insert into storage.buckets (id,name,public,file_size_limit,allowed_mime_types)
values ('consent-media','consent-media',false,10485760,array['image/jpeg','image/png','image/webp','application/pdf'])
on conflict (id) do update set public=false,file_size_limit=10485760,allowed_mime_types=array['image/jpeg','image/png','image/webp','application/pdf'];
