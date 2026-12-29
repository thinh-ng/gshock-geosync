"""Builds app/src/main/assets/cities.tsv from GeoNames cities15000 (CC BY 4.0, geonames.org).

Columns: name, latitude, longitude, population, country code, time zone.

    curl -LO https://download.geonames.org/export/dump/cities15000.zip && unzip cities15000.zip
    python tools/cities.py cities15000.txt
"""
import sys
import unicodedata
from pathlib import Path

# Sections of a city (Tokyo's wards), historical, abandoned and destroyed places.
SKIP_FEATURES = {"PPLX", "PPLH", "PPLQ", "PPLW"}


# Letters and marks that Unicode does not split into an ASCII letter plus an accent.
PLAIN = str.maketrans({
    "Đ": "D", "đ": "d", "Ð": "D", "ð": "d", "Ħ": "H", "ħ": "h", "ı": "i", "Ł": "L", "ł": "l", "Ø": "O", "ø": "o",
    "Æ": "Ae", "æ": "ae", "Œ": "Oe", "œ": "oe", "Þ": "Th", "þ": "th", "ẞ": "Ss", "ß": "ss", "Ə": "A", "ə": "a",
    "’": "'", "‘": "'", "ʻ": "'", "–": "-",
})


# Zones that Android 13's own data may lack, as an older zone with the same rules today.
OLDER_ZONES = {
    "Europe/Kyiv": "Europe/Kiev",
    "America/Ciudad_Juarez": "America/Denver",
    "America/Coyhaique": "America/Punta_Arenas",
}


# Asia/Urumqi is Xinjiang Time (UTC+6), a second clock that part of the people there use. The official one, on which
# trains, offices and schools run, is Beijing time. GeoNames mixes both: Kashgar has Asia/Shanghai, Urumqi has not.
OFFICIAL_ZONES = {"Asia/Urumqi": "Asia/Shanghai"}

# Places that GeoNames puts in a neighbouring zone, by GeoNames id.
WRONG_ZONES = {
    "284375": "Asia/Hebron",  # Battir, West Bank
    "1515007": "Asia/Ulaanbaatar",  # Uliastay, Mongolia
    "1516393": "Asia/Ulaanbaatar",  # Altai, Mongolia
    "3393929": "America/Manaus",  # Nhamunda, in Amazonas
    "4018761": "America/Matamoros",  # Allende, Coahuila; this one and the next four keep the clock of the US border
    "3995050": "America/Matamoros",  # Nava
    "3514868": "America/Matamoros",  # Valle Hermoso
    "3520271": "America/Matamoros",  # Ciudad Rio Bravo
    "3530590": "America/Matamoros",  # Ciudad Miguel Aleman
    "4029308": "America/Bahia_Banderas",  # San Jose del Valle, Nayarit
    "4266307": "America/Indiana/Vincennes",  # Vincennes, Indiana
}


def zone_of(geonames_id, zone):
    zone = WRONG_ZONES.get(geonames_id, zone)
    zone = OFFICIAL_ZONES.get(zone, zone)
    return OLDER_ZONES.get(zone, zone)


def ascii_name(name):
    """GeoNames' own ASCII column is unusable: Ürümqi is "UEruemqi" and Nam Định is "Nam GJinh" there."""
    split = unicodedata.normalize("NFD", name.translate(PLAIN))
    plain = "".join(c for c in split if not unicodedata.combining(c))
    if not plain.isascii():
        sys.exit(f"add the letters of {name!r} to PLAIN")
    return plain


out = Path(__file__).resolve().parent.parent / "app/src/main/assets/cities.tsv"
rows = []
with open(sys.argv[1], encoding="utf-8") as source:
    for line in source:
        f = line.rstrip("\n").split("\t")
        if f[7] in SKIP_FEATURES or not f[1]:
            continue
        zone = zone_of(f[0], f[17])
        rows.append(f"{ascii_name(f[1])}\t{float(f[4]):.4f}\t{float(f[5]):.4f}\t{f[14]}\t{f[8]}\t{zone}")
out.write_text("\n".join(rows) + "\n", encoding="utf-8", newline="\n")
print(f"{len(rows)} cities -> {out}")
