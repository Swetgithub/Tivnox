# Display first run

Trace of a fresh install on an unpaired device. Real-device rendering is not verified. Needs one run on the tablet.

Git status at the start of this pass was clean. The Section 13.6 permissions were already committed.

## What decides the screen

1. `MainActivity.onCreate` calls `setContentView` immediately (`MainActivity.kt` 41–50). The activity always draws the name, version, flavor, server URL, and state.
2. `DisplayService.render` (`DisplayService.kt` 199–228) asks `OverlayDecision.mayShow`. The overlay is drawn only when the device is paired, overlay permission is granted, and the engine state requires it.

An unpaired device is `UNPAIRED` on screen. The engine default remains `LOCKED` (`SessionEngine.kt` 25). The overlay stays off until a token exists.

## Fresh install, unpaired

| Step | File and line | What must be visible | What could make it black |
|---|---|---|---|
| 1. Tap the launcher | `AndroidManifest.xml` 23–31. Theme `themes.xml`. Window colour `#1B2838`. | A dark blue window, not a pure black one. | A missing `setContentView` would leave only the window colour. The activity now sets content first. |
| 2. First frame | `MainActivity.kt` 41–50 and `activity_main.xml` | Tivnox, version, flavor, server URL, state, Setup Check, diagnostics. | targetSdk 36 draws edge to edge. Insets are applied in `MainActivity.kt` 70–97. |
| 3. Service start | `MainActivity.kt` 110–125. `DisplayService.kt` 75–112 | The same activity screen. A start failure shows the error text. | `startForeground` is in try/catch. Channel is created first. API 34+ passes `FOREGROUND_SERVICE_TYPE_SPECIAL_USE`. |
| 4. Engine default | `SessionEngine.kt` 25. Fresh install has no `session.txt`. | Setup Check. State line `UNPAIRED`. | Engine default is still `LOCKED`. Overlay is refused because the device is unpaired. |
| 5. Overlay decision | `OverlayDecision.kt`. `DisplayService.kt` 212–215 | No black overlay. | Before this fix, `LOCKED` plus overlay permission covered the activity with an opaque black window. |
| 6. Setup Check | `MainActivity.kt` 137–148 and 175–214. `SetupCheck.kt` 27–41 | Six checks, one instruction per failure, and the pairing code when the server returns one. | Server reachability is checked off the main thread (`MainActivity.kt` 268–277). |
| 7. Pairing | `DeviceConnection.kt` 108–160 | Large 6-digit code and the Console instruction. | Pairing errors are caught and retried. The code is not written to the log. |
| 8. Claim | `DeviceConnection.kt` 145–154. `KeystoreTokenStore.write`. `markNewlyPaired` | State `RELEASED`. No overlay. | Token is stored encrypted. |

## Hypotheses

| Id | Result | Evidence |
|---|---|---|
| H1 | Confirmed on the old path, when overlay permission was already granted | Old `DisplayService.render` showed the black overlay for `LOCKED` with no paired check. Install steps grant overlay before first open. Fixed by `OverlayDecision`. |
| H2 | Confirmed as a second black path | Old theme and layouts were `#000000`. Pairing code had no colour and started empty. Status was `#33FFFFFF`. Insets were not applied. Fixed: `#1B2838`, light text, insets, dp/sp. |
| H3 | Ruled out as a silent `finish()`. Confirmed as a start-order risk | `MainActivity` never called `finish()`. Service start ran before `setContentView`. Setup Check blocked the main thread on the server. Both are fixed. |
| H4 | Current APK declares the permissions. The earlier crash matches an install that did not | Merged stagingDebug manifest and the built APK contain `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_SPECIAL_USE`. No flavor manifest removes them. Official Android 14 docs: a missing runtime type defaults to the manifest type. The crash text named `FOREGROUND_SERVICE`, which the current APK contains. `POST_NOTIFICATIONS` is now requested at runtime and denial does not stop the screen. |
| H5 | Ruled out for stagingDebug | stagingDebug is not minified. |

## End-to-end path

| Step | Where |
|---|---|
| Install and first open | `MainActivity.kt` 41–50 |
| Setup Check | `SetupCheck.kt` 27–41, `MainActivity.kt` 175–214 |
| Overlay permission guidance | `SetupCheck.kt` 37, settings text plus the adb fallback |
| 6-digit code | `DeviceConnection.kt` 128–136, `MainActivity.kt` 140–144 |
| Claim and encrypted token | `DeviceConnection.kt` 145–148, `KeystoreTokenStore.kt` 29–33 |
| Online as RELEASED | `SessionEngine.markNewlyPaired` 72–76, `DisplayService.render` RELEASED branch |
| Start, 3-2-1, RUNNING | `SessionEngine.tick` 133–154, `countdownLabel` 156–164, overlay hidden for RUNNING |
| Warning at paid end | `DisplayService` GRACE branch, 10 s |
| Time over then LOCKED | `SessionEngine.tick` EXPIRED then LOCKED |
| Lock now, release | `SessionEngine.apply` LOCK_NOW and RELEASE |
| Kill and restart | `FileStateStore`, `SessionEngine.boot` |
| Reboot | `BootReceiver.kt`, Section 22 boot table in `SessionEngine.boot` |
| Offline local release | `LocalRelease.kt`, Back ×5 in `DisplayService.onLockBack` |
| State visible to the Console | `DeviceConnection.reportState` on local state change |

Needs one run on the tablet. This file does not claim that any screen rendered on a device.
