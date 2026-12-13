# Security and privacy baseline

- All sensitive collection is opt-in, purpose-specific and visible to the device owner.
- Website signup does not grant camera, microphone, location or media permission.
- Camera and microphone sessions require a user-initiated approval and visible active-session indicator.
- Android media access must follow the current Android permission model, including partial/selected access where applicable.
- Users can pause synchronization, revoke OS permissions and disconnect their device.
- No stealth monitoring, hidden recording, permission bypass, unrelated-app control or silent upload is permitted.
- Admin roles are assigned and checked server-side; client-side flags are never authorization.
- Private media is stored in private buckets and accessed through short-lived authorized URLs.
- Every privileged read, download, pairing, approval and administrative change is auditable.
- Secrets belong in hosting-provider secret storage, never in source control.

## Incident response
Disable affected tokens/sessions, preserve audit evidence, notify impacted users where appropriate, rotate exposed credentials, and document remediation before restoring service.
