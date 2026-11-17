#!/usr/bin/env python3
"""Regenerate the offline prayer-time fixtures used by PrayerTimesFixtureTest.

The oracle is the free Aladhan timings API (api.aladhan.com). For every case we keep the exact
parameter set the API echoes back in `meta`, so the fixture is data driven: our Kotlin engine is
configured from the fixture rather than from hand-copied angles, which is what makes the
comparison meaningful.

Usage:
    python tools/fetch_prayer_fixtures.py > app/src/test/resources/fixtures/prayer_times.json

Needs network. The generated JSON is committed, so `./gradlew test` runs offline afterwards.
"""
import json
import sys
import urllib.parse
import urllib.request

API = "https://api.aladhan.com/v1/timings/{date}"

# Aladhan `latitudeAdjustmentMethod`: 1 = MIDDLE_OF_THE_NIGHT, 2 = ONE_SEVENTH, 3 = ANGLE_BASED.
LAMBDA = {"MIDDLE_OF_THE_NIGHT": 1, "ONE_SEVENTH": 2, "ANGLE_BASED": 3}

# (label, dd-mm-yyyy, lat, lng, tz, aladhanMethodId, school, latitudeAdjustmentMethod)
CASES = [
    ("tehran-equinox", "20-03-2026", 35.6892, 51.3890, "Asia/Tehran", 7, 0, "ANGLE_BASED"),
    ("tehran-midsummer", "21-06-2026", 35.6892, 51.3890, "Asia/Tehran", 7, 0, "ANGLE_BASED"),
    ("tehran-midwinter", "22-12-2026", 35.6892, 51.3890, "Asia/Tehran", 7, 0, "ANGLE_BASED"),
    ("makkah-january", "15-01-2026", 21.4225, 39.8262, "Asia/Riyadh", 4, 0, "ANGLE_BASED"),
    ("makkah-ramadan", "20-03-2026", 21.4225, 39.8262, "Asia/Riyadh", 4, 0, "ANGLE_BASED"),
    ("medi-na", "08-07-2026", 24.4672, 39.6111, "Asia/Riyadh", 4, 0, "ANGLE_BASED"),
    ("london-mwl-equinox", "20-03-2026", 51.5074, -0.1278, "Europe/London", 3, 0, "ANGLE_BASED"),
    ("london-mwl-midsummer", "21-06-2026", 51.5074, -0.1278, "Europe/London", 3, 0, "ONE_SEVENTH"),
    ("london-hanafi", "21-06-2026", 51.5074, -0.1278, "Europe/London", 3, 1, "ONE_SEVENTH"),
    ("reykjavik-midsummer-seventh", "21-06-2026", 64.1466, -21.9426, "Atlantic/Reykjavik", 3, 0, "ONE_SEVENTH"),
    ("reykjavik-midsummer-middle", "21-06-2026", 64.1466, -21.9426, "Atlantic/Reykjavik", 3, 0, "MIDDLE_OF_THE_NIGHT"),
    ("tromso-arctic", "01-12-2026", 69.6492, 18.9553, "Europe/Oslo", 3, 0, "ONE_SEVENTH"),
    ("newyork-isna", "23-09-2026", 40.7128, -74.0060, "America/New_York", 2, 0, "ANGLE_BASED"),
    ("newyork-isna-hanafi", "23-09-2026", 40.7128, -74.0060, "America/New_York", 2, 1, "ANGLE_BASED"),
    ("toronto-dst", "12-07-2026", 43.6532, -79.3832, "America/Toronto", 2, 0, "ANGLE_BASED"),
    ("losangeles-dst", "02-11-2026", 34.0522, -118.2437, "America/Los_Angeles", 2, 0, "ANGLE_BASED"),
    ("karachi", "01-05-2026", 24.8607, 67.0011, "Asia/Karachi", 1, 0, "ANGLE_BASED"),
    ("lahore", "10-11-2026", 31.5204, 74.3587, "Asia/Karachi", 1, 0, "ANGLE_BASED"),
    ("delhi", "10-11-2026", 28.6139, 77.2090, "Asia/Kolkata", 1, 0, "ANGLE_BASED"),
    ("dhaka-halfhour-tz", "22-12-2026", 23.8103, 90.4125, "Asia/Dhaka", 1, 0, "ANGLE_BASED"),
    ("kathmandu-45min-tz", "22-12-2026", 27.7172, 85.3240, "Asia/Kathmandu", 1, 0, "ANGLE_BASED"),
    ("yangon-30min-tz", "05-06-2026", 16.8409, 96.1735, "Asia/Yangon", 1, 0, "ANGLE_BASED"),
    ("istanbul", "05-02-2026", 41.0082, 28.9784, "Europe/Istanbul", 3, 0, "ANGLE_BASED"),
    ("cairo", "25-08-2026", 30.0444, 31.2357, "Africa/Cairo", 5, 0, "ANGLE_BASED"),
    ("casablanca", "14-02-2026", 33.5731, -7.5898, "Africa/Casablanca", 21, 0, "ANGLE_BASED"),
    ("algiers", "14-02-2026", 36.7538, 3.0588, "Africa/Algiers", 19, 0, "ANGLE_BASED"),
    ("sydney-winter", "15-07-2026", -33.8688, 151.2093, "Australia/Sydney", 3, 0, "ANGLE_BASED"),
    ("melbourne-spring", "01-10-2026", -37.8136, 144.9631, "Australia/Melbourne", 3, 0, "ANGLE_BASED"),
    ("perth-no-dst", "15-07-2026", -31.9505, 115.8605, "Australia/Perth", 3, 0, "ANGLE_BASED"),
    ("jakarta-equator", "10-04-2026", -6.2088, 106.8456, "Asia/Jakarta", 20, 0, "ANGLE_BASED"),
    ("singapore-equator", "10-04-2026", 1.3521, 103.8198, "Asia/Singapore", 11, 0, "ANGLE_BASED"),
    ("kualalumpur", "10-04-2026", 3.1390, 101.6869, "Asia/Kuala_Lumpur", 17, 0, "ANGLE_BASED"),
    ("kuwait", "03-09-2026", 29.3759, 47.9774, "Asia/Kuwait", 9, 0, "ANGLE_BASED"),
    ("doha-interval", "03-09-2026", 25.2854, 51.5310, "Asia/Qatar", 10, 0, "ANGLE_BASED"),
    ("dubai", "17-01-2026", 25.2048, 55.2708, "Asia/Dubai", 16, 0, "ANGLE_BASED"),
    ("auckland-newyear", "01-01-2026", -36.8485, 174.7633, "Pacific/Auckland", 3, 0, "ANGLE_BASED"),
    ("suva-date-line", "01-01-2026", -18.1248, 178.4501, "Pacific/Fiji", 3, 0, "ANGLE_BASED"),
    ("berlin", "18-04-2026", 52.5200, 13.4050, "Europe/Berlin", 3, 0, "ANGLE_BASED"),
    ("moscow", "09-05-2026", 55.7558, 37.6173, "Europe/Moscow", 14, 0, "ANGLE_BASED"),
    ("johannesburg", "27-06-2026", -26.2041, 28.0473, "Africa/Johannesburg", 3, 0, "ANGLE_BASED"),
    ("nairobi", "27-06-2026", -1.2921, 36.8219, "Africa/Nairobi", 3, 0, "ANGLE_BASED"),
    ("isfahan", "08-10-2026", 32.6546, 51.6680, "Asia/Tehran", 7, 0, "ANGLE_BASED"),
    ("mashhad", "08-10-2026", 36.2605, 59.6168, "Asia/Tehran", 7, 0, "ANGLE_BASED"),
    ("qom-jafari", "19-02-2026", 34.6416, 50.8746, "Asia/Tehran", 0, 0, "ANGLE_BASED"),
    ("paris-uoif", "24-06-2026", 48.8566, 2.3522, "Europe/Paris", 12, 0, "ONE_SEVENTH"),
    ("lisbon", "11-03-2026", 38.7223, -9.1393, "Europe/Lisbon", 22, 0, "ANGLE_BASED"),
    ("amman", "11-03-2026", 31.9539, 35.9106, "Asia/Amman", 23, 0, "ANGLE_BASED"),
]

