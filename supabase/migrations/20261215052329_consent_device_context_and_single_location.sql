alter table public.consent_requests add column if not exists device_context jsonb;
comment on column public.consent_requests.device_context is 'Limited browser/device category disclosed to the recipient and shared with the requester only when the recipient submits a consent decision.';
