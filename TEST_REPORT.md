# Test report (honest status, 14 Dec 2026)
**Executed and passed:** `server/test/security.test.js`: 5/5 (token generation + hashing, online window, MIME allow-list, file-name sanitising, password policy) via `node --test`. Syntax checks on all server JS and all web JSX files.
**Executed, not a test:** Kotlin files brace-balance check only.
**NOT executed (no network/SDK/credentials in the authoring environment):** `npm install`, web build, Android build, SQL migration, any call to a live Supabase.
**NOT written yet:** API integration tests (auth, authorization, pairing replay/expiry, upload authorization, session lifecycle), RLS cross-user tests, web UI tests, Android instrumented tests (permission denial/revocation, sync, network loss), security tests (unauthorized admin, expired tokens, unauthorized media).
CI (`.github/workflows`) runs the server tests and web build on every push; nothing is "passed" until a run is green.
**Acceptance criteria:** none can be confirmed until the stack is deployed and tested; live camera/audio streaming to the admin is not built.
