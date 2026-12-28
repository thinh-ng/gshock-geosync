# Sync

The app keeps five things on the watch right: the clock, home time, world time, the location for sunrise and sunset,
and the tide station.

## Auto sync

One switch controls everything the app does by itself.

With it on, the app follows the phone as it moves and undoes changes to these five things, whether they were made on
the watch or by G-SHOCK MOVE. With it off, nothing runs in the background. Opening the app or changing a setting still
connects, but leaves time and place alone. "Sync once" corrects them on request.

## Checks

The app looks for the phone's place more often than it reads the watch, because finding the phone needs no Bluetooth.
It connects early when the place or time zone changed. The interval in the app's settings is for the regular check,
which reads the watch even when the phone has not moved. That check finds what G-SHOCK MOVE or the watch's buttons
changed in between.

Short trips change nothing. The watch shows sunrise and sunset in whole minutes, so the app sends a new location only
when those times would visibly move.

A check that cannot find the phone keeps the last city and still corrects the time zones. A check that cannot reach
the watch leaves it as it is, and the next regular check tries again. It looks sooner when the place or time
zone changes, or when the app is opened.

## G-SHOCK MOVE

Both apps can be installed. G-SHOCK MOVE can rewrite the watch at any time, so MyCasio checks the watch again after
G-SHOCK MOVE connects. Without background location permission, G-SHOCK MOVE replaces the watch's location with "no
position" when it reconnects.
