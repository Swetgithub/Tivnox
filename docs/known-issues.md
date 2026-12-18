# Known issues

## `failed_to_start_in_app_update_flow`

This message is not produced by Tivnox.

A search of the Console, Display, and server found no `in_app_update`, `AppUpdateManager`, Play Core, or in-app update prompt. The Display app has no Play update library. The Console PWA uses a service worker for installability (`vite-plugin-pwa`, `registerType: "autoUpdate"`). That worker does not emit `failed_to_start_in_app_update_flow`.

The string matches Google Play In-App Updates on the device, or another installed app. It is not a Tivnox Console or Display error.

Real-device behaviour is not verified.
