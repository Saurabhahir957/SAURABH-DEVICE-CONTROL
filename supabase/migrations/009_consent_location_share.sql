-- Store one-time location only after the recipient explicitly shares it.
alter table public.consent_requests
  add column if not exists shared_location jsonb,
  add column if not exists location_shared_at timestamptz;

comment on column public.consent_requests.shared_location is
  'One-time coordinates submitted by the recipient after explicit browser geolocation permission; never populated by approval alone.';
