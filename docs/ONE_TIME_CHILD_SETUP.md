# One-time child setup and ongoing family sharing

## Product flow

1. The child signs in to their own SDC Child account.
2. The child accepts a one-time invitation from a known parent/guardian.
3. The app registers the current device and shows a clear setup checklist.
4. Each permission is requested only for a feature that is implemented and explained. Android system permission/settings screens remain the authority.
5. The app records the current OS permission state and reports changes to the linked parent's device overview.
6. Parent dashboards refresh device and permission status periodically. Sharing data is available only for capabilities that are implemented, enabled, and disclosed below.

## Capability matrix for the current branch

| Capability | Current behavior | One-time setup requirement |
| --- | --- | --- |
| Device model, OS, battery, free storage | Background heartbeat via WorkManager | No dangerous runtime permission |
| Permission status | `Perms.report` reports camera, microphone, location, media and notification state | Manifest declarations and actual feature implementation must match before requesting |
| Daily aggregate screen time | Child can enable Usage Access and separately allow daily total sharing | Android Usage Access special settings + explicit in-app opt-in |
| Location | Not implemented in this branch | Do not request location until visible foreground sharing is implemented |
| Photos/files | Legacy background scanner disabled; explicit picker flow only | Use Android system picker; do not request broad gallery access |
| Camera/microphone | No remote streaming implementation in this branch | Do not request microphone; camera is used only for an explicitly started QR scan or a future visible session |
| Screen sharing | Not implemented in this branch | Do not request or claim access |

## Required implementation gates

- Add a first-run checklist after child account sign-in and before the dashboard, with a skip/continue path and clear status for each supported capability.
- Request only permissions used by a shipped feature. Never show an all-permissions grant button or repeatedly prompt after denial.
- Add Android manifest declarations only alongside a real feature and its user-facing explanation.
- Re-check permission state when the app resumes; Android permissions can be revoked in Settings at any time.
- Keep camera/microphone/screen sessions visibly active and user initiated. No hidden capture, permission bypass, or persistence after revocation.
- Continue to show the child a visible family-link and sharing status screen, with unlink/revoke controls.
- Parent UI must distinguish “permission granted” from “data currently being shared”; a granted permission alone is not evidence of an active feed.
- Do not label the device “fully managed” unless it is actually enrolled through a supported Android Enterprise Device Owner provisioning flow.

## Validation still required

- Android parent and child debug builds on GitHub Actions.
- Server and web CI.
- Physical-device testing on supported Android versions, including denied/revoked permissions, reboot, offline state, and unlink.
- Supabase schema/RLS and deployed API integration tests.

This document describes the intended safe one-time setup behavior; it does not claim that the unimplemented capabilities above are available.
