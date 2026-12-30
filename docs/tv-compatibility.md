# TV compatibility

Every real-device cell is **UNVERIFIED**. No tablet, TV launcher, HDMI source, or PS5 was used to produce this file. Gate G0 in spec 13.9 is not decided. JVM tests and the APK build do not verify a TV.

Tablet row: unverified until one run. TV rows: unverified.

| Question | Tablet | TV launcher | TV + laptop HDMI | TV + PS5 |
|---|---|---|---|---|
| First launch shows Setup Check, never a blank black screen? | UNVERIFIED until one run | UNVERIFIED | UNVERIFIED | UNVERIFIED |
| Overlay covers HDMI video? | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED |
| Sound actually muted? | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED |
| Which remote keys reach the app? Does Home escape? | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED |
| Lock overlay receives Back for local release? | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED |
| 10 s lock timer works from background? | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED |
| Boot-to-lock seconds | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED |
| App starts after power-cycle without opening it by hand | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED |
| Foreground service starts from boot on Android 12+ | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED |
| Device Owner and Lock Task | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED |
| Hardware Source/Input or Power bypass | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED |
| RELEASED shows a normal TV picture and sound | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED |

If overlay does not cover HDMI video, or mute does not silence the HDMI path, stop Display work for that model and report it. Do not add a workaround in code.
