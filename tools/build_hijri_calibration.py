#!/usr/bin/env python3
"""Builds app/src/main/assets/hijri_calibration.csv: the real start date of every Hijri month.

Why a table and not arithmetic: the tabular arithmetic in core/HijriDate.kt said 2026-11-17 was
6 Jumada II 1448 while the official Iranian calendar said 7 Jumada II 1448 - one day behind.
Every "days until Ramadan" number would inherit that error, so the month starts come from a
recorded table instead of a formula.

Source: api.aladhan.com hToG with calendarMethod=HJCoSA (the Saudi/Hijri calendar method the
official calendar agrees with). Each month is fetched as the Gregorian date of its 1st day and
converted from DD-MM-YYYY to ISO YYYY-MM-DD.

Re-running is free: every fetched date lands in tools/hijri_calibration_cache.json keyed
"1448-6", so a second run does no network I/O. The CSV is only written after every check passes;
a failed fetch exits non-zero and leaves the previous file untouched.

One month start outside the written range is fetched as well (1452-1). Without it the length of
1451-12 cannot be computed, and the 1451 total would go unchecked. It is used for validation
only and is never written to the CSV.

    python tools/build_hijri_calibration.py
"""
import datetime
import json
import os
import sys
import time
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "hijri_calibration.csv")
TOOLS = os.path.dirname(os.path.abspath(__file__))
CACHE = os.path.join(TOOLS, "hijri_calibration_cache.json")

FIRST_YEAR = 1447
LAST_YEAR = 1451
ENDPOINT = "https://api.aladhan.com/v1/hToG/01-%02d-%d?calendarMethod=HJCoSA"

# Start of the month after the last written row; validation-only, never serialised.
SENTINEL = (LAST_YEAR + 1, 1)

# Anchor facts, checked against the API response in the same run. If the provider changes its
# answer the build must stop, not quietly ship a shifted calendar.
ANCHORS = {
    (1448, 6): ("2026-11-11",),
    (1448, 7): ("2026-12-11", "2026-12-10"),
}

EXPECTED_ROWS = (LAST_YEAR - FIRST_YEAR + 1) * 12


def load_cache():
    if not os.path.exists(CACHE):
        return {}
    try:
        with open(CACHE, encoding="utf-8") as handle:
            data = json.load(handle)
        return data if isinstance(data, dict) else {}
    except Exception:  # noqa: BLE001 - a corrupt cache must not stop the build
        return {}


def save_cache(cache):
    with open(CACHE, "w", encoding="utf-8", newline="\n") as handle:
        json.dump(cache, handle, ensure_ascii=True, indent=0, sort_keys=True)


def fetch_start(year, month, cache):
    """Returns the ISO start date of the given Hijri month, or None after three failed tries."""
    key = "%d-%d" % (year, month)
    if key in cache:
        return cache[key]
    url = ENDPOINT % (month, year)
    for attempt in range(3):
        try:
            with urllib.request.urlopen(url, timeout=25) as response:
                payload = json.load(response)
            raw = (payload.get("data") or {}).get("gregorian", {}).get("date") or ""
            iso = to_iso(raw)
            if iso is None:
                raise ValueError("unusable gregorian.date %r" % (raw,))
            cache[key] = iso
            return iso
        except Exception as error:  # noqa: BLE001 - network, JSON and shape errors alike
            if attempt == 2:
                print("  ! %d-%02d failed after 3 attempts: %s" % (year, month, error),
                      file=sys.stderr)
                return None
            time.sleep(1.0 + attempt)
    return None


def to_iso(raw):
    """DD-MM-YYYY (optionally with a time or comment tail) -> YYYY-MM-DD, else None."""
    head = (raw or "").strip().split(" ")[0].split("T")[0]
    parts = head.split("-")
    if len(parts) != 3:
        return None
    try:
        day, month, year = (int(p) for p in parts)
        return datetime.date(year, month, day).isoformat()
    except ValueError:
        return None


def days_between(start_iso, end_iso):
    return (datetime.date.fromisoformat(end_iso) - datetime.date.fromisoformat(start_iso)).days


def build():
    cache = load_cache()
    fetched = {}

    wanted = [(y, m) for y in range(FIRST_YEAR, LAST_YEAR + 1) for m in range(1, 13)]
    wanted.append(SENTINEL)

    for year, month in wanted:
        iso = fetch_start(year, month, cache)
        if iso is None:
            print("build aborted: could not read the start of %d-%02d from %s"
                  % (year, month, "api.aladhan.com"), file=sys.stderr)
            print("no CSV written; the previous file is untouched", file=sys.stderr)
            return 1
        fetched[(year, month)] = iso
        print("  %d-%02d -> %s" % (year, month, iso))

    save_cache(cache)

    rows = wanted[:-1]
    if len(rows) != EXPECTED_ROWS:
        print("build aborted: %d rows, expected %d" % (len(rows), EXPECTED_ROWS), file=sys.stderr)
        return 1
    if len(set(rows)) != len(rows):
        print("build aborted: duplicate (year, month) in the grid", file=sys.stderr)
        return 1
    if len(set(fetched.values())) != len(fetched):
        print("build aborted: two months share the same start date", file=sys.stderr)
        return 1

    ordered = [fetched[key] for key in rows]
    for index in range(1, len(ordered)):
        if ordered[index] <= ordered[index - 1]:
            print("build aborted: dates not ascending at %d-%02d (%s after %s)"
                  % (rows[index][0], rows[index][1], ordered[index], ordered[index - 1]),
                  file=sys.stderr)
            return 1

    lengths = {}
    for index, key in enumerate(rows):
        year, month = key
        following = rows[index + 1] if index + 1 < len(rows) else SENTINEL
        length = days_between(fetched[key], fetched[following])
        lengths[key] = length
        if length not in (29, 30):
            print("build aborted: %d-%02d is %d days long" % (year, month, length),
                  file=sys.stderr)
            return 1

    for year in range(FIRST_YEAR, LAST_YEAR + 1):
        total = sum(lengths[(year, month)] for month in range(1, 13))
        if total not in (354, 355):
            print("build aborted: year %d totals %d days" % (year, total), file=sys.stderr)
            return 1
        print("  year %d: %d days, %s" % (year, total,
                                          "".join(str(lengths[(year, m)]) + " "
                                                  for m in range(1, 13)).strip()))

    for key, allowed in ANCHORS.items():
        if fetched[key] not in allowed:
            print("build aborted: anchor %d-%02d is %s, expected one of %s"
                  % (key[0], key[1], fetched[key], " or ".join(allowed)), file=sys.stderr)
            return 1
        print("  anchor %d-%02d = %s%s" % (
            key[0], key[1], fetched[key],
            "" if len(allowed) == 1 else " (the %s variant)" % fetched[key]))

    with open(OUT, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("year,month,start\n")
        for year, month in rows:
            handle.write("%d,%d,%s\n" % (year, month, fetched[(year, month)]))

    print("\nwrote %d rows to %s" % (len(rows), OUT))
    return 0


if __name__ == "__main__":
    sys.exit(build())
