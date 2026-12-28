# Cities

Every city comes from a bundled offline list made from [GeoNames](https://www.geonames.org) by
[`tools/cities.py`](../../tools/cities.py). A place too small for the list takes the name of a larger city nearby.

## Home time

Home time follows the phone's time zone and is named after the city nearby. Only cities that keep the phone's time
count, so near a border the name always fits the time shown. In Xinjiang both Chinese clocks count, because
people there use either. With no city nearby, the name is the coordinates.

## World time

World time is a city picked in the app. Until one is picked, it is Vietnam while the phone is abroad and UTC while
the phone keeps Vietnam's time.

## Names

Any city can have a name of its own. The watch shows 18 characters, upper case, without accents: Đà Lạt becomes
`DA LAT`.

## Daylight saving

The watch changes to daylight saving by itself, from a rule number in Casio's time zone table. The app sends the rule
of a Casio city that keeps the same time, under our name.

Casio's table and Android disagree for some zones: Urumqi is UTC+8 to Casio and UTC+6 to Android. The watch then
follows the phone's clock without a rule, so it changes to daylight saving only when the app sends the new offset.
That needs Auto sync.
