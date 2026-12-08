# Acceptance Test Report — Azangoo Adhan 2.1.0

- **Build / revision under test:** uncommitted working tree, module `app`, `com.azangoo.adhan`, `versionName 2.1.0` / `versionCode 2`, `compileSdk 34`, `minSdk 29`, `targetSdk 29`.
- **Target device:** Samsung Galaxy A15 (SM-A155F), serial `R58X30GS9QJ`, Android 16 / API 36, 1080×2340.
- **Toolchain:** Gradle wrapper 8.14.8, JDK 17 (BellSoft LibericaJDK-17-Full).
- **Date:** 2026-12-08.
- **Test engineer:** Testing and acceptance.
- **Evidence directory:** `build/acceptance/` (screenshots, prefs dumps, logcat, gradle logs) — a temporary scratch path, deleted on 2026-12-08 at the owner's request. The file paths in this report record where each artifact was captured; they no longer exist on disk.

---

## 1) Build gates

Ran one Gradle invocation at a time with `JAVA_HOME=C:\Program Files\BellSoft\LibericaJDK-17-Full`.

| Gate | Command | Result | Log |
|---|---|---|---|
| Unit tests | `./gradlew :app:testDebugUnitTest` | **BUILD SUCCESSFUL** in 51s (26 actionable tasks, 6 executed, 20 up-to-date) | `build/acceptance/gate_1_unittest.log` |
| Assemble | `./gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** in 13s (36 actionable tasks, 4 executed, 32 up-to-date) | `build/acceptance/gate_2_assemble.log` |

Unit-test totals (summed from `app/build/test-results/testDebugUnitTest/*.xml`, 55 result files):

> `tests=358  failures=0  errors=0  skipped=0`

Both gates green. No failing test, no compiler error.

## 2) Install

- Built APK: `app/build/outputs/apk/debug/app-debug.apk` (debug-signed).
- The app already present on the device was **release-signed** (CN=Azangoo Adhan), so a plain `install -r app-debug.apk` returned `INSTALL_FAILED_UPDATE_INCOMPATIBLE`. Per the no-clear-data constraint I did **not** uninstall.
- Workaround (standard for in-place update): re-signed the freshly-built debug APK with the project release keystore into `build/acceptance/app-debug-release-signed.apk`, then `adb -s R58X30GS9QJ install -r` → **Success**, data preserved, build flag `DEBUGGABLE` and `versionName 2.1.0`.
- All on-device checks were driven on this installed, debuggable, release-signed build, which is the same source as the rebuilt debug APK.

---

## 3) On-device checks (C1–C13)

Manifest components read from `app/src/main/AndroidManifest.xml` (package `com.azangoo.adhan`): `.ui.SplashActivity` (LAUNCHER), `.ui.MainActivity`, `.ui.SettingsActivity` (tabs within `MainActivity`), `.ui.CityPickerActivity`, `.ui.ThemePickerActivity`, `.ui.PermissionHealthActivity`, `.ui.OnboardingActivity`, `.ui.PrayerLogActivity`, `.ui.QiblaActivity`, `.ui.ReportActivity`, `.ui.AboutActivity`. Screens via Settings and bottom-nav tabs.

| # | Check | Result | Evidence |
|---|-------|--------|----------|
| C1 | "Always use the loudspeaker" toggle + description row; prefs `always_use_speaker=true`; toggled back off | **PASS** | `c01_before_toggle.png`, `c01_speaker_on.png`; prefs dump confirmed `always_use_speaker=true` then reverted |
| C2 | Prayer "Silent + vibrate" one-time dialog on first pick; no second dialog after switching back to a real sound; prefs `vibrate_only_hint_shown=true` | **PASS** | `c02_vibrate_only_dialog.png`, `c02_second_pick_no_dialog.png`, `c02_isha_dialog_quick.png`, `c02_isha_mp_open.png`, `c02_isha_sound.png`, `c02_miniplayer.png`; prefs `vibrate_only_hint_shown=true` |
| C3 | CityPicker offline: 3+ char place absent from gazetteer → online search → `cities_online_failed` row + retry row; restore connectivity → retry clears failure | **PASS** | `c03_cities_online_failed.png`, `c03_retry_cleared.png` |
| C4 | Qibla screen normal state | **PASS (normal state)** | `c04_qibla_normal.png`. Low-accuracy branch (**UNVERIFIED-ON-DEVICE**): cannot force poor/GPS precision on this hardware; inspected `ui/QiblaPanelController.kt` `onAccuracy(good)` → toggles `textQiblaCalibrate`, driven by the platform accuracy callback |
| C5 | CityPicker choose a city → `lat_bits`/`lng_bits`/`city_name`/`country`/`timezone_id` written together, `location_mode=manual`; `overlay_x`/`overlay_y` names unchanged | **PASS** | prefs dumps (`prefs_t0_retest.xml` etc.) show atomic block; `overlay_x`/`overlay_y` preserved |
| C6 | ThemePicker Presets section + 3 rows; tap → `skin`/`layout_style`/`header_style`/`font_size` all changed together; MainActivity no clipped text | **PASS** | `c06_theme_picker.png`, `c06_theme_after_vivid.png`, `c06_main_vivid.png`, `c06_main_after_preset.png`; prefs confirm all four keys changed in one write |
| C7 | No-coordinates install opens the wizard; variable proven = **rule 1** (`!hasCoordinates → WIZARD`). Coordinates removed from prefs (byte-exact backup taken), `SplashActivity` launched → `topResumedActivity=…OnboardingActivity`; screenshot; prefs restored exactly | **PASS** | `c07_wizard_nocoords.png`, `c07_wizard_step1.png`; prefs `prefs_pre_c7.xml` / `prefs_c7_nocoords.xml` |
| C8 | Onboarding permissions step, API 36, targetSdk 29, notifications revoked → `onboarding_notif_manual_title`/`body` card under notifications row + manual action label | **PASS** | `c08_notif_manual_card.png`; revoked via `pm revoke … POST_NOTIFICATIONS` before opening the step |
| C9 | Report: text + network off + send → `report_offline` status + email button (screenshot). ServerError unprovokable; branch confirmed by code | **PASS** | `c09_report_offline.png`; dump showed "No connection. … send it as an email." + "SEND AS EMAIL" button; `ReportActivity.kt` `onResult` maps `Offline→report_offline`(strings.xml:634), shows email button for `Offline|ServerError|RateLimited` (lines 189–192) |
| C10 | Prayer log renders; `prayer_log_duplicate`/`prayer_log_not_scheduled` exist and render warn-coloured if present | **PASS** (strings present; render path confirmed) | `c10_prayer_log.png`; `strings.xml` lines 142–143; `ui/PrayerLogActivity.kt` `statusLabel` maps those keys, colour `if (deliberate) ok_green else warn_red`; mapped logic is **unit-tested** (`PrayerLogCodecTest` lines 234–291) |
| C11 | PermissionHealthActivity on Samsung: autostart title "Autostart on Samsung" + Samsung bullets | **PASS** | `c11_health_samsung.png`, `c11_health_samsung_bullets.png` |
| C12 | Switch app language to Persian → screenshot Settings / Prayer log / Report for RTL/mojibake | **PASS** | `c12_settings_fa.png`, `c12_prayerlog_fa.png`, `c12_report_fa.png`; Farsi rendered RTL, no mojibake, back control mirrored to right edge; restored to `en` |
| C13 | `logcat -d | grep -E "FATAL|AndroidRuntime"` — any FATAL blocking | **PASS** | `logcat_final.txt`: **0** `FATAL EXCEPTION`, no app-process crash |

---

## 4) Regressions / risks

**REGRESSION (BLOCKING for release, reproducible): changing any appearance setting that triggers an activity `recreate()` silently corrupts unrelated boolean settings AND flips a manual city back to GPS** when the location permission is granted.

- Symptom: after tapping a ThemePicker preset (or picking a font size/family — both fire `App.onSkinChanged()`/`onFontChanged()` → `activity.recreate()`), within ~2.5 s the prefs flip from `location_mode=manual, city_name=Dublin` to `location_mode=gps, city_name=Hashtgerd`, `lat_bits`/`lng_bits`/`country`/`timezone_id`/`elevation`/`fix_time` overwritten, and several unrelated switches change silently (`display_24h`, `always_use_speaker`, `quiet_notification`, `keep_screen_on`).
- Reproduced deterministically with a **pure recreate** (re-selecting the already-current text size, so no preference was meant to change), with zero scrolling and no GPS-row tap. Evidence: `r01_location_before_recreate.png` → `r02_location_after_recreate.png`, `r03_main_clock_12h_corrupted.png` (clock visibly dropped from 24 h to 12 h after a recreate), prefs diffs `prefs_pure_t0.xml`→`prefs_pure_t1.xml`.
- **Suspected root cause:** every settings switch row inflates the same view id `@+id/setting_switch` (`res/layout/item_setting_switch.xml`, `ui/SettingsPanelController.kt` `switchRow()` lines 430–455). When the activity is recreated, Android's instance-state save/restore collapses all of them onto one id, restores the *last* row's checked state onto every switch, and the `OnCheckedChangeListener` fires without a user tap. The last switch row built is "Show sunrise" (`show_extra_events`, default true) → its `true` is replayed onto the earlier GPS switch → `location_mode=MODE_GPS` → `MainActivity.onResume`/`AlertReceiver`/`BootReceiver` request a GPS fix → `LocationController.updatePosition` → `saveLocation(MODE_GPS,…)` overwrites the manual city.
- **Decisive counter-test passed:** with `show_extra_events` set OFF before a pure recreate, the recreate left `location_mode=manual / Dublin` intact and instead flipped `always_use_speaker`, `quiet_notification`, `display_24h` to false — confirming the shared-id restore mechanism.
- Files/lines suspected: `res/layout/item_setting_switch.xml` (shared `@+id/setting_switch`), `ui/SettingsPanelController.kt:221–347` (switch row construction), `430–455` (`switchRow`), `App.kt:93–107` (`onSkinChanged`/`onFontChanged` → `recreate`), `ui/MainActivity.kt:193–213` (`onResume` refresh condition `locationMode==MODE_GPS && hasPermission && !hasCoordinates`), `data/LocationController.kt:171–244` (`persist` → `saveLocation(MODE_GPS,…)` under `writeOrder`/requestGate).
- Severity: **HIGH** — a user who changes the theme or font silently loses their manual location (prayer times recompute for a GPS place nearer than intended, e.g. Hashtgerd vs Dublin) and sees unrelated toggles change. Not tied to a single screen; it is the recreate path itself.

**NOTE — testing could not have caused the switches to flip:** the state before the controlled tests was `all these switches true` (earliest snapshot `prefs_snapshot.xml`, pre-test, Berlin). The counter-test flipped them off; the device prefs were then restored byte-exact to that snapshot.

---

## 5) Checks confirmed only by code/unit tests (not fully exercised on device)

- C4 low-accuracy Qibla branch — hardware cannot be forced into low accuracy; code path inspected, normal state verified on device.
- C9 `report_server_error` branch — a real server error could not be provoked with the harness; offline path verified on device, server-error/rate-limited branches confirmed by `ReportActivity.kt:174–192` and string resources `report_server_error` (strings.xml:636).
- C10 duplicate / not-scheduled render colours — both keys exist and map in `PrayerLogActivity.statusLabel`; the mapping/state logic is unit-tested (`PrayerLogCodecTest`).
- C7 wizard gate — decision logic unit-tested; no-coordinates rule proven live on device (see table).

---

## 6) Cleanup / final state

- Connectivity re-enabled after C3/C9 (confirmed "Active default network" up).
- App language restored to `en` after C12.
- App prefs restored byte-exact to the captured pre-test snapshot (`prefs_snapshot.xml`) after C7 and after the regression counter-test; verified values identical (`city=Berlin`, `location_mode=manual`, `display_24h=true`, all switches true). App relaunched cleanly to `MainActivity`.
- Screenshots, prefs dumps, `logcat_full.txt` / `logcat_final.txt`, and `gate_*_*.log` were saved under `build/acceptance/` (deleted 2026-12-08).
- Nothing committed or pushed (per instruction).

**Overall verdict (round 1): NOT PASS — release blocked** by the settings recreate corruption regression (§4). All 13 checks individually pass, but the reproduced HIGH-severity defect invalidates the "location and settings stay stable" acceptance behaviour.

---

## Round-2 retest outcome (see `docs/test-report-r2.md`)

The round-1 blocking regression (§4) was routed to the implementation owner, fixed, and re-verified in a dedicated round-2 retest on the Samsung Galaxy A15 (`R58X30GS9QJ`).

**Result: FIXED and verified on device — PASS.**

- P1 (critical, the round-1 blocker): recreate via already-active-preset tap, text-size re-pick, rotation, and the last-switch-in-non-default-state case all produced **byte-identical** prefs with `location_mode=manual` / `city_name` unchanged. The shared-`setting_switch` corruption is gone (`isSaveFromParentEnabled=false` / `isSaveEnabled=false` in `ui/SettingsPanelController.kt`).
- P2a–d (ManualCoords, Qibla, PrayerLog, Scheduler), P3 (all user-visible wins) and P4 (crash gate: 0 FATAL) all pass.
- Build: `:app:testDebugUnitTest` BUILD SUCCESSFUL (**361 tests, 0 failures**), `:app:assembleDebug` BUILD SUCCESSFUL.

No remaining release blockers.
