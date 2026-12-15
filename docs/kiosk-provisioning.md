# Kiosk provisioning

Unverified. `DeviceOwnerKiosk` calls `DevicePolicyManager.isDeviceOwnerApp` and `Activity.startLockTask`. The service cannot enter Lock Task because it is not an Activity, so `enterLockTask` returns false today. Do not treat this as working on any TV until `docs/tv-compatibility.md` is filled in.

## What you do on a fresh device with no accounts

1. Factory reset the device. Do not add a Google account.
2. Install `com.tivnox.control` (debug APK until you have created a release keystore).
3. From a computer with the device in USB debugging:

```
adb shell dpm set-device-owner com.tivnox.control/.kiosk.TivnoxDeviceAdmin
```

The receiver is `TivnoxDeviceAdmin`. Whether a given TV accepts Device Owner is PENDING. Lock Task from `DisplayService` still returns false because the service is not an Activity.

4. Overlay permission, if the Settings screen exists:

```
adb shell appops set com.tivnox.control SYSTEM_ALERT_WINDOW allow
```

5. Reboot. Time how long the PS5 or HDMI picture is visible before the lock screen. Write the seconds in `docs/tv-compatibility.md`.

Hardware Source, Input, and Power keys are handled by the TV firmware. No app can block them. If Lock Task is not device-owner, Home can leave the app. Stop and report that model. Do not add a workaround.
