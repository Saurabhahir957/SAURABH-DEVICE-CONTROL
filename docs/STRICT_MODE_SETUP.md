# SDC strict mode – setup guide

Strict mode turns SDC Child Guardian into an enforced parental-control app on the child's phone.
Everything is visible to the child: a persistent "SDC Child Guardian is active" notification is shown
the whole time, and the child app lists every rule and everything shared with the parent.

## What strict mode does

| Area | What the parent gets |
|---|---|
| App blocking | Choose apps from the child's installed-app list; blocked apps show a full-screen block notice (and are suspended by Android when SDC is device owner). |
| Daily limit | Total screen-time limit per day. When reached, apps are paused. Child can request +15/30/60 min; parent approves or declines. |
| Bedtime | Daily window (can cross midnight) when apps are paused. |
| Activity | Per-app minutes for today and daily totals for the last 7 days. |
| Installed apps | Launchable apps on the phone, refreshed every 6 hours. |
| Location | Last known location (can be switched off by the parent). |
| Remote actions | Lock now, ring at full volume for 30 s, refresh report. |
| Tamper alerts | Parent is notified when usage access, app blocking, device admin, notifications or location is switched off, or when the child tries to unlink. |
| Lock-in | While strict mode is on, the child can't unlink, sign out or delete the account. With device owner, the child also can't uninstall SDC, factory reset, boot to safe mode, add users, change the clock, sideload apps or force-stop apps. |

Calls, the dialer, emergency services and Settings are never blocked.

SDC never reads messages, keystrokes, screen contents or photos, and never uses the camera or
microphone. That is deliberate: Google Play only allows monitoring apps that are visible, marked
with `isMonitoringTool`, and limited to parental or enterprise use.

## 1. Apply the database migration
Run `supabase/migrations/20261216120000_strict_guardian_controls.sql` in the Supabase SQL editor
(or `supabase db push`). Then redeploy the API on Render.

## 2. Child phone – normal setup (no computer)
1. Install **SDC Child Guardian**, sign in with the child's account, accept the parent's QR invite, then tap **Register this phone**.
2. In **Parent rules → Setup checklist**, turn on: Usage access, Display over other apps, Notifications, Location (choose "Allow all the time"), Device admin.
3. On the parent phone, open the child → **Strict controls**, switch **Strict mode** on, set rules, **Save rules**. The child phone applies them within about a minute.

Without device owner the child can still uninstall the app from Settings; the parent is alerted when device admin is removed and the phone stops reporting.

## 3. Child phone – full lock-down (device owner, recommended)
Device owner needs a phone with **no Google or other accounts** on it, so do this right after a factory reset, before adding accounts.

1. Factory reset the phone, skip adding a Google account during setup.
2. Enable Developer options → USB debugging, connect to a computer with `adb`.
3. Install the child APK: `adb install SDC-Child-debug.apk`
4. Run:
   ```
   adb shell dpm set-device-owner com.saurabh.sdc.child/com.saurabh.sdc.GuardianAdminReceiver
   ```
5. Add the Google account, then do the normal setup above. The checklist shows **Device owner: On**.

To remove device owner later, the parent turns strict mode off, then the child app shows **Release device owner control**.
