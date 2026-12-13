# Contract — the report form must not carry coordinates (2026-12-13)

Shared contract for every agent on this change. Read this file instead of a prompt summary.

## Goal

A report sent from the report form must not transmit latitude, longitude or elevation, so the
data-safety Location row goes back to **No**: location is stored on the phone and never sent.

Support value is not lost. What replaces the values is a **source token** — how the times were
derived (`gps`, `city`, `manual`) — which is a stored setting, not a location value. It answers the
one triage question that mattered ("did they type coordinates by hand?"), and it reveals nothing
about where the phone is.

## Non-goals

- Do not change the relay (`relay/`), the payload keys (`type`, `text`, `app_version`, `device`,
  `diagnostics`), or the 12000-char block cap.
- Do not touch the `"no-coords"` prayer-log detail string: it is an internal alarm outcome, not a
  network value.
- Do not change `device`, `zone`, `method`, `sound`, `volume`, `health`, `scheduled`, `log`, `missed`.
- No UI copy changes; nothing user-facing displays the block.

## Items

1. **`app/src/main/kotlin/com/azangoo/adhan/data/DiagnosticsFormat.kt`**
   - Rename `DiagnosticsSnapshot.coords: String` to `origin: String`, with KDoc saying it is
     `"gps"`, `"city"`, `"manual"` or `"other"` and that it is a setting, never a coordinate.
   - In `headerLines()`, replace `env("coords", snapshot.coords)` with `env("origin", snapshot.origin)`.
     Keep the position of that line (after `method`, before `zone`) so two reports stay comparable.
   - Nothing else in this file changes.

2. **`app/src/main/kotlin/com/azangoo/adhan/data/Diagnostics.kt`**
   - Delete `private fun coordinates(settings: SettingsStore)` entirely.
   - Add `private fun origin(settings: SettingsStore): String` mapping
     `SettingsStore.MODE_GPS` → `"gps"`, `MODE_CITY` → `"city"`, `MODE_MANUAL` → `"manual"`,
     anything else → `"other"`. No numbers, no `String.format` of coordinates.
   - Pass `origin = origin(settings)` in `snapshot()`.
   - Confirm `settings.latitude`, `settings.longitude` and `settings.elevationMeters` are no longer
     read anywhere in the diagnostics path.

3. **`app/src/test/kotlin/com/azangoo/adhan/data/DiagnosticsFormatTest.kt`**
   - Sample snapshot: `coords = "35.70,51.42 elev=1200"` becomes `origin = "manual"`.
   - Expected block line: `env: coords=35.70,51.42 elev=1200` becomes `env: origin=manual`.
   - Add one test: the block for the sample contains no `coords=` line, no `elev=`, and no
     `latitude,longitude`-shaped number pair (regex `-?\d{1,3}\.\d+,-?\d{1,3}\.\d+`).

## Verification (the agent runs 1 and 2; the controller runs the suite)

- `./gradlew :app:testDebugUnitTest --tests "*Diagnostics*"` passes.
- `grep -n "latitude\|longitude\|elevationMeters" app/src/main/kotlin/com/azangoo/adhan/data/Diagnostics.kt`
  prints nothing.
- The rendered sample block in the test is the only place a coordinate-shaped number could appear,
  and it no longer contains one.

## Done means

Only these three files and the docs listed in the controller's own commit changed; no formatting
churn, no reordering of unrelated lines, no device work.
