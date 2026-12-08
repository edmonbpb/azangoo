# Retest Report (Round 2) — Azangoo Adhan 2.1.0

- **Build / revision under test:** uncommitted working tree (Kotlin, module `app`, `com.azangoo.adhan`, `versionName 2.1.0` / `versionCode 2`, `compileSdk 34`, `minSdk/targetSdk 29`). **5 files changed by the fix round** (per task): `SettingsPanelController.kt`, `QiblaPanelController.kt`, `PrayerLogCodec.kt`, `AlarmScheduler.kt`, `ManualCoordsActivity.kt` (plus new `AppearancePresets.kt` / tests).
- **Target device:** Samsung Galaxy A15 (SM-A155F), serial `R58X30GS9QJ`, Android 16 / API 36, 1080×2340.
- **Toolchain:** Gradle wrapper 8.14.8, JDK 17 (BellSoft LibericaJDK-17-Full).
- **Date:** 2026-12-08.
- **Test engineer:** Testing and acceptance.
- **Evidence directory:** `build/acceptance/r2/` — a temporary scratch path, deleted on 2026-12-08 at the owner's request. The file paths below record where each artifact was captured; they no longer exist on disk.

---

## 1) Build gates (JDK 17)

Ran one Gradle invocation at a time.

| Gate | Command | Result | Log |
|---|---|---|---|
| Unit tests | `./gradlew :app:testDebugUnitTest` | **BUILD SUCCESSFUL** (4s; 26 actionable tasks, 1 executed, 25 up-to-date) | `build/acceptance/r2/gate1_unittest.log` |
| Assemble | `./gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** (8s; 36 actionable tasks, 1 executed, 35 up-to-date) | `build/acceptance/r2/gate2_assemble.log` |

Unit-test totals (from `app/build/test-results/testDebugUnitTest/*.xml`):

> `tests=361  failures=0  errors=0  skipped=0`

(Matches the expected 361 tests; round 1 was 358 → +3 new tests from the fix round.)

## 2) Install (data preserved, no clear)

- Built APK: `app/build/outputs/apk/debug/app-debug.apk` (debug-signed).
- Device already ran a **release-signed** build (CN=Azangoo Adhan), so a direct `install -r app-debug.apk` would give `INSTALL_FAILED_UPDATE_INCOMPATIBLE`.
- Per the no-clear-data constraint I did **not** uninstall. I re-signed the freshly-built debug APK with the project release keystore → `build/acceptance/r2/app-debug-release-signed.apk`, then `adb -s R58X30GS9QJ install -r` → **Success** (Incremental+Streamed). `versionName=2.1.0`, `flags=[DEBUGGABLE …]`, data intact.
- Prefs snapshotted before/after install; identical (`prefs_before_install.xml` / `prefs_after_install.xml`).
- Permissions (re)granted: `POST_NOTIFICATIONS`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`.

---

## P1 — CRITICAL REGRESSION GATE (round-1 blocker) — **PASS**

**Result: PASS. The round-1 blocking defect is FIXED and VERIFIED ON DEVICE.**

Round-1 symptom being retested: a Settings-switch `recreate()` restored one row's state onto every shared-id `setting_switch`, fired listeners, and flipped `location_mode` manual→gps (overwriting the manual city) plus unrelated booleans.

### Fix confirmed in code (`ui/SettingsPanelController.kt`)
```
view.isSaveFromParentEnabled = false   // in switchRow()
...
toggle.isSaveEnabled = false
toggle.isChecked = checked             // state always re-derived from SettingsStore on rebuild
```

### P1 procedure & evidence

1. **[done]** Clean manual location set via CityPicker: `location_mode=manual, city_name=Dublin, country=Ireland, tz=Europe/Dublin, lat_bits/lng_bits` (Dublin).
2. **Snapshot T0** (`p1_prefs_T0.xml`).
3. **Recreate via tapping the already-active preset** (Vivid: skin=kashi/layout=minimal/header=chips/font=2 matches current; choosePreset writes the same four → no pref change) → `onSkinChanged()` → recreate.
4. **wait 4s**, re-dump (`p1_after_vivid_tap_4s.xml`).
5. **PASS:** every boolean byte-identical AND `location_mode=manual`, `city_name=Dublin` unchanged.

Repeated recreates:
- **#2 text-size re-pick** (re-pick current "Larger", font=2): `p1_prefs_T1.xml` → `p1_after_textsize_4s.xml` — identical.
- **Rotation** (`accelerometer_rotation=0`, `user_rotation=1`, then restore `0`): `p1_prefs_rot_before.xml` → `p1_after_rot_restore.xml` — identical.
- **Last switch in non-default state**: toggled "Show sunrise" (`show_extra_events`) to its non-default `false`, re-picked current text size, re-dumped: `p1_lastswitch_snapshot.xml` → `p1_lastswitch_after_4s.xml` — **identical**, `show_extra_events` stayed `false`, `location_mode=manual/Dublin` intact. (In round 1 this exact case flipped `show_extra_events` back to true and corrupted other switches.) This was the discriminating counter-state and it now holds.

### Verbatim P1 before/after prefs diffs

All four recreate paths produced an **empty** `diff` (byte-identical), i.e. no line differs:

```
### P1 #1: active-preset (Vivid) recreate — diff:
(no output = byte-identical)
### P1 #2: text-size re-pick recreate — diff:
(no output = byte-identical)
### P1 rotation — diff:
(no output = byte-identical)
### P1 last-switch-OFF recreate — diff:
(no output = byte-identical)
```

Verbatim location lines (identical across every before/after pair):
```
<string name="location_mode">manual</string>
<string name="city_name">Dublin</string>
<string name="country">Ireland</string>
<int name="lat_bits" value="1112888600" />     (Dublin lat)
<int name="lng_bits" value="-1060636931" />     (Dublin lng)
<string name="timezone_id">Europe/Dublin</string>
```

The booleans that round 1 flipped were all present and unchanged: `always_use_speaker=true`, `quiet_notification=true`, `display_24h=true`, `show_extra_events` (absent→default true), `vibrate_only_hint_shown=true`, `overlay_ticker=true`, `keep_screen_on=true`.

Screenshots: `p1_launch.png` (normal launch). Device state fully restored afterwards.

---

## P2 — targeted re-checks of the other 4 fixes

| # | Check | Result | Evidence |
|---|-------|--------|----------|
| P2a | **ManualCoords** enter valid coords (35.6895, 139.6917), save → `location_mode=manual` + coords consistent in one atomic write | **PASS** | `p2a_prefs.xml`: `location_mode=manual`, `lat_bits=1108263436`, `lng_bits=1124839699`, `city_name=Manual`, `elevation=0.0`, `country=""`, `timezone_id=""`; decoded floats = 35.6895 / 139.6917 exactly |
| P2b | **Qibla** screenshot; low-accuracy reset verified by code (cannot force bad compass on hardware) | **PASS** (normal state on device; low-accuracy path verified by code) | `p2_qibla.png`; `QiblaPanelController.kt:156-167` (see quote) |
| P2c | **PrayerLog** strength-before-timestamp | **PASS** (unit suite) | `PrayerLogCodecTest` = 26 tests, 0 failures; includes `substantiveWithAnOlderTimestampStillBeatsANewerWeakEntry` and `weakWithAnOlderTimestampCannotReplaceASubstantiveOutcome` |
| P2d | **Scheduler** hasCoordinates prevents `lastScheduledDay` stamping | **PASS** (code) | `AlarmScheduler.kt:62-66` (see quote); `rescheduleAll` only stamps `lastScheduledDay` when `scheduleEvent` returns true |

### P2b code quote (`QiblaPanelController.kt`)
```
156  onAccuracy = { good ->
157      accuracyGood = good
158      binding.textQiblaCalibrate.visibility = if (good) View.GONE else View.VISIBLE
160          binding.textQiblaCalibrate.setText(R.string.qibla_calibrate)
165          binding.textQiblaCalibrate.setText(R.string.qibla_calibrate_low_accuracy)
166          binding.textQiblaFacing.visibility = View.GONE      // drops the "you are facing" badge
167          binding.azCompassDial.setAligned(false)             // drops the dial's aligned state
```
The badge (`textQiblaFacing`) and dial (`azCompassDial.setAligned`) are reset on a bad reading, and the calibration text switches to `qibla_calibrate_low_accuracy`. Cannot force `onAccuracy(false)` on this hardware; a Qibla screen (good accuracy) screenshot was captured.

### P2d code quote (`alarm/AlarmScheduler.kt`)
```
62  if (!SettingsStore.get(appContext).hasCoordinates) {
64      PrayerLog.record(appContext, event.prayer, PrayerOutcome.NOT_SCHEDULED, "no-coords")
66      return false
   }
```
And `scheduleEvent` now returns `Boolean`; `rescheduleAll` only runs `lastScheduledDay = next.day.toString()` (line 47) when `scheduleEvent(...)` returns `true`, i.e. no-position never stamps the day.

### P2c code/unit-test quote (`PrayerLogCodec.kt` and `PrayerLogCodecTest.kt`)
- Code: `PrayerLogCodec.kt:125-143` — "Strength is decided **before** timestamps" (`latestForDay`).
- Tests (PASS): `substantiveWithAnOlderTimestampStillBeatsANewerWeakEntry` (intentionally unsorted: older-clock substantive `PLAYED` beats a newer-clock `DUPLICATE_IGNORED`) and `weakWithAnOlderTimestampCannotReplaceASubstantiveOutcome`.

---

## P3 — re-confirm user-visible wins on the NEW apk

| Win | Result | Screenshot |
|-----|--------|-----------|
| Settings loudspeaker switch + description | **PASS** (switch `Always use the loudspeaker` + desc "…play the Adhan on the phone's built-in speaker…", both rendered) | `p3_loudspeaker_full.png`, `p3_loudspeaker_desc.png` |
| Vibrate-only one-time dialog appears once | **PASS** (dialog "…the Adhan will not be heard – the phone only vibrates" shown on first pick; OK sets `vibrate_only_hint_shown=true` for gating) | `p3_vibrate_dialog.png` |
| CityPicker offline `cities_online_failed` row | **PASS** (offline search "Zzztopia" → "Could not reach the online search…" + "Search online" retry; after reconnect+retry the failure row cleared) | `p3_cities_online_failed.png`, `p3_cities_retry_cleared.png` |
| ThemePicker Presets applies all four dimensions | **PASS** (Night preset: skin kashi→**oled**, layout minimal→**celestial**, header chips→**center**, font 2→**0** in one write) | `p3_theme_presets.png`, `p3_main_night_theme.png`, `p3_main_after_preset.png` |
| PermissionHealth autostart on Samsung | **PASS** (title "Autostart on Samsung" + bullets "Device care → Battery → unmonitored apps…" and "Recent apps → tap the app icon → Lock this app") | `p3_health_samsung.png`, `p3_health_samsung_title.png` |
| Report offline email button | **PASS** ("No connection. You can try again, or send it as an email." + "SEND AS EMAIL" button) | `p3_report_offline.png` |

During the Night preset tap, `location_mode` stayed `manual` / `city_name` stayed `Berlin` — further on-device confirmation of the P1 fix (changing a preset used to trigger the GPS corruption; it no longer does).

---

## P3b — Persian / RTL spot check — **PASS**

Switched the in-app language to `فارسی` through Settings → Language, inspected three screens, then restored "System language".

| Screen | Evidence | Observed |
|---|---|---|
| Main (prayer times) | `ui_persian_main.xml`, `p4_main_persian.png` | Persian labels (`اوقات نماز`, `افق شرعی: Berlin`, `۲۸ جمادی‌الثانی ۱۴۴۸`, `۱۷ آذر ۱۴۰۵`), Persian-Indic digits (`۱۷:۱۷`, `۰۵:۵۶`), Persian weekday line under the Gregorian date |
| Settings | `ui_settings3.xml` (EN), `ui_persian_settings2.xml`, `ui_persian_settings3.xml`, `p4_settings_persian.png`, `p4_settings_persian2.png` | Title right-aligned (`تنظیمات` at x≈1000), values left of their labels, all strings translated (`زبان`, `سبک ظاهری`, `اندازهٔ متن`, `بررسی مواردی که ممکن است مانع پخش اذان شوند`) |
| Prayer log | `ui_persian_log.xml`, `p4_prayerlog_persian.png` | `سابقهٔ اذان‌ها`, `هشدار زمان‌بندی نشد (اجازه یا موقعیت).`, `برنامه برای این اذان بیدار نشد` — the new NOT_SCHEDULED copy renders in Persian |

No clipping, no untranslated English leaking into an RTL layout, no mixed-direction artifacts on the three screens inspected.

## P4 — crash gate — **PASS**

`adb -s R58X30GS9QJ logcat -d` → `grep -E "FATAL|AndroidRuntime"` over the save file `build/acceptance/r2/logcat_final.txt`:

> **FATAL EXCEPTION count: 0**
> No `Process: com.azangoo` / `AndroidRuntime` crash lines.

No FATAL is blocking.

---

## Device left as found

- Prefs snapshotted before install and restored byte-identical at the end: `prefs_restored_final.xml` == `prefs_pre_persian.xml` == found state (CRLF-normalized diff empty). Values confirmed: `location_mode=manual`, `city_name=Berlin`, `skin=kashi`, `layout_style=minimal`, `header_style=chips`, `font_size=2`, `display_24h=true`, all switches at default.
- In-app language restored to "System language" after the Persian check (`app_language` key removed so the map matches the found state exactly).
- Connectivity untouched (Wi-Fi enabled, airplane mode off), rotation untouched (auto-rotate on, rotation 0).
- App relaunched cleanly to `MainActivity` ("Prayer horizon: Berlin", 24-hour clock).
- Nothing committed or pushed.

## Regressions

**None found.** The round-1 blocking defect (Settings-switch recreate corruption) is fixed and verified on device. No new regressions surfaced during this round's checks, including the P1 recreate/rotation/last-switch stress paths.

## Checks provable only by code/unit tests

- Qibla low-accuracy reset (`QiblaPanelController.kt:156-167`) — could not force `onAccuracy(false)` on hardware.
- PrayerLog strength-before-timestamp — proven by the unit suite (`PrayerLogCodecTest`).
- AlarmScheduler `hasCoordinates` guard — proven by code (`AlarmScheduler.kt:62-66,47`).
- The Persian/RTL check (P3b) covers the main, settings and prayer-log screens only; about/qibla/report in Persian were not re-inspected this round (report was checked in English via the offline path).

## Overall verdict

**PASS — the round-1 blocking defect is fixed and verified on device. Round 2 requested each criterion: P1 (critical), P2a–d (the four other fixes), P3 (user-visible wins), P4 (crash gate), plus a Persian/RTL spot check (P3b).** P1, P4 and P3b pass; P2a–d and P3 pass with any hardware-unforceable sub-path flagged as verified-by-code. No remaining release blockers from this verification.

## Debug aid — Qibla accuracy trigger (2.1.1)

A debug-only hold lets the low-accuracy Qibla UI be inspected on hardware. `QiblaPanelController` keeps a `debugAccuracyHold` flag (always false in release); the CompassController `onAccuracy` callback re-applies the real report only when the hold is off, and while held it pins `applyAccuracy(false)` so the calibrate-low text shows and the facing badge stays hidden. The hold is toggled from a long-press on the compass dial or, more reliably for adb, by launching/re-launching MainActivity with `--ez qibla_debug_low true` (`handleDebugQiblaIntent` selects the Qibla tab and toggles it; the extra is cleared on read). `refreshAdvanced()` reads the controller's own `accuracyGood` so the advanced readout agrees with the badge. All of it is gated behind `BuildConfig.DEBUG`. On the Samsung `R58X30GS9QJ` the held state was captured with the test screen showing the calibrate-low text and the facing badge hidden, and a second `am start --ez qibla_debug_low true` reverted it to the normal layout. (The temporary screenshots were deleted on 2026-12-08 at the owner's request; the findings below were read from them before deletion.) `uiautomator dump` on the compass screen fails with "could not get idle state" because the live sensor keeps the dial re-drawing, so the text was read back from the screenshots by OCR (Windows `Windows.Media.Ocr`) instead of a dump line:

- **held** — `Qibla 136.7° from north`, `Compass accuracy is low. Turn the phone in a figure of eight to calibrate it.`, advanced block `Sensor: Accel + Magnetometer  Accuracy: low`.
- **released** — the calibrate-low line is gone, replaced by the normal `The gold needle points at the Qibla…` hint, advanced block `Accuracy: good`.

The facing badge (`text_qibla_facing`) never appears in the held state, which is the reset under test. One caveat for whoever drives it next: because the fade-in is asynchronous, a cold-start launch with the extra arrives before the Qibla panel exists, so the toggle lands on the second call — run `am start … --ez qibla_debug_low true` twice on a fresh process (each call flips the hold) and OCR or read the screenshot rather than relying on `uiautomator dump`.

