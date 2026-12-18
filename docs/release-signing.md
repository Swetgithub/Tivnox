# Release signing and APK names

No keystore is in this repository. Do not create one in the tree and do not commit one.

## Signing inputs

`tivnox-display/app/build.gradle.kts` reads these names from Gradle properties or from the environment. Gradle properties win when both are set.

- `TIVNOX_RELEASE_STORE` absolute path to the keystore file
- `TIVNOX_RELEASE_STORE_PASSWORD`
- `TIVNOX_RELEASE_KEY_ALIAS`
- `TIVNOX_RELEASE_KEY_PASSWORD`

If `TIVNOX_RELEASE_STORE` is empty, Gradle does not create a signing config. The release APK stays unsigned.

## Server URL

Pass `-PTIVNOX_SERVER_URL=https://your-host` or set the same environment variable. Staging and production flavors both read that value into `BuildConfig.SERVER_URL`. Cleartext HTTP is blocked except the debug build, and then only when the host is a private LAN address.

## APK name

The build produces a universal APK, not a bundle:

- Release: `tivnox-display-<flavor>-<versionName>.apk`
- Debug: `tivnox-display-<flavor>-debug-<versionName>.apk`

Example: `tivnox-display-production-1.1.0.apk`.

## versionCode and versionName

- `applicationId` stays `com.tivnox.control`.
- Updates install over an older APK only when the new APK uses the **same applicationId**, the **same signing key**, and a **higher versionCode**.
- `versionName` is the human label (`1.1.0`). Raise `versionCode` on every APK you give to a TV, even if `versionName` stays the same.
- Current values: `versionCode` 2, `versionName` 1.1.0. The previous debug build was `versionCode` 1.

## Create the keystore yourself

On a machine that has `keytool`. Pick a path outside the repo, for example `D:\keys\tivnox-release.jks`.

```
keytool -genkeypair -v -keystore D:\keys\tivnox-release.jks -alias tivnox -keyalg RSA -keysize 2048 -validity 3650
```

Then set the four signing values and run, from `tivnox-display`:

```
.\gradlew.bat :app:assembleProductionRelease -PTIVNOX_SERVER_URL=https://your-host
```
