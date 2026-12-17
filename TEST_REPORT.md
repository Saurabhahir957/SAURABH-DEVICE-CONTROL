# Test report (17 Dec 2026)

## Automated checks

- Latest completed server and web CI passed on code-bearing commit `b0bab1388d9c0de74c09c9b7b4aef18c9a71fac0` (run [50057069222](https://github.com/Saurabhahir957/SAURABH-DEVICE-CONTROL/actions/runs/50057069222)). The server suite had 22 passing Node tests on commit `53a66997b3bd43d307a79481639f9f19f7e30df2`; subsequent commits through `b0bab13` changed documentation only.
- Web: Vite production build passed in the same CI run.
- Android: Parent and Child debug APK builds passed on code-bearing commit `b0bab1388d9c0de74c09c9b7b4aef18c9a71fac0` (run [50057069241](https://github.com/Saurabhahir957/SAURABH-DEVICE-CONTROL/actions/runs/50057069241)). The release-publication step was skipped on the feature branch; no release was published.
- Server/web CI also passed on documentation-only commit `8d03bee31a592310369456099d11e86f37737518` (run [50059198560](https://github.com/Saurabhahir957/SAURABH-DEVICE-CONTROL/actions/runs/50059198560)). Its Android build was still running at last check. The later PR update only changed this report; it did not change application code.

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
