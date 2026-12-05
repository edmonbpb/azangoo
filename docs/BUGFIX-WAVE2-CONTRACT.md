# Azangoo v2.1 — Bugfix Wave 2 Contract (Medium / UX / Polish & Unit Tests)

This contract defines two strictly disjoint work packages for Wave 2.
- Every engineer edits ONLY files listed in their own package.
- NO engineer may run Gradle or adb commands. The controller runs all builds, tests, lint, and device verification.
- Keep edits surgical, clean, and minimal. Follow existing Kotlin/XML conventions.

---

## Package C — OLED Night Skin, CompassDialView, MonthGridView, ThemePicker & Persian Typos

**Owned files (ONLY these):**
- `app/src/main/res/values-night/themes.xml`
- `app/src/main/res/values-night/colors.xml`
- `app/src/main/kotlin/com/azangoo/adhan/ui/CompassDialView.kt`
- `app/src/main/kotlin/com/azangoo/adhan/ui/CompassController.kt`
- `app/src/main/kotlin/com/azangoo/adhan/ui/MonthGridView.kt`
- `app/src/main/kotlin/com/azangoo/adhan/ui/ThemePickerActivity.kt`
- `app/src/main/res/values-fa/strings.xml`

**Required fixes:**
1. **True pure-black OLED night skin (`values-night/themes.xml`, `values-night/colors.xml`)**:
   - In `Theme.Azangoo.Skin.Oled`: set `android:windowBackground` to `@color/oled_bg` (`#000000`), `android:statusBarColor` to `@color/oled_bg`, and `azToolbarBand` to `@color/oled_bg`.
   - In `values-night/colors.xml`: set `oled_hero_top`, `oled_hero_mid`, and `oled_hero_bottom` to `#000000` so OLED dark mode has genuine pitch-black background instead of a lit 300dp blue gradient.
2. **CompassDialView & CompassController (`CompassDialView.kt`, `CompassController.kt`)**:
   - In `CompassDialView.kt`:
     - Add a `hasCompass: Boolean = true` (or check whether heading is active — inspect `CompassDialView.kt` and its callers first; if `hasHeading` already exists, use it; if not, keep default `true` and only change drawing when a static bearing is shown without sensor updates, OR inspect how `QiblaPanelController` sets heading on no-compass devices!). Read `CompassDialView.kt` carefully before editing so you don't break any caller signature.
     - Draw `qiblaLabel` UPRIGHT (compute `(lx, ly)` with `cos`/`sin` at `roseRotation + bearing` instead of rotating the canvas for text) and place it cleanly inside the cardinal letters (e.g. `radius - 42f * density`) so it never overlaps N/E/S/W and never renders upside down.
   - In `CompassController.kt`:
     - Add a `private var started = false` guard in `start()` so repeated `start()` calls don't double-register listeners.
     - Reset `smoothed = Float.NaN` in `stop()` so resuming does not jump from a stale heading.
3. **MonthGridView LTR & holiday contrast (`MonthGridView.kt`)**:
   - Mirror columns (`6 - column`) ONLY when `layoutDirection == View.LAYOUT_DIRECTION_RTL`; in LTR mode use `column` directly so English calendar runs left-to-right.
   - Resolve `R.attr.azWarn` from `context.theme` (with fallback `0xFFE53935.toInt()`) instead of hardcoding `0xFFE53935` for holiday circles/digits.
4. **ThemePickerActivity swatch borders (`ThemePickerActivity.kt`)**:
   - In `paintSwatches`, add a 1dp stroke to each `GradientDrawable` oval using the resolved `R.attr.azStrokeEdge` color (fallback `0x33888888`) so light day swatches on white cards and black OLED night swatch remain clearly distinguishable.
5. **Persian typos & ZWNJ (`values-fa/strings.xml`)**:
   - `qibla_calibrate`: fix `عقره` -> `عقربه`.
   - `autostart_hint_recent` / `autostart_hint_optimisation`: fix `برنامههای` -> `برنامه‌های` and `بهینهسازی` -> `بهینه‌سازی`.
   - Verify with Python: valid XML, zero foreign-script characters, exact format-specifier parity.

---

## Package D — SettingsPanel, QiblaPanel, LocationController, Core Math & Unit Tests

**Owned files (ONLY these):**
- `app/src/main/kotlin/com/azangoo/adhan/ui/SettingsPanelController.kt`
- `app/src/main/kotlin/com/azangoo/adhan/ui/QiblaPanelController.kt`
- `app/src/main/kotlin/com/azangoo/adhan/data/LocationController.kt`
- `app/src/main/kotlin/com/azangoo/adhan/core/PrayerTimes.kt`
- `app/src/main/kotlin/com/azangoo/adhan/data/ScheduleRepository.kt`
- `app/src/test/kotlin/com/azangoo/adhan/data/CitySearchOnlineTest.kt` (create if absent, or extend if present)
- `app/src/test/kotlin/com/azangoo/adhan/core/PrayerTimesTest.kt` (extend existing test if present, or create `PrayerTimesWave2Test.kt`)

**Required fixes:**
1. **SettingsPanelController (`SettingsPanelController.kt`)**:
   - In `onResume()`: if `settings.overlayEnabled && OverlayAccess.canDrawOverlays(activity)` ensure `applyOverlay()` is called so returning from system overlay Settings starts the ticker immediately; also rebuild when overlay permission or launch mode changed.
   - Persist `soundTargetPrayer` and `soundUsesDocument` in `onSaveInstanceState` / restore in `init`, and unregister `soundPicker` in `onDestroy()`.
   - Guard posted `build()` callbacks (`rebuildSoon()` / `singleChoice`) with `if (activity.isFinishing || activity.isDestroyed) return`.
   - Avoid double `recreate()` in `pickTheme()` when `applyThemeMode()` already changes night mode.
2. **QiblaPanelController (`QiblaPanelController.kt`)**:
   - When the Qibla tab becomes visible again (e.g., `onResume()` / `onTabSelected()`), refresh coordinates/bearing from `SettingsStore` and call `refreshFixIfStale()` if in GPS mode.
3. **LocationController (`LocationController.kt`)**:
   - In cached-location freshness check, check `isFresh(cached.time)` instead of `isFresh(settings.locationFixTime)`.
   - Guard `Coordinates(lat, lon)` with `lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0` before constructing/saving.
4. **PrayerTimes & ScheduleRepository (`PrayerTimes.kt`, `ScheduleRepository.kt`)**:
   - In `PrayerTimes.previousBefore()`: include `isha` in the ordered prayer list so the post-Isha progress bar anchors to Isha instead of Maghrib.
   - In `ScheduleRepository.countdown()`: compute `Duration.between(from.atZone(zone), event.at.atZone(zone))` so countdowns across DST transitions are exact.
5. **Unit tests**:
   - Add unit tests for `CitySearchOnline.parse()` rejecting missing/NaN/out-of-range coordinates and sanitizing NaN elevation.
   - Add a unit test verifying `PrayerTimes.previousBefore()` returns Isha after Isha time.
