# Install Tivnox on a TV

This is for a person who is not a technician. Real-TV behaviour is not verified. Follow the steps in order.

You need: the TV, the Tivnox APK file, a pendrive **or** the Downloader app, and the Console on a phone or computer.

Use `tivnox-display-production-<version>.apk` in the parlor. Use the staging file only when you were told to.

## 1. Put the APK on the TV

**Pendrive**

1. Copy the APK onto a pendrive.
2. Plug the pendrive into the TV.
3. Open the TV file manager and open the APK.

**Downloader app**

1. Install Downloader from the TV store if it is not already there.
2. Open Downloader and type the address you were given for the APK.
3. Download the file and open it.

## 2. Allow the install

If the TV says it cannot install unknown apps:

1. Open Settings.
2. Open Security or Apps (the name varies).
3. Turn on **Unknown sources** or **Install unknown apps** for the file manager or Downloader.

Then open the APK again and choose Install.

## 3. Allow display over other apps

Tivnox must cover the picture when a station is locked. An unpaired device does not show that black overlay. The first screen is Setup Check.

1. Open Settings.
2. Open Apps.
3. Open Special app access, or the similar item on your TV.
4. Open **Display over other apps**.
5. Turn it on for Tivnox.

If that screen is missing, a helper can run this once, with the TV in developer mode:

`adb shell appops set com.tivnox.control SYSTEM_ALERT_WINDOW allow`

## 4. Open the app once

Open Tivnox from the TV app list. Android will not start the app after a power cut until it has been opened once.

## 5. Run Setup Check

The first screen is **Setup check**. The same screen shows Tivnox, the version, the server URL, the state, and a diagnostics panel. Each line has a tick or a cross.

- A tick means that item is ready.
- A cross shows one instruction. If the TV has no such settings screen, the line also shows a one-time `adb` command for a helper.

While the device is unpaired, the 6-digit code appears on this screen when the server answers. Fix every cross, then choose **Check again**. When every line has a tick, choose **Continue**.

## 6. Pair with the 6-digit code

1. The TV shows a 6-digit code.
2. In the Console, choose **Add station**.
3. Type the code and a station name.
4. Wait until the Console shows the station as **Online**.

## 7. Power-cycle the TV

1. Turn the TV off at the wall or with a full power off, not only the remote sleep button if the TV has one.
2. Turn the TV on.
3. Wait. Tivnox should start by itself. You should not need to open it by hand.
4. In the Console, confirm the station is **Online** again.

If the app does not come back, open Tivnox once, run Setup Check again, and confirm the boot and battery lines have ticks. Real-TV boot is not verified on every model.
