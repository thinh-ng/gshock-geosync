# Connection

The app connects only when it has something to do, and stays connected while it is open on screen. A constant
connection would add nothing, because the app has no phone finder and no notifications.

## Sharing with G-SHOCK MOVE

G-SHOCK MOVE keeps the watch connected all the time. The watch accepts one phone connection, which Android lets both
apps use. While G-SHOCK MOVE runs, the watch never disconnects, so any battery saving starts only without it.

## Own connection

A paired watch is enough, whichever app paired it. Reading the watch needs no key or password.

The app has to scan for the watch and connect to the scan result. The watch advertises with a random address type
while Android's pairing record lists it as public, so connecting to the paired device directly times out.

The scan has a filter, because Android stops scans without one while the screen is off.

## Unverified

- finding the watch after hours apart, when it may advertise less often or stop
- writing to the watch over the app's own connection
- pairing a watch that G-SHOCK MOVE never set up
