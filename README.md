# SAURABH DEVICE CONTROL (SDC)

A consent-based device management and remote assistance platform.

## Project status

This repository is being initialized with a secure, incremental implementation. The web app will never claim access that a browser or Android OS has not granted. Camera and microphone sessions require visible, explicit approval. Media synchronization is opt-in, permission-scoped, and user-controllable.

## Planned components

- `apps/web` — responsive public website, user portal, and owner dashboard.
- `apps/android` — Android companion app for permission-aware device registration and opt-in media synchronization.
- `services/api` — authenticated API and session services.
- `supabase/migrations` — PostgreSQL schema, RLS policies, and storage policies.
- `docs` — setup, security, deployment, and API documentation.

## Initial milestone

Establish the web foundation, documented API contract, database migrations, and CI checks. Android and live-session functionality will be added only with real platform permissions and tested integrations.

## Security principles

1. No stealth collection, recording, or monitoring.
2. No bypassing OS/browser permissions.
3. Users can see, pause, and revoke access.
4. Admin authorization is enforced server-side.
5. Private media remains in private storage and is served with short-lived authorization.
6. No secrets are committed to this repository.

## Local development

See `docs/SETUP.md` for the staged setup instructions. Copy `.env.example` to `.env` and supply your own credentials; never commit `.env`.

## Status

Scaffold in progress. Features are not considered complete until implemented and tested against real services and devices.
