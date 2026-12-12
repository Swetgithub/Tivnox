# Release signing

No keystore is in this repository. Do not commit one. The release build is minified and stays unsigned until these four values are set in the environment (or you pass them as Gradle properties of the same names is not wired; use the environment):

- `TIVNOX_RELEASE_STORE` absolute path to the keystore file
- `TIVNOX_RELEASE_STORE_PASSWORD`
- `TIVNOX_RELEASE_KEY_ALIAS`
- `TIVNOX_RELEASE_KEY_PASSWORD`

`tivnox-display/app/build.gradle.kts` reads only those variables. If `TIVNOX_RELEASE_STORE` is empty, Gradle does not create a signing config.

## Create the keystore yourself

On a machine that has `keytool` (it ships with the JDK). Pick a path outside the repo, for example `D:\keys\tivnox-release.jks`.

```
keytool -genkeypair -v -keystore D:\keys\tivnox-release.jks -alias tivnox -keyalg RSA -keysize 2048 -validity 3650
```

Then set the four variables and run, from `tivnox-display`:

```
.\gradlew.bat :app:assembleRelease
```

The signed file is `app/build/outputs/apk/release/app-release.apk`. Without the variables the file is `app-release-unsigned.apk`. This machine produced the unsigned file on 2026-12-12 (505653 bytes). A signed APK was not built.
