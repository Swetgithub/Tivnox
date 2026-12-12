# Phase 5 report

Date: 2026-12-12. Branch `feature/remaining`. No device was used.

## Built

`tivnox-display/engine` is a Kotlin/JVM module (ADR 0007) with `SessionEngine`, `ClockSync`, deadline math, and protocol models. `tivnox-display/app` is classic Views, package `com.tivnox.control`, minSdk 28, compileSdk 36. Libraries: OkHttp 4.12.0, kotlinx-serialization 1.13.0, kotlinx-coroutines 1.11.0. AGP 8.13.2 on the existing Gradle 8.14.2 wrapper. SDK already installed at `C:\Users\Admin\AppData\Local\Android\Sdk`. No SDK component was downloaded. OkHttp 5.5.1 was not used because it requires compileSdk 37, which AGP 8.13.2 rejects.

The app has pairing poll, Keystore token storage behind `TokenStore`, a WebSocket client (heartbeat, backoff with jitter, ack, idempotent command ids), `FileStateStore` for deadlines, boot lock when the clock moves backwards, the screen strings from spec 13.2, `BootReceiver`, a foreground service, and the manifest from spec 13.6 including the 320×180 banner. Overlay, audio, and kiosk sit behind interfaces.

## Tests and builds

`.\gradlew.bat :engine:test` on 2026-12-12: `SessionEngineTest` 15 passed, `ProtocolContractTest` 1 passed, 0 failed. A later assemble reused that result (`:engine:test UP-TO-DATE`).

`.\gradlew.bat :app:assembleDebug` succeeded. `app-debug.apk` is 6068875 bytes.

`.\gradlew.bat :app:assembleRelease` succeeded with minify and shrink. `app-release-unsigned.apk` is 505653 bytes. No keystore exists. Signing uses `TIVNOX_RELEASE_STORE`, `TIVNOX_RELEASE_STORE_PASSWORD`, `TIVNOX_RELEASE_KEY_ALIAS`, and `TIVNOX_RELEASE_KEY_PASSWORD` when set.

## Not verified

Pairing against a live server from the APK, overlay on HDMI, mute read-back, boot receiver on Android 12+, Device Owner, and every row in `docs/tv-compatibility.md`. `DeviceConnection` still defaults to `https://localhost`. `DeviceOwnerKiosk.enterLockTask` cannot run from the service. Instrumented tests were not run.
