# Display first run

Trace of a fresh install on an unpaired device, from the source on `feature/remaining` before the first-run fixes. Real-device rendering is not verified. Needs one run on the tablet.

Git status at the start of this pass was clean. `AndroidManifest.xml` already lists the Section 13.6 permissions. That edit is committed.

## What decides the screen

Two places draw:

1. `MainActivity` draws the activity window: Setup Check while `setup_done` is false, otherwise `activity_main.xml`.
2. `DisplayService.render` asks `WindowOverlayController` to add a full-screen `TYPE_APPLICATION_OVERLAY` window. That overlay sits above the activity.

The overlay decision today is only `overlay.canDraw()` and the engine state. Pairing is not part of the decision. `SessionEngine` starts `LOCKED`. `LOCKED` calls `overlay.show`.

## Fresh install, unpaired

| Step | File and line | What must be visible | What could make it black |
|---|---|---|---|
| 1. Tap the launcher icon | `AndroidManifest.xml` 22–30. Theme `Theme.Tivnox` in `themes.xml` 3–7. No `values-night`, no `v31` folder. | The activity window. | `windowBackground` is `#000000`. Until `setContentView`, the window is a black rectangle. |
| 2. `MainActivity.onCreate` | `MainActivity.kt` 35–43 | Setup Check, or the pairing layout. | `startForegroundService` runs before any `setContentView`. If that call throws, `onCreate` never draws. The activity does not call `finish()`. |
| 3. Service starts | `DisplayService.kt` 65–67 | A foreground notification. The activity must stay visible. | `startForeground(1, notification())` is the call that crashed earlier with `SecurityException: startForeground requires android.permission.FOREGROUND_SERVICE`. Current source, the merged stagingDebug manifest, and the APK built 2026-12-29 all contain `FOREGROUND_SERVICE`. |
| 4. Engine default | `SessionEngine.kt` 25. No `session.txt` on a fresh install, so `FileStateStore.load` returns null (`FileStateStore.kt` 10–12). | Unpaired: setup or pairing. Section 22: a new or unpaired device is not locked, no overlay. | Default state is `LOCKED`. |
| 5. First tick | `DisplayService.kt` 51–60 and 141–187 | Same as step 4. | `render(LOCKED)` calls `overlay.show` whenever `Settings.canDrawOverlays` is true. There is no paired check. |
| 6. Overlay window | `WindowOverlayController.kt` 26–58 and 66–84 | Nothing, while unpaired. | The overlay is `MATCH_PARENT`, `PixelFormat.OPAQUE`, background `Color.BLACK`. It covers `MainActivity`. |
| 7. Setup Check | `MainActivity.kt` 55–98. `SetupCheck.kt` 23–37 | White title and check lines on a dark background. One instruction per failed check. | Background is `0xFF000000`. `serverReachable()` is a blocking HTTP call on the main thread. The install guide grants overlay before the first open, so step 6 can cover this screen. |
| 8. After Continue | `MainActivity.kt` 90–92 and `activity_main.xml` 1–21 | The 6-digit code, large, with the pairing instruction. | Layout background `#000000`. The code `TextView` has no `textColor` and starts empty. Status colour is `#33FFFFFF`. Until the server returns a code, the activity can look black. |
| 9. Pairing request | `DeviceConnection.kt` 86–105 | The code, once the server answers. | `pair()` has no try/catch. A network exception can kill the coroutine. The first screen must not wait for this call. `onUi` reports `DeviceState.LOCKED` while the code is showing, which keeps the overlay path in step 5. |
| 10. Claim | `DeviceConnection.kt` 118–127. `KeystoreTokenStore.write`. `SessionEngine.markNewlyPaired` | Online, `RELEASED`, no overlay. | After claim the engine is `RELEASED` and `render` hides the overlay. That path is after pairing. |

## Overlay permission on this path

`docs/tv-install.md` tells the installer to allow **Display over other apps** before opening the app. A fresh device can therefore already have overlay permission when `DisplayService` first ticks. `canDrawOverlays` is then true, the engine is `LOCKED`, and the black overlay covers Setup Check.

If overlay permission is still denied, `render` returns at `DisplayService.kt` 143–145 and does not add the overlay. The activity is then the only surface. That surface uses a pure black window, and the pairing layout can be empty until the server answers.

## Hypotheses, from source

| Id | Result | Evidence |
|---|---|---|
| H1 | Confirmed, when overlay permission is granted | `SessionEngine` default `LOCKED`. `DisplayService.render` shows the overlay for `LOCKED` with no paired check. Overlay is opaque black and full screen. Install steps grant the permission before first open. Section 22 requires no overlay while unpaired. |
| H2 | Confirmed as a second black path | Theme and both layouts use `#000000`. Pairing code has no colour and starts empty. Status is `#33FFFFFF`. Setup padding is 48 px. targetSdk 36, and insets are not applied. No night or v31 theme. No TV-only theme. No fixed TV pixel layout sizes. No `configChanges`. |
| H3 | Ruled out as a silent `finish()`. Confirmed as a start-order risk | `MainActivity` never calls `finish()`. `startForegroundService` runs before `setContentView`. Setup Check calls `serverReachable()` on the main thread. Pairing itself is asynchronous and does not block `onCreate`. |
| H4 | Current tree declares the permissions. The earlier crash matches an APK that did not | Merged `stagingDebug` manifest and the 2026-12-29 APK both contain `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_SPECIAL_USE`. Service type is `specialUse` with `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`. No flavor manifest removes permissions. Debug overlay only sets cleartext. `startForeground` is the two-argument call. Official Android 14 docs: if the type is omitted at runtime, the type defaults to the manifest; a missing type throws `MissingForegroundServiceTypeException`. The reported crash text names `FOREGROUND_SERVICE`, which matches a stale APK or an older install, and does not match the current merged manifest. `POST_NOTIFICATIONS` is declared and checked, and is not requested at runtime. Notification channel is created inside `notification()` before `startForeground`. Boot receiver catches `RuntimeException` and falls back to `startService`. |
| H5 | Ruled out for stagingDebug | `stagingDebug` is not minified. Release minify keeps `MainActivity`, `DisplayService`, and `BootReceiver`. |

Needs one run on the tablet. This file does not claim that any screen rendered on a device.
