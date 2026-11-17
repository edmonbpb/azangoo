#!/usr/bin/env python3
"""Builds app/src/main/assets/cities_fa.csv from the bundled gazetteer plus a curated list.

Why a generator and not a hand-written file: 428 Iranian rows and ~90 world rows cannot be typed
without typos, and the Persian name for each is available from geocoding-api.open-meteo.com with
`language=fa`. The script therefore does the mechanical part (fetch, strip Arabic harakat, unify
Arabic yeh/kaf) and keeps a small override table for names the API returns historically
(Gorgan -> استر آباد) or with a different local spelling.

Run once; the output is committed. Re-running is safe: rows are keyed by (name, countryCode) found
in cities.csv, and every row must match one there, so a stale alias cannot survive.

    python tools/build_cities_fa.py
"""
import csv
import json
import math
import os
import sys
import time
import unicodedata
import urllib.parse
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CITIES = os.path.join(ROOT, "app", "src", "main", "assets", "cities.csv")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "cities_fa.csv")

# City names the API resolves to a historical spelling, a Latin transliteration, or a
# state-suffixed form. Keyed by (English name in cities.csv, country code), because plain names
# collide: there is a Medina in the United States and a Madinah in Saudi Arabia, and Washington
# exists twice.
OVERRIDES = {
    # Iranian towns the API answers with a diacritic transliteration instead of Persian script.
    ("Abadan", "IR"): "\u0622\u0628\u0627\u062f\u0627\u0646",              # آبادان
    ("Aghajari", "IR"): "\u0622\u063a\u0627\u062c\u0627\u0631\u06cc",       # آغاجاری
    ("Astara", "IR"): "\u0622\u0633\u062a\u0627\u0631\u0627",                # آستارا
    ("Baghestan", "IR"): "\u0628\u0627\u063a\u0633\u062a\u0627\u0646",      # باغستان
    ("Bukan", "IR"): "\u0628\u0648\u06a9\u0627\u0646",                       # بوکان
    ("Darab", "IR"): "\u062f\u0627\u0631\u0627\u0628",                       # داراب
    ("Daran", "IR"): "\u062f\u0627\u0631\u0627\u0646",                       # داران
    ("Dorcheh Piaz", "IR"): "\u062f\u0631\u0686\u0647\u200c\u067e\u06cc\u0627\u0632",  # درچه‌پیاز
    ("Fazelabad", "IR"): "\u0641\u0627\u0636\u0644\u200c\u0622\u0628\u0627\u062f",      # فاضل‌آباد
    ("Firuzabad", "IR"): "\u0641\u06cc\u0631\u0648\u0632\u0622\u0628\u0627\u062f",      # فیروزآباد
    ("Izeh", "IR"): "\u0627\u06cc\u0630\u0647",                              # ایذه
    ("Lahijan", "IR"): "\u0644\u0627\u0647\u06cc\u062c\u0627\u0646",         # لاهیجان
    ("Na'in", "IR"): "\u0646\u0627\u0626\u06cc\u0646",                       # نائین
    ("Nasimshahr", "IR"): "\u0646\u0633\u06cc\u0645\u200c\u0634\u0647\u0631",  # نسیم‌شهر
    ("Pasargad", "IR"): "\u067e\u0627\u0633\u0627\u0631\u06af\u0627\u062f",  # پاسارگاد
    ("Qa'en", "IR"): "\u0642\u0627\u0626\u0646",                             # قائن
    ("Qasr-e Qand", "IR"): "\u0642\u0635\u0631\u0642\u0646\u062f",           # قصرقند
    ("Sirjan", "IR"): "\u0633\u06cc\u0631\u062c\u0627\u0646",                # سیرجان
    ("Makkah", "SA"): "مکه",                             # مکه
    ("Madinah", "SA"): "مدینه",                  # مدینه
    ("Kermanshah", "IR"): "کرمانشاه",        # کرمانشاه
    ("Jam", "IR"): "جم",                                                  # جم
    ("Shahrak-e Qods", "IR"): "شهرک قدس",           # شهرک قدس
    ("Zuerich", "CH"): "زوریخ",                          # زوریخ
    # Iranian towns the API answers with an older name.
    ("Gorgan", "IR"): "\u06af\u0631\u06af\u0627\u0646",                      # گرگان
    ("Eyvan", "IR"): "\u0627\u06cc\u0648\u0627\u0646",                       # ایوان
    ("Bandar-e Khamir", "IR"): "\u0628\u0646\u062f\u0631 \u062e\u0645\u06cc\u0631",  # بندر خمیر
    ("Golestan", "IR"): "\u06af\u0644\u0633\u062a\u0627\u0646",              # گلستان
    ("Malekabad", "IR"): "\u0645\u0644\u06a9\u200c\u0622\u0628\u0627\u062f", # ملک‌آباد
    # World cities the API leaves in Latin script or in a state-suffixed form.
    ("Copenhagen", "DK"): "\u06a9\u067e\u0646\u0647\u0627\u06af",            # کپنهاگ
    ("Milan", "IT"): "\u0645\u06cc\u0644\u0627\u0646",                        # میلان
    ("Kuwait City", "KW"): "\u06a9\u0648\u06cc\u062a",                        # کویت
    ("Taipei", "TW"): "\u062a\u0627\u06cc\u067e\u0647",                       # تایپه
    ("Washington", "US"): "\u0648\u0627\u0634\u06cc\u0646\u06af\u062a\u0646", # واشینگتن
    ("Vancouver", "CA"): "\u0648\u0646\u06a9\u0648\u0648\u0631",              # ونکوور
    ("Denver", "US"): "\u062f\u0646\u0648\u0631",                             # دنور
    ("Medina", "US"): "\u0645\u062f\u06cc\u0646\u0627",                       # مدینا
    ("Miami", "US"): "\u0645\u06cc\u0627\u0645\u06cc",                        # میامی
    ("Orlando", "US"): "\u0627\u0648\u0631\u0644\u0646\u062f\u0648",          # اورلندو
    ("Philadelphia", "US"): "\u0641\u06cc\u0644\u0627\u062f\u0644\u0641\u06cc\u0627",  # فیلادلفیا
    ("Phoenix", "US"): "\u0641\u06cc\u0646\u06cc\u06a9\u0633",                # فینیکس
}

