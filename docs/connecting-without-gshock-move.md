# Connecting without G-SHOCK MOVE

GeoSync shares G-SHOCK MOVE's connection when there is one and opens its own when there is none.

## How the connection works

The watch advertises over Bluetooth while it is disconnected. The app scans until it hears the watch, then connects to
the device in the scan result. An existing pairing is enough, whichever app made it, and reading the watch needs no key
or password.

The scan is required. The watch advertises with a random address type, while Android's pairing record lists it as
public. Connecting to the paired device directly uses the public type and times out, with or without auto-connect.

The scan filters on the paired address, or on the name `CASIO GBX-100` when pairing. The filter also lets Android run
the scan while the screen is off. It needs the `BLUETOOTH_SCAN` permission.

On its own connection the app asks for larger packets first, because notifications are otherwise cut at 20 bytes.
G-SHOCK MOVE has already done that on a shared one.

## Unverified

Reading the city name, time zones and location over GeoSync's own connection works. These are unverified:

- reconnecting after hours apart, when the watch may advertise less often or stop
- writing to the watch over GeoSync's own connection
- pairing a watch that G-SHOCK MOVE never set up

[Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge), an open-source app that supports the GBX-100, is the
reference for pairing.
