# Camera session implementation status

## Implemented in this branch

- A linked parent can request a short-lived camera session for a registered child device.
- The child sees the incoming request and can accept or decline it. Acceptance is followed by the normal Android camera runtime-permission prompt.
- The server permits the requester to start only after child approval and a recorded granted camera permission.
- WebRTC offer/answer/ICE signalling is authenticated and restricted to the two participants in an active session. The API stores signalling metadata only; camera frames are not uploaded to or stored by SDC.
- The child camera is opened only by the visible camera screen. The child sees a local preview, a sharing indicator and a Stop control. Leaving the foreground or ending the session releases the capture and ends the server session.
- Either participant can stop the session. Approval requests expire after five minutes and active sessions after thirty minutes.
- Requests and starts are rejected for revoked or unapproved devices.

## Remaining release requirements

- Apply `supabase/migrations/20261217130000_camera_session_signalling.sql` to the target Supabase project.
- Configure `TURN_URLS` and `TURN_SHARED_SECRET` for reliable connectivity across mobile networks. STUN-only connectivity is not guaranteed through restrictive NATs/firewalls.
- Complete the two-device test plan in `android/CAMERA_SESSION_TEST_PLAN.md` on real Android devices and networks.
- Add live Supabase integration tests for owner-only approval, requester-only start, participant-only stop, expiry, family unlinking, revoked-device handling and unauthorized signalling.
- Verify the foreground lifecycle and camera release behavior across Android versions and manufacturer battery-management settings.

## Explicit limitations

- Camera sharing is foreground-only and depends on the child keeping the SDC camera screen visible. No background camera service, microphone capture, camera recording or media upload is implemented.
- A successful Android debug build does not prove live WebRTC connectivity or production readiness.
- The generic browser consent-link feature is separate. Its `camera_live` and `microphone_live` labels do not activate those sensors.

## Location and app-blocking status

- Guardian location reporting is periodic and requires strict mode, the parent's location policy and the child's Android location permissions.
- App blocking is app-level and visible in the child app's parent-rules screen. It does not inspect, copy or upload gallery files.
