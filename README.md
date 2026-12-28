# G-Shock GeoSync

Android app for a Casio G-Shock GBX-100 that does the job of Casio's G-SHOCK MOVE. It keeps the watch's
sunrise/sunset location, tide graph and time zones in sync with the phone in the background, sets its alarms and other
settings, and shows tide, sun, moon and steps on the phone.

It connects to the watch only when it has something to do, or shares G-SHOCK MOVE's connection when that app is
running. The [design](docs/watch-app-design.md) covers the connection, settings, tide view, activity and pairing.

## How it decides

- **Sunrise/sunset:** the watch computes them from a latitude/longitude. The app writes your location when
  sunrise or sunset would change by 2 minutes or more (about 55 km east-west at 21°N). Short trips change
  nothing.
- **Station:** the watch always holds a tide station uploaded by this app instead of its built-in USER-1
  point. The station is named after the largest city nearby, weighted by distance, from a bundled offline
  list (GeoNames, cities of 15,000+ people), in upper-case ASCII: Gia Lam becomes `HANOI`, Đà Lạt becomes
  `DA LAT`. With no city within 50 km it is named by its coordinates, such as `39.0N 83.0E`. The watch holds 18
  characters; longer names are cut. Regenerate the list with [`tools/cities.py`](tools/cities.py).
- **Sunrise/sunset from the station:** the station carries your location, not the tide station's, so
  sunrise/sunset stays exact.
- **Tide:** the station carries the tide of the nearest station within 100 km in Casio's table. Farther
  inland, the tide is flat.
- **Station ids:** a station's id is derived from its contents (name, position, tide, time zone), above
  Casio's id range, so any change shows up as a new id and is uploaded again. An upload takes about 10 s.
- **Home time:** follows the phone's time zone, under the name of the city nearby. The app sends the zone of the city
  Casio lists for it. Where Casio's table disagrees with Android (Urumqi is UTC+8 to Casio and UTC+6 to Android), the watch follows the
  phone's clock.
- **World time:** a city picked in the app. Without one, Vietnam (`SAIGON`) outside UTC+7 and UTC in UTC+7.
- **Own names:** any home or world city can be given another name of up to 18 characters.
- **Daylight saving:** home time and the station carry Casio's daylight saving rule for the zone. Where Casio's rule
  disagrees with Android, they carry the phone's current offset, and are sent again when that changes.
- **City names on the watch:** the watch blanks the home and world names (shown as `???????`) whenever its time
  zones are written, so the app always writes both names back, and repairs blank ones it finds.

## When it checks

With Auto sync on, exact alarms wake the app at :00, :15, :30 and :45. With it off, nothing runs by itself. Checks never overlap: a quarter check is skipped while
another one is running or due, and a full check waits for the running one to finish.

- **Quarter check:** finds the phone. It reads the watch only when the place or time zone changed
  or the last sync failed.
- **Full check, every 15, 30 or 60 minutes as set in the app:** finds the phone, reads the watch, corrects what
  differs, sets the clock at least once a day and sends waiting changes. While it is installed, G-SHOCK MOVE can
  rewrite the watch at any time. On reconnect it rewrites the location and tide, as "no position" when it lacks
  background location permission.

A full check also runs 30 s after G-SHOCK MOVE connects the watch, after the time zone changes, and after a phone
restart or an app update. The delays let G-SHOCK MOVE finish its own changes first.

Each check uses the phone's latest location when it is less than 10 minutes old, else asks for one: Wi-Fi and cell
first, then GPS. Android may answer a background request with an older location; the log shows its age. A check
that finds no location still corrects the time zones and keeps the last city. A check that
fails on the watch is repeated after a minute, then at the next quarter.

## Requirements

- Android 13 or later.
- A Casio GBX-100, paired in this app or by G-SHOCK MOVE. See
  [Connecting without G-SHOCK MOVE](docs/connecting-without-gshock-move.md).
- The tide station and time zone tables are read from G-SHOCK MOVE's installed APK, found by file name, and
  private copies are kept on the phone, so a later Casio update or uninstall does not remove them. Open this app once
  before uninstalling G-SHOCK MOVE. For a new phone, export them to a file and import it there (Settings, Casio's
  tables). This repo does
  not include Casio's data.
- Tested on a GBX-100 only. Other models that use G-SHOCK MOVE may differ.

## Install

