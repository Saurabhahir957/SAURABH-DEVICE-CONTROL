# Camera session verification checklist

## Build and install
- Build both APK variants from the same feature-branch commit using the repository's Android APK Build workflow.
- On a branch push, the workflow publishes a prerelease containing `SDC-Parent-debug.apk` and `SDC-Child-debug.apk`. Pull-request builds compile both APKs but do not publish a release.
- Install the Parent APK on the parent device and the Child APK on the child's device. Do not swap the variants.
- These are debug builds for testing, not production-signed releases.

## Prerequisites
- Apply the camera signalling migration in Supabase.
- Deploy the updated API.
- Configure a Coturn service and the API environment variables `TURN_URLS` and `TURN_SHARED_SECRET`.
- Install matching Parent and Child debug APKs from the same build.

## Consent and permission
1. Link the two accounts using the existing family invitation flow.
2. Register the child's phone.
3. From SDC Parent, send a camera request.
4. Confirm the child sees the request and can decline it.
5. Accept on the child phone and confirm Android shows the normal camera permission prompt.
6. Deny permission and confirm the session ends and the parent cannot start it.
7. Repeat, grant permission, and confirm the parent can start only after the grant is recorded.

## Live session
1. Confirm the child sees a local camera preview and a clear active-sharing label.
2. Confirm the parent receives the remote video.
3. Tap Stop on the child phone and confirm the parent viewer closes.
4. Repeat and use Stop on the parent; confirm the child camera closes.
5. Repeat and send the child app to the background; confirm the session ends and the camera is released.
6. Confirm session expiry and family unlinking stop signalling.
7. Test on Wi-Fi and mobile data. Without a configured TURN relay, NAT/firewall failures are expected.

## Privacy checks
- No microphone permission is requested.
- No camera foreground service or background capture exists.
- No video/audio media is uploaded or stored by the SDC API.
- Child can decline every request and can stop every active session.