FIELDS = ("Fajr", "Sunrise", "Dhuhr", "Asr", "Sunset", "Maghrib", "Isha")

COLUMNS = (
    "label", "date", "lat", "lng", "tz", "reference", "latitudeRule",
    "fajrAngle", "ishaSpec", "maghribAdjust", "asrSchool",
) + tuple(f.lower() for f in FIELDS)


def fetch(case):
    label, date, lat, lng, tz, method, school, lam = case
    query = urllib.parse.urlencode({
        "latitude": lat,
        "longitude": lng,
        "timezonestring": tz,
        "method": method,
        "school": school,
        "latitudeAdjustmentMethod": LAMBDA[lam],
    })
    with urllib.request.urlopen(API.format(date=date) + "?" + query, timeout=90) as response:
        body = json.loads(response.read().decode("utf-8"))
    data = body["data"]
    meta = data["meta"]
    params = meta["method"]["params"]
    isha = params.get("Isha", 0)
    isha_spec = ("interval:%s" % isha.split()[0]) if isinstance(isha, str) else ("%s" % isha)
    row = {
        "label": label,
        "date": date,
        "lat": "%s" % lat,
        "lng": "%s" % lng,
        "tz": meta["timezone"],
        "reference": meta["method"]["name"],
        "latitudeRule": meta["latitudeAdjustmentMethod"],
        "fajrAngle": params.get("Fajr", 0),
        "ishaSpec": isha_spec,
        "maghribAdjust": params.get("Maghrib", 0),
        "asrSchool": school,
    }
    for field in FIELDS:
        row[field.lower()] = data["timings"][field][:5]
    return row


def main():
    print("\t".join(COLUMNS))
    failures = 0
    for case in CASES:
        try:
            record = fetch(case)
        except Exception as exc:
            failures += 1
            print("WARN %s: %s" % (case[0], exc), file=sys.stderr)
            continue
        print("\t".join(str(record[c]) for c in COLUMNS))
        print("ok   %-32s dhuhr=%s" % (record["label"], record["dhuhr"]), file=sys.stderr)
    print("wrote %d fixtures (%d failures)" % (len(CASES) - failures, failures), file=sys.stderr)


if __name__ == "__main__":
    main()