```
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

The release build is signed with the debug key, so it installs over a debug build and keeps its
permissions. Use `assembleDebug` only for the `DebugReceiver` test hooks.

Run the tests of the switching rules, settings, tide and step decoding, without a phone or watch, with `./gradlew testDebugUnitTest`.

`-PversionCode=<n> -PversionName=<name>` sets the version. Android rejects an update
signed with a different key, so uninstall the app before switching between a build signed elsewhere and a local one.

Open the app once after the first install, and allow location **all the time** and nearby devices.

For reliable background checks, set its battery usage to Unrestricted (Settings > Apps > G-Shock GeoSync).

Do not force-stop the app: Android then sends it nothing until it is opened again.

## Phone check and log

Settings, Phone check and log shows the last check, what the watch was last sent, the phone settings that can stop a
check (permissions, location, battery, internet, time zone) and the newest log lines. "Share log" saves the whole log
to Downloads and opens the share menu.

## Limits

- Only Casio's 60-component station table is used (Asia, Americas, Japan, Oceania). European stations use a
  different record format that is not implemented.
- Daylight saving, own city names, the watch settings, steps and pairing are untested on the watch.
- The phone's tide times are its own calculation, unverified against the watch.
- Interval timers, screen-off time, units, auto lap and target alerts cannot be set: their format is unknown.

## Protocol notes

The watch protocol was worked out from the official app and confirmed on a GBX-100. All frames go to the
Casio service `26eb000d-b012-49a8-b1f8-394fb2032b0f`; see
[`WatchProtocol.kt`](app/src/main/kotlin/com/thinh/gshockgeo/WatchProtocol.kt),
[`WatchSync.kt`](app/src/main/kotlin/com/thinh/gshockgeo/WatchSync.kt) and
[`TideTransfer.kt`](app/src/main/kotlin/com/thinh/gshockgeo/TideTransfer.kt).

- Location (`0x24`): latitude and longitude as big-endian doubles. The watch reads them back little-endian,
  and drops a lone `0x24` write: it applies only inside the official sequence `1D`, `1E`, `24`, `1F`, time.
- Time (`0x09`): written on its own, it erases the location.
- Time zones: `1D` holds the daylight saving state of home time and world time (bytes 3 and 4; 2 is automatic, 3 is
  automatic and on now) and their city ids (bytes 5-6 and 7-8). `1E` holds a city's
  offset, daylight saving amount (both in quarter hours) and Casio's daylight saving rule number. The station
  record carries the same three values at bytes 35-37.
- Tide settings (`0x2E 02`): `04` selects an uploaded station, followed by the station id at bytes 5-6. `01`
  is the built-in USER-1 point.
- Tide station upload: a 1009-byte record sent through the Convoy characteristic (`26eb0024`) inside a
  data-request transaction (`26eb0023`, category `0x23`).

## Logs

Every check writes one line with its trigger, verdict and the location's source, accuracy and age, also when nothing
changed. The log also records:

- app starts, with how Android ended the previous run
- phone restarts, time zone changes, watch connects and disconnects
- late alarms and periods without checks
- location sources that are off or gave no answer
- the phone's settings at every full check
- the watch's contents before and after each correction

It is a file that survives reboots and keeps more than 30 days, on release builds too. It holds your coordinates.
Share it from the app, or read it over adb:

```
adb shell cat /sdcard/Android/data/com.thinh.gshockgeo/files/sync.log
```

## Debug hooks

Debug builds include an adb-only receiver (requires the `DUMP` permission that `adb shell` holds):

```
adb shell am broadcast -n com.thinh.gshockgeo/.DebugReceiver --es cmd sync
adb shell am broadcast -n com.thinh.gshockgeo/.DebugReceiver --es cmd quarter
adb shell am broadcast -n com.thinh.gshockgeo/.DebugReceiver --es cmd raw --es hex "'2e 02'"
adb shell am broadcast -n com.thinh.gshockgeo/.DebugReceiver --es cmd city --ed lat 13.75 --ed lon 100.50
adb shell am broadcast -n com.thinh.gshockgeo/.DebugReceiver --es cmd custom --es name TEST --ed lat 21.0 --ed lon 105.9 --ei port 2503
```

To test travel without travelling, fake the phone's location:

```
adb shell appops set com.android.shell android:mock_location allow
adb shell cmd location providers add-test-provider fused
adb shell cmd location providers set-test-provider-enabled fused true
adb shell cmd location providers set-test-provider-location fused --location 16.0544,108.2022
adb shell cmd location providers remove-test-provider fused
```

City names: [GeoNames](https://www.geonames.org/), CC BY 4.0. Fonts: Oxanium and Barlow, under the
[SIL Open Font License](docs/licenses).

Not affiliated with Casio. G-SHOCK and G-SHOCK MOVE are trademarks of Casio Computer Co., Ltd.
