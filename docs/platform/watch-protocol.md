# Watch protocol

The GBX-100's Bluetooth frames, worked out from the official app and confirmed on a watch unless marked otherwise. All
frames go to the Casio service `26eb000d-b012-49a8-b1f8-394fb2032b0f`.

## Clock, zones and location

```
Frame  Holds
─────  ──────────────────────────────────────────────────────────────────────────────────
09     time
1D     daylight saving state of home and world time (bytes 3 and 4), city ids (5-6, 7-8)
1E     one city's offset and daylight saving amount in quarter hours, and rule number
1F     one city's name
24     latitude and longitude as doubles
```

Daylight saving state `2` is automatic, `3` is automatic and on now.

The watch ties these frames together:

- A `09` on its own erases the location.
- A `1D` or `1E` blanks both city names, shown as `???????`.
- A `24` on its own is dropped.
- A read of `09` is refused, so an app cannot see how far the watch's clock has drifted.

They are therefore always written together, in the official app's order: `1D`, `1E`, `24`, `1F`, `09`.

`24` is written big-endian and read back little-endian. A little-endian write is dropped without an error.

## Tide station

A station is a 1009-byte record, sent through the Convoy characteristic (`26eb0024`) inside a data request
(`26eb0023`, category `0x23`). It carries the city's zone values of `1E` at bytes 35-37.

`2E 02` selects the station: `04` is an uploaded one, with its id at bytes 5-6, and `01` is the built-in USER-1 point.
Casio's ids run from 864 to 3364. The app's ids sit above them and are derived from the record's contents, so a
changed record always has a new id.

The record's tide phases are on the station's own clock for Japanese and US stations and in UTC for all others. The
last byte tells them apart: `7` is UTC.

## Settings, steps and pairing

Unverified on a watch. The formats come from [Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge), an
open-source app that supports the GBX-100. It is licensed under the AGPL, so it is a reference and none of its code is
copied.

A setting is a few bits or bytes inside a larger record. The other bytes are partly unknown and have to go back as
the watch sent them.
