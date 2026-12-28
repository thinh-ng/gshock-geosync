# Watch app design

GeoSync runs a GBX-100 without G-SHOCK MOVE. The screens follow the [prototype](prototype/index.html), in its
watch-like look.

## Scope

```
In                                                  Out
──────────────────────────────────────────────────  ──────────────────────────────
Location, tide, home and world time                 Phone notifications
Its own connection, on demand                       Phone finder
Our own city names                                  Constant connection
Tide, sun and moon view for any place and day       Manual home time
Alarms, sound, vibration, light, 12/24 h, profile   Training plans, achievements,
Goals, steps and calories                             runs, Google Fit
Pairing, and moving Casio's tables to a new phone   Interval timers, screen-off time,
                                                      units, auto lap, target alerts
```

Interval timers, screen-off time, units, auto lap and target alerts are out because their format on the watch is
unknown. The app works with or without G-SHOCK MOVE installed.

## Connection

The app connects for one of four reasons, does its work and disconnects.

```
Reason                         When
─────────────────────────────  ─────────────────────────────────────────────────────────
Regular check                  every 15, 30 or 60 minutes, set in the app
Place or time zone changed     at the next quarter hour, or after a time zone change
App opened                     at once; stays connected while the app is on screen
Setting changed                over the open connection
```

The phone looks for its own location every quarter hour. That uses no Bluetooth unless the place changed.

To connect, the app first looks for a connection that G-SHOCK MOVE holds and shares it. With none, it scans for the
paired watch and connects to the scan result, because [connecting to the paired record directly times
out](connecting-without-gshock-move.md).

When the scan does not find the watch, the app logs it, tries once more after a minute and then waits for the next
check. Changes stay queued.

Only one session with the watch runs at a time. A check that comes due while the app is open uses the open session.

A full check runs whenever G-SHOCK MOVE connects the watch
([`WatchConnectedReceiver`](../app/src/main/kotlin/com/thinh/gshockgeo/WatchConnectedReceiver.kt)). The app ignores
connections it opened itself, because each check would otherwise start the next one.

## Auto sync

One switch controls everything the app does by itself.

- **On:** the app keeps the clock, home time, world time, sun location and tide station right. A change to these made
  on the watch is undone at the next check.
- **Off:** no alarms, location requests or Bluetooth. Opening the app or changing a setting still connects, but leaves
  time and place alone. "Sync once" corrects them on request.

The app sets the clock when something else needs correcting, and at least once a day. A time write erases the
watch's location and a time zone write blanks both city names, so the clock is always sent together with the zones,
location and names, in the order
[`WatchSync`](../app/src/main/kotlin/com/thinh/gshockgeo/WatchSync.kt) uses.

## Cities

Every city comes from the bundled [GeoNames list](../app/src/main/assets/cities.tsv), with their country
and time zone.

- **Home time** follows the phone's time zone and is named after the city nearby. Only cities in the phone's time zone
  count, so near a border the name always fits the time shown.
- **World time** is a city the user picks. Until then it is Vietnam abroad and UTC in Vietnam's time zone.
  Another city needs Casio's time zone table on the phone.
- **Names** can be changed per city. The watch takes 18 characters, upper case, without accents.

The watch switches to daylight saving by itself, from Casio's rule numbers. For each city the app sends the id and
rule of a Casio city with the same offset and daylight saving dates, with our name. When Casio has none, it sends the
current offset and sends it again when daylight saving starts or ends, which needs Auto sync.

## Watch settings

For alarms, sound, light, profile and goals, the watch holds the truth. The app reads them
when it opens and shows what the watch has, so changes made with the watch's buttons are kept.

Each setting is one field inside a larger record on the watch. To change it, the app reads the record, changes that
field, writes the record and reads it back. The rest of the record goes back unchanged, including bytes whose meaning
is unknown.

A change made while the watch is away is saved on the phone and sent at the next connection. If the same field was
also changed on the watch, the app's change wins. The home screen shows how many changes are waiting.

The record layouts come from Gadgetbridge. Gadgetbridge is AGPL, so its code is a reference for the protocol and none
of it is copied.

## Tide view

The phone draws the tide, sun and moon for any day, for where the watch is or for a searched place. It never changes
the watch.

Sunrise, sunset and moon age are calculated on the phone. The tide is calculated from the same Casio station record
that is sent to the watch, by the standard harmonic method
([`TideCurve`](../app/src/main/kotlin/com/thinh/gshockgeo/TideCurve.kt)). The order of the constituents and the clock
their phases refer to are assumptions, unverified against the watch, so the page says so. It shows times without
heights, because the unit is unknown. A place with no station within 100 km shows a flat tide, as on the watch.

## Activity

The watch gives steps and calories per hour. The app reads them once a day during a regular check and when the
Activity page opens, and keeps them on the phone. It shows today against the goal, and 7 and 30 days.

The step data has no distance or runs. The watch drops its history once it is told that the read is done. While
G-SHOCK MOVE is installed the app ends the read with "abort" instead, so that G-SHOCK MOVE can still collect it.

## Pairing and new phones

Pairing starts on the watch: hold (A) for 2 seconds, then PAIRING, CONNECT. The app scans, bonds, identifies itself
and sets the time; without the time the watch reports a failure. Unpairing removes the bond from the phone after a
confirmation.

The tide and time zone tables are Casio's data and stay out of this repo. The app copies them from an installed
G-SHOCK MOVE and can export them to a file and import them on a new phone.

## Interface

The app has four tabs: Watch, Tide, Activity and Settings.

The prototype's watch-like look is the visual spec: the app uses its colors, fonts, spacing, layout and wording. Only the date, time and list pickers are Android's own,
in the same colors. The look is dark in both phone themes. The Oxanium and Barlow fonts are bundled, since the app has
no internet permission.

Every change reports whether it was sent to the watch or is waiting for it.
