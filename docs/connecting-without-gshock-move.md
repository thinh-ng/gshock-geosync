# Connecting without G-SHOCK MOVE

GeoSync can connect to a GBX-100 without Casio's G-SHOCK MOVE app. It does not do so: it shares the connection
G-SHOCK MOVE keeps open. Replacing G-SHOCK MOVE is possible but not planned.

## How the connection works

The watch advertises over Bluetooth while it is disconnected. An app scans until it hears the watch, then connects to
the device in the scan result. The existing pairing is enough: the watch does not have to be unpaired from G-SHOCK
MOVE, and reading it needs no key or password.

The scan is required. The watch advertises with a random address type, while Android's pairing record lists it as
public. Connecting to the paired device directly uses the public type and times out, with or without auto-connect.

The scan can filter on the paired address, the name `CASIO GBX-100` or the service
`00001804-0000-1000-8000-00805f9b34fb`. It needs the `BLUETOOTH_SCAN` permission, which GeoSync does not request.

## Test result

G-SHOCK MOVE was force-stopped on a Samsung SM-A556E with Android 17, and a debug build scanned for the watch:

```
Step                                        Result
------------------------------------------  -----------------
Scan hears the watch                        0.4 s
Connect to the scan result                  0.7 s
Read city name, time zones and location     correct values
Start G-SHOCK MOVE again                    it reconnected
```

The test ran once, seconds after the watch lost its previous connection. It did not cover:

- reconnecting after hours apart, when the watch may advertise less often or stop
- keeping the connection open all day, and its battery use on the watch and phone
- writing to the watch over GeoSync's own connection
- pairing a watch that G-SHOCK MOVE never set up

## What a replacement would need

- **Reconnecting:** scan in the background and connect whenever the watch comes back in range.
- **Home time:** GeoSync already corrects it, but G-SHOCK MOVE normally changes it first.
- **Casio's tables:** the tide stations and time zones come from the installed G-SHOCK MOVE app. GeoSync keeps a
  private copy, but a new phone would have none.
- **Lost features:** phone notifications on the watch, step syncing and phone finder.

[Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge), an open-source app, supports the GBX-100 without
G-SHOCK MOVE. Its code is a reference for pairing and setup.
