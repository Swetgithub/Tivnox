# TV test checklist

Nothing in this file has been run. Fill the result column on the device. Do not treat a green JVM test as a TV result.

Release APK on this machine is unsigned (`app-release-unsigned.apk`). Install the debug APK for these steps: `tivnox-display/app/build/outputs/apk/debug/app-debug.apk`. Package `com.tivnox.control`. The app blocks cleartext, so the server URL in `DeviceConnection` must be https before a networked test. On 2026-12-12 that default is `https://localhost`.

## Tablet

1. Install the debug APK. Confirm it appears in the normal launcher (not only leanback).
2. Open it. Confirm a 6-digit code and the line "Enter this code in Tivnox Console", plus an expiry timestamp.
3. In the Console, add a station with that code. Confirm the code leaves the screen and the station is no longer "No device connected".
4. Deny overlay permission, start a session, and confirm the server receives `permission_missing`. Then grant overlay (Settings, or `adb shell appops set com.tivnox.control SYSTEM_ALERT_WINDOW allow`).
5. Start 1 paid minute and 1 extra minute. Confirm "Game starting" and 3, 2, 1, then no overlay and sound on.
6. At paid end, confirm the extra-time sentence, then that it hides. At lock, confirm "Time is over" then a black screen with sound muted. Read the mute state back in the app log if you can.
7. Turn on airplane mode during RUNNING. Confirm the screen still locks at the original `lock_at`.
8. Reboot during RUNNING. Confirm the session continues from the saved deadlines. Reboot with no session. Confirm LOCKED.

## TV launcher

1. Sideload the same APK. Confirm the leanback banner is the 320×180 Tivnox image.
2. Repeat the pairing and start steps. Record whether the overlay permission screen exists. If it does not, use the appops command above.
3. Press Home, Back, and every remote key. Write which keys the app receives and whether Home leaves the app.
4. Reboot the TV. Record seconds from picture-on to the black lock screen. Android 12+ may block the boot receiver from starting the foreground service. Record the actual behaviour.

## TV with a laptop on HDMI

1. Play a full-screen video from the laptop.
2. Lock the station. Record whether the black overlay covers the HDMI picture or only an Android layer.
3. Mute. Record whether the HDMI audio actually goes silent. If it does not, stop and tell the owner. Do not invent a workaround (spec 13.9 gate G0).

## TV with a PS5

1. Only after the laptop HDMI row shows the overlay covers video and mute works.
2. Start a game. Lock. Record overlay, mute, and whether Source/Input or Power still bypass the app. Those hardware keys cannot be blocked by software.
3. Power-cycle the TV during a session. Record the boot window where the PS5 picture is visible before the app locks.

## Result table (spec 13.9)

| Question | Tablet | TV launcher | TV + laptop HDMI | TV + PS5 |
|---|---|---|---|---|
| Overlay covers HDMI video? | | | | |
| Sound actually muted? | | | | |
| Which remote keys reach the app? Does Home escape? | | | | |
| 10 s lock timer works from background? | | | | |
| Boot-to-lock seconds | | | | |
| permission_missing sent when overlay is denied | | | | |
| Airplane mode still locks on time | | | | |
