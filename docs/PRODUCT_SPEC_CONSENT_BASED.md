# SDC Product Specification — Consent-Based Remote Assistance

## Product shape
- One Android owner app, installed only on the owner's phone.
- No owner cloud account, signup, or password login.
- Owner app is protected by Android device authentication / an optional local app PIN.
- The owner app requests a short-lived consent link from the backend and displays a share sheet / QR code.
- The recipient opens the link in a browser. No recipient app installation, account, signup, or pairing code is required.
- The consent page identifies the requesting owner/service, explains each requested capability, purpose, exact session expiry, and provides separate Allow and Deny actions.
- The recipient can revoke/stop an active session from the browser page.

## Supported recipient-controlled actions
- Location: one-time browser location request, only after an explicit tap and browser permission.
- Camera and microphone: only while the consent page is open and visible, after a separate explicit tap and browser permission. Prominent live indicator and Stop button are mandatory. No background capture or recording.
- Gallery/media: recipient chooses individual files/photos with the browser file picker and confirms upload. No browsing or copying the device gallery.
- Session expiry: backend expires the consent grant and active session at the displayed deadline. The recipient can stop earlier.

## Explicit non-goals
- No hidden or background camera/microphone access.
- No silent gallery extraction, screen capture, keystroke capture, or device-wide control.
- A web link cannot grant Android system-level permissions or persistent access.
- No bypass of Android/browser permission prompts.

## Owner app experience
1. Open directly to Home; no signup/login.
2. Create a request by selecting allowed capabilities and a short duration.
3. Show a clear purpose field and generate a one-time, expiring link.
4. Share link using Android Sharesheet; show request state (pending, denied, approved, active, expired, revoked).
5. During an active session, show only capabilities currently enabled by the recipient.
6. Stop/revoke the request at any time.

## Backend requirements
- Random, high-entropy, single-use consent tokens; store only token hashes.
- Short expiry; server-side enforcement for every endpoint.
- Explicit consent records with capability-level scope, purpose, timestamps, and revocation.
- Rate limits, audit events, TLS, strict CORS, and no public listing of recipients.
- No permanent device identifier or account pairing required. Use a per-request opaque session ID.
- Do not store camera/microphone media. Stream only during a visible, active session; terminate on page close, stop, or expiry.
- Media uploads are only the files explicitly selected by the recipient and must be deleted at the recipient's request or by a documented retention policy.

## Release acceptance checks
- Owner app opens without signup/login and is protected locally.
- Link opens in a normal mobile browser without recipient login or app installation.
- Consent page shows purpose, each permission, and expiry before any browser permission prompt.
- Deny, revoke, stop, and expiry all prevent further access server-side.
- Camera/mic cannot start without a visible page, explicit user action, and browser permission.
- Gallery is accessible only through explicit file selection.
- APK build and backend/web tests pass before a release is labelled ready.
