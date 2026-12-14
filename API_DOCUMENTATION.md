# API (JSON, `Authorization: Bearer <access_token>` except /auth)
| Method & path | Who | Purpose |
|---|---|---|
| POST /auth/register, /login, /refresh, /logout, /reset-password | public | account + tokens |
| GET/PATCH/DELETE /me; GET /me/notifications; POST /me/notifications/:id/read; GET /me/security | user | profile, notifications, login+activity history, account deletion (`{confirm:"DELETE"}`) |
| POST /devices/pairing | user | create 5-min single-use code |
| POST /devices/pairing/claim `{token,name,...info}` | user (app) | pair device |
| GET /devices, GET/PATCH /devices/:id, DELETE /devices/:id, POST /devices/:id/disconnect | owner | list, details, rename, remove |
| POST /devices/:id/heartbeat | owner (app) | online signal + device info |
| PUT /devices/:id/permissions `{permission,status}`; GET .../permissions/history | owner | report/read permission state |
| POST /media/jobs; PATCH /media/jobs/:id `{status}` | owner | start/pause/stop sync |
| POST /media/authorize; POST /media/:id/complete | owner (app) | signed upload + confirm |
| GET /media; GET /media/:id/url; DELETE /media/:id | owner | list, 60 s preview URL, delete |
| POST /sessions `{device_id,kind}` | admin | request session |
| GET /sessions; POST /sessions/:id/approve `{approve}`; /start; /end | participants | lifecycle |
| GET /admin/stats, /devices, /devices/:id, /users, /security-events, /audit-logs; POST /admin/devices/:id/approve; GET /admin/media/:id/url | admin | dashboard data |
Errors: `{error}` (400 validation incl. `details`, 401, 403, 404, 409, 413, 415, 429, 500).
