# SDC API

## Run locally

```sh
cd services/api
cp .env.example .env
npm install
npm run dev
```

Configure a Supabase project and apply `supabase/migrations/001_initial_schema.sql` before using protected routes.

## Implemented endpoints
- `GET /health` — service health only.
- `GET /api/v1/me` — validates the Supabase access token and returns the signed-in identity.
- `GET /api/v1/devices` — lists the authenticated user's devices under database RLS.
- `POST /api/v1/devices` — registers a device owned by the authenticated user.

This is an initial API foundation, not the complete product. Pairing, admin operations, media sync, and live sessions are not implemented yet. The service deliberately does not use a service-role key for user-scoped queries.
