-- Short-lived WebRTC signalling only. Camera/audio media never passes through or is stored by SDC.
create table if not exists public.camera_session_signals (
  id uuid primary key default gen_random_uuid(),
  session_id uuid not null references public.assistance_sessions(id) on delete cascade,
  sender_id uuid not null references public.profiles(id) on delete cascade,
  recipient_id uuid not null references public.profiles(id) on delete cascade,
  signal_type text not null check (signal_type in ('offer','answer','candidate')),
  payload jsonb not null,
  created_at timestamptz not null default now(),
  constraint camera_signals_distinct_participants check (sender_id <> recipient_id),
  constraint camera_signals_payload_size check (octet_length(payload::text) <= 16384)
);
create index if not exists camera_session_signals_poll_idx
  on public.camera_session_signals(session_id, recipient_id, created_at);
alter table public.camera_session_signals enable row level security;
revoke all on public.camera_session_signals from anon, authenticated;
grant all on public.camera_session_signals to service_role;
comment on table public.camera_session_signals is
  'Short-lived WebRTC offer/answer/ICE metadata only. Never store camera frames, audio, recordings or media blobs.';
