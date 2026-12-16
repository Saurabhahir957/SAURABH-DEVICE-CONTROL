# Resource-sharing consent

The Child app now has separate, revocable consent preferences for four future sharing categories:

- `camera`
- `contacts`
- `gallery`
- `screen_sharing`

These are consent records only. Changing a preference does not open a camera, read the address book, upload photos, or capture the screen. Those capture and transfer workflows are not implemented by this change.

## API

- `GET /family/resource-consents?device_id=<uuid>` — the authenticated child reads consent for their own active device.
- `POST /family/resource-consents` — body: `{ "device_id": "<uuid>", "resource": "camera|contacts|gallery|screen_sharing", "status": "granted|denied" }`.

A grant requires an active family link. Either decision can be changed by the child at any time. The parent dashboard receives read-only status through `GET /family/links/:id/devices`. Every change is audit logged.

## Security

- Device ownership is checked on every child read/write.
- The database table has RLS enabled and is not directly readable by `anon` or `authenticated`; access is through the authenticated API using the backend service role.
- A consent record is not a substitute for Android runtime permission, the system photo picker, or the Android MediaProjection confirmation flow.
- Any future capture feature must be initiated visibly by the device user, with system permission UI and an in-session stop control.
