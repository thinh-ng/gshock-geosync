# Install

## Release to the phone

The owner starts a release in [`thinh-ng/pipelines`](https://github.com/thinh-ng/pipelines) (private). Obtainium on
the phone then offers it as an update. A push releases nothing.

## Local build

```
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

> [!CAUTION]
> A local build has another signature than a pipeline build. Android refuses to install one over the other, and
> uninstalling deletes the app's saved tables and step history. [Export the tables](casio-tables.md) first.

`assembleDebug` adds the test hooks in
[`DebugReceiver`](../../app/src/debug/kotlin/com/thinh/gshockgeo/DebugReceiver.kt). It has the same signature as a
local release build.

## First start

1. Open the app. Android starts background checks only after that.
2. Allow location **all the time** and nearby devices.
3. Set the app's battery usage to **Unrestricted** (Settings > Apps > G-Shock GeoSync).
4. Open Settings, Phone check and log. Every permission shows as allowed.

## Tests

```
./gradlew testDebugUnitTest
```

They need no phone or watch. Kotlin files are formatted with `ktlint -F`, which reads
[`.editorconfig`](../../.editorconfig).
