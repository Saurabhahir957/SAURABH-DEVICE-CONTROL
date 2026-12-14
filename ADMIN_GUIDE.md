# Admin guide
Admin = a row in `admin_roles` (SQL only; users cannot grant it to themselves). Sign in and open `/#/admin`.
- **Overview:** live counts from the database; "online" = device checked in within 90 s.
- **Devices / device page:** info, reported permissions, session history, media the user chose to sync. Open a file → 60-second link, logged.
- **Request a session:** only enabled when the user granted that permission. The user must approve on the phone; requests expire in 5 minutes; sessions cap at 30 minutes; either side can end instantly.
- **Pending devices:** set `REQUIRE_PAIRING_APPROVAL=true` to hold new devices until you approve them.
- **Security center / Activity logs:** failed logins, invalid tokens, unauthorized admin attempts, and every admin view or action.
Live video to the admin is not implemented yet.
