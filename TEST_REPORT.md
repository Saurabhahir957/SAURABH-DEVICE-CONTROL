# Test report (17 Dec 2026)

## Automated checks

- Server: 22 Node test cases passed in CI on commit `53a66997b3bd43d307a79481639f9f19f7e30df2`, which includes the device-approval guard change. Coverage includes API wiring/auth smoke tests, bounded WebRTC signalling validation, participant checks, guardian policy helpers, pairing-token utilities, online-state logic, MIME/file-name validation and password policy.
- Web: Vite production build passed in CI.
- Android: Parent and Child debug APK builds and Android UI screenshot workflow passed on commit `d7ea8d42b63693ac3cfa435926703cb7fd6992d7`. No Android source files changed after that commit in the reviewed branch history.

## Not yet automated

- Live Supabase integration tests for authentication, pairing replay/expiry, family-link permissions, strict-mode enforcement, uploads, camera-session lifecycle and row-level security.
- Web browser end-to-end tests.
- Android instrumented/device tests for blocking, limits, bedtime, device-owner restrictions, camera lifecycle and tamper alerts.

## Manual device checks still required

- Complete the two-device camera test plan in `android/CAMERA_SESSION_TEST_PLAN.md`, including Wi-Fi/mobile-data connectivity and Stop/background behavior.
- Verify blocking overlay and device-owner provisioning on supported Android versions.
- Verify location behavior after reboot and battery impact of the foreground guardian check.
- Apply the camera-signalling migration and configure TURN before relying on live camera sessions outside a controlled test.

## Dependency advisory

The latest recorded server CI install reported one high-severity npm dependency advisory. The affected package and remediation were not identified by that workflow output; run and review `npm audit` before release. Do not apply a force-upgrade without checking compatibility.
