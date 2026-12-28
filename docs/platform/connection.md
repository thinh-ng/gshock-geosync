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

The scan has a filter, because Android stops scans without one while the screen is off. It filters by the service the
watch advertises (`0x1804`), and the app compares the address itself. Android's own filters never match the watch: the
address filter expects a public address, and the name filter an exact name, while the watch pads its name with zeros.

A watch without a phone shows itself for a few seconds every five minutes, and when a button is pressed. The watch holds
these times itself, in [record `3B`](watch-protocol.md). A scan of half a minute therefore mostly misses it. A check
that does not find it leaves the search to Android, which wakes the app when the watch appears. The app connects at once
and then runs the check. The search ends when the watch is found or Auto sync is turned off.

A watch that is paired again gets a new Bluetooth address, and Android keeps the old pairing under the same name. The
app looks for every GBX-100 pairing the phone holds, and "Unpair watch" removes them all.

## Unverified

- finding the watch after hours apart, when it may advertise less often or stop
- pairing a watch that G-SHOCK MOVE never set up
