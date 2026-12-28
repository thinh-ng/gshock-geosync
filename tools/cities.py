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
        zone = OLDER_ZONES.get(f[17], f[17])
        rows.append(f"{ascii_name(f[1])}\t{float(f[4]):.4f}\t{float(f[5]):.4f}\t{f[14]}\t{f[8]}\t{zone}")
out.write_text("\n".join(rows) + "\n", encoding="utf-8", newline="\n")
print(f"{len(rows)} cities -> {out}")
