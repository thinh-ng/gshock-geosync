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

A message takes half a round trip to arrive, which is a noticeable part of a second while G-SHOCK MOVE shares the link.
The app measures one round trip and sends the time that much ahead.

`24` is written big-endian and read back little-endian. A little-endian write is dropped without an error.

## Tide station

A station is a 1009-byte record, sent through the Convoy characteristic (`26eb0024`) inside a data request
(`26eb0023`, category `0x23`). It carries the city's zone values of `1E` at bytes 35-37.

`2E 02` selects the station: `04` is an uploaded one, with its id at bytes 5-6, and `01` is the built-in USER-1 point.
Casio's ids run from 864 to 3364. The app's ids sit above them and are derived from the record's contents, so a
changed record always has a new id.

The record's tide phases are on the station's own clock for Japanese and US stations and in UTC for all others. The
last byte tells them apart: `7` is UTC.

## Settings and pairing

```
Record  Holds
──────  ─────────────────────────────────────────────────────────────
13      button sound and vibration, auto light, 12/24-hour time
15      alarm 1
16      alarms 2 to 4
3B      how often and how long the watch advertises
43      goals
45      profile and wrist
```

The formats, except `3B`, come from [Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge), an
open-source app that supports the GBX-100. It is licensed under the AGPL, so it is a reference and none of its code is
copied.

A setting is a few bits or bytes inside a larger record. The other bytes are partly unknown and have to go back as
the watch sent them.

Pairing is unverified on a watch.

`3B` holds pairs of an interval (16 bits, in units of 0.625 ms) and a duration in seconds, one pair for each occasion:
after a button press, right after the phone is lost, and repeated later. The repeated ones add how many minutes lie
between them. The app only relies on these times and leaves the record alone.

## Step history

The history comes through the Convoy characteristic inside a data request, like a tide station but from the watch. Its
bytes are inverted. It starts with the watch's current time and today's totals, followed by one block for each hour. All
its times are in UTC, whatever home time is.

The watch keeps a read open until the app ends it, and refuses the next one until then. The app therefore ends every
read, also a failed one, and aborts an open one when a read is refused.

A read that ends normally tells the watch to delete the history. An aborted read leaves it there.