# World cities worth having offline. Chosen for where an Iranian user actually travels or lives;
# anything outside this list is still reachable through the online search. One per line, spelled
# exactly as in cities.csv, so a name that is absent there is skipped with a warning instead of
# inventing a coordinate.
WORLD_NAMES = [line.strip() for line in """
London
Paris
Berlin
Frankfurt am Main
Hamburg
Munich
Amsterdam
Brussels
Zuerich
Geneva
Vienna
Prague
Budapest
Warsaw
Rome
Milan
Madrid
Barcelona
Lisbon
Athens
Stockholm
Oslo
Copenhagen
Helsinki
Dublin
Moscow
Kyiv
Istanbul
Ankara
Izmir
Antalya
Baku
Tbilisi
Yerevan
Tashkent
Samarkand
Almaty
Bishkek
Dushanbe
Ashgabat
Kabul
Herat
Mazar-e Sharif
Kandahar
Karachi
Lahore
Islamabad
Rawalpindi
Peshawar
Quetta
Delhi
Mumbai
Hyderabad
Bengaluru
Chennai
Kolkata
Dhaka
Colombo
Kathmandu
Kuala Lumpur
Singapore
Bangkok
Jakarta
Manila
Hanoi
Tokyo
Osaka
Seoul
Beijing
Shanghai
Guangzhou
Shenzhen
Hong Kong
Taipei
Sydney
Melbourne
Auckland
Dubai
Abu Dhabi
Sharjah
Doha
Kuwait City
Manama
Muscat
Riyadh
Jeddah
Makkah
Madinah
Amman
Beirut
Damascus
Baghdad
Basrah
Karbala
Najaf
Erbil
Sulaymaniyah
Kirkuk
Cairo
Alexandria
Casablanca
Tunis
Algiers
Tripoli
Khartoum
Addis Ababa
Nairobi
Dar es Salaam
Kampala
Lagos
Accra
Johannesburg
Cape Town
Durban
Toronto
Vancouver
Montreal
Ottawa
Calgary
New York City
Los Angeles
Chicago
Houston
Miami
Washington
San Francisco
Seattle
Boston
Dallas
Atlanta
Detroit
Philadelphia
Phoenix
Denver
Las Vegas
Orlando
Mexico City
Sao Paulo
Rio de Janeiro
Buenos Aires
Santiago
Lima
Bogota
Caracas
Quito
""".splitlines() if line.strip()]

EXPECTED_COUNTRY = {"IR": "\u0627\u06cc\u0631\u0627\u0646"}


CACHE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "cities_fa_cache.json")


