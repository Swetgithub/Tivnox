# Tablet test checklist

Needs one run on the tablet. Do not treat this file as a passed device test.

## Before you start

1. Start the Tivnox server so the tablet can reach it. The staging debug build uses `TIVNOX_SERVER_URL`, or `https://localhost` when that value is empty. A tablet cannot use the PC `localhost`. Set `TIVNOX_SERVER_URL` to the PC LAN address before the Android Studio run, for example `http://192.168.1.10:8080` on the debug build.
2. Open `tivnox-display` in Android Studio.
3. Select the `stagingDebug` build variant.
4. Connect the tablet. Press Run.

## What must be visible

| Step | Must be visible |
|---|---|
| First open | The word Tivnox, version, flavor `staging`, server URL, and state `UNPAIRED`. The window is dark blue, not a blank black screen. |
| Setup Check | Six lines: server, paired, overlay, boot, notifications, battery. Each failed line has one instruction and an adb fallback. |
| Notification prompt | On Android 13 or newer, Android asks for notifications. Deny it once. The screen stays visible. |
| Pairing | A large 6-digit code and `Enter this code in Tivnox Console`. |
| After claim | State `RELEASED`. No black overlay. Diagnostics still on screen until you leave Setup Check with Continue, after every check has a tick. |
| Diagnostics | Model, Android version, API level, flavor, version, server URL, permission states, service state, engine state, last 20 log lines, last error. |
| Last crash | If the previous run crashed, the next launch shows `Last crash` and the stack trace. |

Session start, lock, release, reboot, and local release still need this same tablet run. Overlay, mute, and boot stay unverified until then.

## If something is wrong

Send all three:

1. A screenshot of the tablet.
2. The full text of the diagnostics panel.
3. Logcat filtered by package `com.tivnox.control` and by tag `TivnoxDisplay`.
