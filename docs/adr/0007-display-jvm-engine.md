# ADR 0007 — Display session engine in a JVM module

Section 13.3 says `SessionEngine` and `ClockSync` are pure Kotlin. The Android app cannot be unit-tested on this machine without a device. Those types, the deadline math, and the protocol envelope live in `tivnox-display/engine`, a Kotlin/JVM Gradle module. The Android app (not built in the same commit if the SDK compile is still open) depends on that module. Hardware overlays, audio, and kiosk mode stay behind interfaces in the app module.

Kotlin 2.5.0 and kotlinx-serialization 1.13.0 are the latest stable releases checked on Maven Central on 2026-12-12. They are the libraries named in Section 5.3.

The Android module uses Android Gradle Plugin 8.13.2 because the display wrapper is Gradle 8.14.2 (copied from the server) and that plugin is the newest 8.x release that matches it. compileSdk is 36, which is installed at `platforms/android-36` with build-tools 36.0.0. OkHttp 5.5.1 requires compileSdk 37, and plugin 8.13.2 refuses that. The app therefore uses OkHttp 4.12.0, the last 4.x release. No Android SDK component is downloaded by this build.