def load_cache():
    if not os.path.exists(CACHE):
        return {}
    try:
        with open(CACHE, encoding="utf-8") as handle:
            return json.load(handle)
    except Exception:  # noqa: BLE001 - a corrupt cache must not stop the build
        return {}


def save_cache(cache):
    with open(CACHE, "w", encoding="utf-8", newline="\n") as handle:
        json.dump(cache, handle, ensure_ascii=False, indent=0, sort_keys=True)


_CACHE = load_cache()


def fetch(name, count=5):
    key = "%s|%d" % (name, count)
    if key in _CACHE:
        return _CACHE[key]
    q = urllib.parse.urlencode({"name": name, "count": count, "language": "fa", "format": "json"})
    url = "https://geocoding-api.open-meteo.com/v1/search?" + q
    for attempt in range(3):
        try:
            with urllib.request.urlopen(url, timeout=20) as r:
                results = json.load(r).get("results") or []
                _CACHE[key] = results
                return results
        except Exception as error:  # noqa: BLE001 - a flaky DNS must not abort a 500-row build
            if attempt == 2:
                print("  ! %s failed: %s" % (name, error), file=sys.stderr)
                return []
            time.sleep(1.0 + attempt)
    return []


def distance_km(a, b, c, d):
    radius = 6371.0
    p1, p2 = math.radians(a), math.radians(c)
    h = (math.sin((p2 - p1) / 2) ** 2
         + math.cos(p1) * math.cos(p2) * math.sin(math.radians(d - b) / 2) ** 2)
    return 2 * radius * math.asin(math.sqrt(h))


HARAKAT = set(range(0x064B, 0x0653)) | {0x0670, 0x0640}


def clean(text):
    """Strips Arabic harakat and tatweel, unifies the two Arabic letter forms Persian does not use.

    Without this, the API returns "شهريار" with an Arabic yeh and a reader typing the Persian
    keyboard form "شهریار" would never match it.
    """
    out = []
    for ch in unicodedata.normalize("NFC", text or ""):
        if ord(ch) in HARAKAT:
            continue
        if ch == "\u064a":  # ARABIC YEH
            ch = "\u06cc"    # FARSI YEH
        elif ch == "\u0643":  # ARABIC KAF
            ch = "\u06a9"     # KEHEH
        elif ch == "\u0629":  # TEH MARBUTA
            ch = "\u0647"     # HEH
        out.append(ch)
    return " ".join("".join(out).split())


def persian_for(english, lat, lon, country_code):
    override = OVERRIDES.get((english, country_code))
    if override:
        return override
    best = None
    for candidate in fetch(english):
        if country_code and candidate.get("country_code") != country_code:
            continue
        km = distance_km(lat, lon, candidate["latitude"], candidate["longitude"])
        if km <= 30 and (best is None or km < best[0]):
            best = (km, candidate)
    if best is None:
        return ""
    return clean(best[1].get("name") or "")


def main():
    with open(CITIES, encoding="utf-8") as handle:
        rows = list(csv.DictReader(handle))
    by_pair = {(r["name"], r["countryCode"]): r for r in rows}

    targets = [r for r in rows if r["countryCode"] == "IR"]
    wanted_world = []
    for english in WORLD_NAMES:
        hit = next((r for r in rows if r["name"] == english), None)
        if hit is not None:
            wanted_world.append(hit)
        else:
            print("  - %s is not in cities.csv, skipped" % (english,), file=sys.stderr)

    out_rows = []
    missing = []
    for row in targets + wanted_world:
        key = (row["name"], row["countryCode"])
        if any((o[0], o[1]) == key for o in out_rows):
            continue
        fa = persian_for(row["name"], float(row["latitude"]), float(row["longitude"]),
                         row["countryCode"])
        if not fa:
            missing.append(row["name"])
            continue
        if key not in by_pair:
            print("  ? %s not in cities.csv, skipped" % (row["name"],), file=sys.stderr)
            continue
        out_rows.append((row["name"], row["countryCode"], fa))
        print("  %-22s %s" % (row["name"], fa))

    out_rows.sort(key=lambda r: (r[1], r[0]))
    with open(OUT, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("name,countryCode,name_fa\n")
        for name, code, fa in out_rows:
            assert "," not in name and "," not in fa, (name, fa)
            handle.write("%s,%s,%s\n" % (name, code, fa))

    print("\nwrote %d rows to %s" % (len(out_rows), OUT))
    print("no Persian name for %d: %s" % (len(missing), ", ".join(missing[:20])))
    save_cache(_CACHE)
    return 0


if __name__ == "__main__":
    sys.exit(main())
