# Camera session implementation status

## Implemented in this branch

- A parent/requester can request a camera or microphone session without requiring the Android runtime permission to have been granted in advance.
- The device owner must explicitly approve or deny the request.
- Only the requester can start a session after approval.
- Either participant can end an active session immediately.
- Existing server-side expiry remains enforced: approval requests expire after five minutes and active sessions expire after thirty minutes.

## Required before a live camera feature can be called complete

- Child app must show an incoming request with requester identity, purpose, requested capability, and expiry.
- After the child taps Accept, Android must show its normal runtime camera permission prompt if needed.
- Capture must only run while the child app is visible in the foreground, with a persistent in-app camera indicator and a prominent Stop control.
- Leaving the foreground, rejecting, stopping, losing the session, or reaching expiry must release the camera and terminate the session.
- Parent app must show a stream only after both owner approval and the child's local runtime permission grant.
- Add an authenticated, short-lived WebRTC signalling channel with strict participant/session checks. Do not store or record camera media.
- Add integration tests for owner-only approval, requester-only start, participant-only stop, expiry, and unauthorized access.

## Current limitation

The existing /sessions API records consent and session lifecycle only. It does not provide WebRTC signalling or a video transport, so this branch does **not** yet deliver a live camera preview. Do not label the feature live or ship it as complete until the Android foreground capture flow, signalling, parent viewer, and end-to-end tests are implemented.

## Location and app-blocking status

- The existing guardian policy can enable or disable location reporting for a linked child.
- The child app requests Android location permission visibly; Android permission controls remain available to the child.
- The child guardian service reports the last known location periodically while strict mode and the parent location policy are enabled. This is periodic location reporting, not a continuous real-time tracking stream.
- The parent app already has an installed-app list and a block-list editor. This branch adds a shortcut to select apps whose visible name or package identifies them as Gallery or Photos; the parent must still save the rules. The restriction is app-level and visible in the child app's parent-rules screen.
- This does not inspect, copy, upload, or hide access to photos or other gallery files.
