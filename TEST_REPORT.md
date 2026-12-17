# Test report (17 Dec 2026)

## Latest CI verification

- Server and web CI: successful on current PR head `b0bab1388d9c0de74c09c9b7b4aef18c9a71fac0` (GitHub Actions run [50057069222](https://github.com/Saurabhahir957/SAURABH-DEVICE-CONTROL/actions/runs/50057069222)).
- Server test suite: 22 Node test cases passed on commit `53a66997b3bd43d307a79481639f9f19f7e30df2`, which contains the current server implementation and device-approval guard. The later commits on the current PR head changed documentation only.
- Web: Vite production build passed on the current PR head.
- Android: Parent and Child debug APK builds passed on the current PR head (GitHub Actions run [50057069241](https://github.com/Saurabhahir957/SAURABH-DEVICE-CONTROL/actions/runs/50057069241)). The release-publication step was skipped for this feature branch; no release was published.

## Not yet automated

- Live Supabase integration tests for authentication, pairing replay/expiry, family-link permissions, strict-mode enforcement, uploads, camera-session lifecycle and row-level security.
- Web browser end-to-end tests.
- Android instrumented/device tests for blocking, limits, bedtime, device-owner restrictions, camera lifecycle and tamper alerts.

## Manual device checks still required

- Complete the two-device camera test plan in `android/CAMERA_SESSION_TEST_PLAN.md`, including Wi-Fi/mobile-data connectivity and Stop/background behavior.
- Apply the camera-signalling migration and configure TURN before relying on live camera sessions outside a controlled test.
- Verify blocking overlay and device-owner provisioning on supported Android versions.
- Verify location behavior after reboot and battery impact of the foreground guardian check.

## Dependency advisory

A previous server CI install reported one high-severity npm dependency advisory. The affected package and remediation have not yet been identified from the available workflow output. Run and review `npm audit` before release; do not apply a force-upgrade without checking compatibility.
