# Troubleshooting

Settings, Phone check and log shows the last check, the phone settings that can stop one, and the newest log lines.

## Checks do not run

- **The app was force-stopped.** Android sends it nothing until it is opened again.
- **Battery usage is restricted.** Set it to Unrestricted.
- **Auto sync is off.**

## The city is wrong

- **Location is allowed only while the app is in use, or approximate only.** Allow it all the time, with precise
  location.
- **The location is old.** Android may answer a background request with an old one. The log shows its age.

## The watch is not corrected

- **The watch was not found.** Bring it near the phone and press any of its buttons, or wait: it shows itself every
  five minutes, and the app then connects by itself. In airplane mode it does not show itself.
- **G-SHOCK MOVE rewrote it.** The log shows what the watch held before each correction.

## The log

The log keeps more than 30 days and survives restarts. "Share log" saves it to Downloads, or read it over adb:

```
adb shell cat /sdcard/Android/data/com.thinh.gshockgeo/files/sync.log
```

> [!WARNING]
> The log holds your coordinates.
