# Implementation Plan: Azangoo Home-Screen Widget Suite (All 12 Designs)

Date: 2026-12-09  
Status: Draft — awaiting owner decision on Architecture A vs B before any code edits.

## 1. Scope & Non-Negotiable Constraints

Implement all 12 approved widget concepts (Demos 1–12) on top of the existing `com.azangoo.adhan.widget` package while preserving every repository invariant:

- **Framework only**: `AppWidgetProvider` + `RemoteViews` + XML drawables/layouts. No Glance, no new Gradle dependencies, `minSdk 29` / `targetSdk 34`.
- **Zero battery wake-ups**: `android:updatePeriodMillis="0"` on every provider. Repaints happen only when `WidgetUpdater.updateAll(context)` is called (alarm re-arm, boot, clock/timezone change, city/settings change, or explicit user tap on Refresh / Mute).
- **Launcher-process safety**:
  - Never use `?attr/` theme tokens in any widget layout or drawable; use dedicated `@color/widget_*` resources in `values/colors.xml` and `values-night/colors.xml`.
  - Wrap every `RemoteViews` build in `runCatching` with a minimal safe fallback card so a widget bug can never crash the launcher.
- **Automated test gates**:
  - `LargeTextLayoutTest`: no XML element may declare `android:textSize` together with a fixed numeric `android:layout_height`. Always use `wrap_content` (or `minHeight` on clickable rows/buttons) with `maxLines="1"` + `ellipsize="end"`.
  - `StringParityTest`: every new string key must be added to both `values/strings.xml` and `values-fa/strings.xml` in the same wave.
  - Naming: only `azangoo` (Latin) and «اذان‌گو» (Persian with ZWNJ).
- **Backward compatibility**: keep `com.azangoo.adhan.widget.NextPrayerWidgetProvider` as the primary 4×2 provider class name so existing placed widgets never break on upgrade.
- **Honest platform limits**:
  - Demo 6 (glass): Android `RemoteViews` does not guarantee real backdrop blur across OEM launchers; ship a clean semi-transparent frosted tint with crisp border that looks consistent on all Android 10+ launchers.
  - Demo 8 (timeline) & Demo 6 progress bar: progress percentage updates on prayer transitions, app open, and manual Refresh tap (no 1-minute alarm).
  - Demo 1 countdown line: either static status («صدای اذان فعال» / «این وقت بی‌صدا») for guaranteed Persian digits, or `Chronometer` with `setCountDown(true)` (zero battery, but OEM launchers may render Latin digits). Default to static status unless owner opts into `Chronometer`.

---

## 2. Architectural Choice (Owner Decision Required)

| Aspect | Option A (Recommended): 4 Size Providers + Style Picker | Option B: 12 Separate Providers |
|---|---|---|
| Launcher widget list | 4 clean entries (`4×1`, `2×2`, `4×2`, `4×3`) | 12 separate entries under «اذان‌گو» |
| Switching style later | Long-press widget → Reconfigure (`reconfigurable`) | Delete widget and add a different one |
| Multiple styles at once | Supported (per `appWidgetId` in `WidgetPrefs`) | Supported |
| Manifest & boilerplate | 4 `<receiver>` entries + 1 lightweight `WidgetConfigActivity` | 12 `<receiver>` entries + 12 `appwidget-provider` XMLs |
| Best for elderly / everyday users | Much cleaner picker, no 12-item wall | Zero extra screen when adding |

**Recommendation**: **Option A**. Keeping the 4 sizes as distinct launcher entries (`4×1` = Demo 3, `2×2` = Demo 4, `4×2` = Demos 1, 2, 5, 6, 7, 8, 9, 10, 11 via `WidgetConfigActivity`, `4×3` = Demo 12) gives users all 12 designs without turning the Android widget drawer into a 12-item wall, and preserves `NextPrayerWidgetProvider` cleanly.

---

## 3. Shared Engine & State (Single Source of Truth)

All 12 designs read from one pure-Kotlin snapshot builder so prayer calculation, date formatting, tomorrow handling, and empty states never diverge:

1. **`WidgetSnapshot`** (`app/src/main/kotlin/com/azangoo/adhan/widget/WidgetSnapshot.kt`)
   - Pure data model + pure calculation helpers (unit-testable on JVM without Robolectric):
     - `dateLineFull`, `dateLineShort`, `weekday`, `jalaliDay`, `jalaliMonthYear`, `hijriLine`
     - `cityLabel`, `isConfigured`, `allPrayersDisabled`
     - `nextPrayer`: `Prayer?`, `nextLabel`, `nextTimeText`, `nextEpochMillis`, `isTomorrow`
     - `previousPrayer`: `Prayer?`, `prevLabel`, `prevTimeText`, `progressPercent` (`0..100`, clamped)
     - `followingLabel`, `followingTimeText` (e.g., Maghrib shown below Dhuhr in Demos 7, 8, 10)
     - `todayStrip`: ordered 5 entries (`FAJR, SUNRISE, DHUHR, MAGHRIB, ISHA`) with `(prayer, shortLabel, timeText, state: PAST | NEXT | UPCOMING)`
     - `nextOccurrenceMuted: Boolean`
2. **One-Occurrence Mute (`SettingsStore` + `AlarmReceiver`)**
   - Add one key in `SettingsStore`: `mutedNextPrayerEpochMillis: Long` (default `0L`).
   - Tapping the widget's Mute button toggles `mutedNextPrayerEpochMillis` between `next.epochMillis` and `0L`, then repaints all widgets.
   - In `AlarmReceiver`, when an Adhan alarm fires for `triggerAt`, if `settings.mutedNextPrayerEpochMillis == triggerAt`, clear the key, log a skipped/muted entry, re-arm the next alarm + repaint widgets, and do NOT play audio.
   - Safety benefit: muting from the home screen can never permanently silence future prayers by accident.
3. **Per-Widget Style Storage (`WidgetPrefs.kt`)**
   - Small `SharedPreferences` (`widget_prefs`) mapping `appWidgetId -> WidgetStyle` enum (`DEMO_1` .. `DEMO_12`), with sensible default per provider (`4×2` defaults to `DEMO_1`).
   - Cleaned up automatically in `onDeleted(context, appWidgetIds)`.
4. **Shared Actions (`Intents.kt` + `WidgetActionReceiver.kt` or provider `onReceive`)**
   - `Intents.main(ui)` → tap main card
   - `Intents.qibla(ui)` → Qibla button (Demos 1, 2, 3, 9, 10, 12)
   - `Intents.prayerLog(ui)` → Prayer Log button (Demos 9, 12)
   - `ACTION_WIDGET_TOGGLE_MUTE` → toggle one-occurrence mute (Demos 1, 5, 9, 12)
   - `ACTION_WIDGET_TEST_ADHAN` → trigger short Adhan preview or open sound preview safely (Demo 9)
   - `ACTION_WIDGET_REFRESH` → immediate `WidgetUpdater.updateAll` (Demo 8)
   - All `PendingIntent`s use distinct request codes (`appWidgetId * 16 + actionOffset`) and `FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE`.

---

## 4. Exact Mapping of All 12 Designs

| # | Name | Default Size | Layout XML | Key Features |
|---|---|---|---|---|
| 1 | Calm & Large-Text | 4×2 | `widget_d01_calm.xml` | Framed gold time box, Qibla + Mute-once buttons |
| 2 | Full 5-Prayer Strip | 4×2 | `widget_d02_strip.xml` | Next prayer + Qibla header, 5-column daily strip |
| 3 | Slim 1-Row Bar | 4×1 | `widget_d03_slim.xml` | Ultra-compact single row + Qibla shortcut |
| 4 | Square Clock Tile | 2×2 | `widget_d04_square.xml` | Centered giant time, sits beside app icons |
| 5 | High-Contrast Elderly | 4×2 | `widget_d05_contrast.xml` | Pure black + pure white/gold, full-width mute bar |
| 6 | Translucent Frosted | 4×2 | `widget_d06_glass.xml` | Semi-transparent dark tint + progress bar |
| 7 | Calendar-First | 4×2 | `widget_d07_calendar.xml` | Bold Jalali day badge + Hijri + next & following prayer |
| 8 | Prayer Timeline | 4×2 | `widget_d08_timeline.xml` | Prev → progress bar → Next + Refresh button |
| 9 | 4-Action Control Deck | 4×2 | `widget_d09_controls.xml` | Compact header + Qibla, Mute, Test Adhan, Prayer Log |
| 10 | Warm Parchment Light | 4×2 | `widget_d10_paper.xml` | Warm cream daylight / charcoal night + Qibla |
| 11 | Dual Current + Next | 4×2 | `widget_d11_dual.xml` | Side-by-side previous (dim) & next (gold) cards |
| 12 | Flagship All-in-One | 4×3 | `widget_d12_full.xml` | Big time + 5-prayer strip + Qibla, Mute, Log |

All 12 layouts share dedicated color tokens in `values/colors.xml` & `values-night/colors.xml` (`widget_bg_*`, `widget_surface`, `widget_surface_hi`, `widget_glass_*`, `widget_paper_*`, `widget_hc_*`) and shape drawables in `res/drawable/widget_*.xml`.

---

## 5. In-Settings Widget Gallery + In-Place Preview & Confirm (Widgets, Top Header Box, Countdown)

Per owner requirement (2026-12-09), **nothing applies silently on a single tap** in these pickers — the user sees a real live preview right in place and confirms before saving:

### 5.1 Home-Screen Widgets Inside Settings
- **Entry point**: Add a **Home-screen widgets** (`ویجتِ صفحهٔ اصلی`) section/entry inside `SettingsPanelController.kt` (opening either an inline expandable section or a dedicated `WidgetPickerActivity` reachable directly from Settings).
- **List of all 12 widgets**: Shows all 12 designs (Demos 1–12) grouped cleanly by size (`4×1`, `2×2`, `4×2`, `4×3`), marking whichever style is currently active.
- **In-place live preview on tap**:
  - Tapping any of the 12 widget rows opens/expands an **in-place preview panel** right on the same screen (or bottom sheet / inline card right below the tapped item) rendering the real widget layout XML populated with the user's current `WidgetSnapshot` data (today's date, real city, real next prayer, current Day/Night colors).
  - Preview shows two clear actions: **Confirm / Apply** (`اعمال`) and **Cancel** (`انصراف`).
  - Tapping **Cancel** or another widget switches/dismisses the preview without touching `SettingsStore`, `WidgetPrefs`, or placed widgets.
  - Tapping **Confirm / Apply** saves the selected style as the active/default widget style, calls `WidgetUpdater.updateAll(context)` so placed widgets update immediately, and if `AppWidgetManager.isRequestPinAppWidgetSupported` is true and no widget of that size is placed yet, offers pinning it to the home screen (`requestPinAppWidget`).

### 5.2 Top Header Box & Countdown Live Preview in `ThemePickerActivity`
- **Where**: `app/src/main/kotlin/com/azangoo/adhan/ui/ThemePickerActivity.kt` — inside the existing layout section covering:
  1. **Countdown / card layout** (`SettingsStore.LAYOUTS` → `settings.layoutStyle`, currently applied immediately in `chooseLayout`).
  2. **Top header box** (`SettingsStore.HEADER_STYLES` → `settings.headerStyle`: `HERO_CENTER`, `HERO_SPREAD`, `HERO_CHIPS`, `HERO_COLUMNS`, `HERO_TRIO`, `HERO_GLASS`, currently applied immediately in `chooseHeaderStyle`).
- **Behavior change (preview-then-confirm)**:
  - Tapping any **top header box** option or **countdown (`layoutStyle`)** option does **not** immediately write to `SettingsStore` or call `onSkinChanged()`.
  - Instead, it renders a **live in-place preview** right on `ThemePickerActivity` (using the real header/countdown layout & current theme colors with live/sample prayer data) along with **Apply** (`اعمال`) and **Cancel** (`انصراف`) buttons.
  - Only when the user taps **Apply** does it persist `settings.headerStyle` / `settings.layoutStyle`, call `(application as App).onSkinChanged()`, and update the checkmark.
  - Presets (`choosePreset`) and color skins (`chooseStyle`) keep their existing behavior unless the owner later asks to put them behind preview-and-confirm too.

### 5.3 Donate Screen Simplification (UI-Only Placeholders)
- **Where**: `app/src/main/kotlin/com/azangoo/adhan/ui/DonateActivity.kt`, `app/src/main/res/layout/activity_donate.xml`, `app/src/main/kotlin/com/azangoo/adhan/data/DonationConfig.kt`, `app/src/main/kotlin/com/azangoo/adhan/data/donation/DonationManager.kt`, `values/strings.xml`, `values-fa/strings.xml`.
- **Changes**:
  - Remove the current external donate link / single support-link button (`SUPPORT_URL` / Donito flow) from the donate screen and code.
  - Add two clean buttons to `activity_donate.xml`: **۵۰ هزار تومان** (`50,000 Toman`) and **۱۰۰ هزار تومان** (`100,000 Toman`), obeying `LargeTextLayoutTest` (`wrap_content` height + `minHeight="@dimen/button_height"`).
  - **No payment or click logic for now**: keep both buttons strictly UI-only (no billing SDK, no external URL, no fake success message) until the owner specifies the payment backend later.
  - Keep `StringParityTest` green by adding both button labels in English and Persian.

---

## 6. Phased Execution & Subagent Team Split

Per global delegation rules: disjoint file sets per agent, one shared contract on disk, one read-only reviewer per wave, and all Gradle builds / device runs executed solely by the controller.

### Wave 1 — Core Engine, Mute-Once & Unit Tests
- **Agent 1A (Engine)**: `WidgetStyle.kt`, `WidgetPrefs.kt`, `WidgetSnapshot.kt`, `WidgetUpdater.kt` refactor to dispatch by `WidgetStyle`.
- **Agent 1B (Mute-once & Intents)**: `SettingsStore.kt` (`mutedNextPrayerEpochMillis`), `AlarmReceiver.kt` (skip muted occurrence & clear), `Intents.kt` (widget action constants).
- **Agent 1C (Tests)**: JVM unit tests (`WidgetSnapshotTest.kt`, `WidgetMuteTest.kt`) covering normal, tomorrow rollover, unconfigured, all-disabled, progress clamping, and one-occurrence mute reset.
- **Reviewer 1R (read-only)**: review Wave 1 diff.
- **Controller gate**: `:app:testDebugUnitTest`.

### Wave 2 — Resources & Layouts for Demos 1–6
- **Agent 2A (Colors, Drawables, Strings)**: `values/colors.xml`, `values-night/colors.xml`, `values/strings.xml`, `values-fa/strings.xml`, `res/drawable/widget_*.xml`.
- **Agent 2B (Layouts 1–6)**: `widget_d01_calm.xml` .. `widget_d06_glass.xml`.
- **Reviewer 2R (read-only)**: check `LargeTextLayoutTest` compliance, no `?attr/`, RTL/start-end attributes, ZWNJ & string parity.
- **Controller gate**: `:app:testDebugUnitTest` (exercises `LargeTextLayoutTest` + `StringParityTest`).

### Wave 3 — Layouts for Demos 7–12 & Renderers
- **Agent 3A (Layouts 7–12)**: `widget_d07_calendar.xml` .. `widget_d12_full.xml`.
- **Agent 3B (Renderers)**: `WidgetRenderer.kt` binding `WidgetSnapshot` → `RemoteViews` for all 12 styles + action `PendingIntent`s (plus a shared view-binder helper usable inside the in-app preview).
- **Reviewer 3R (read-only)**: verify every view ID exists in its XML, every button has a valid `PendingIntent`, no silent catch blocks.
- **Controller gate**: `:app:testDebugUnitTest`.

### Wave 4 — Providers, Settings Widget Gallery, ThemePicker Previews & Manifest Wiring
- **Agent 4A (Providers & Manifest)**: `NextPrayerWidgetProvider.kt` (4×2), `SlimPrayerWidgetProvider.kt` (4×1), `SquarePrayerWidgetProvider.kt` (2×2), `FullPrayerWidgetProvider.kt` (4×3), `res/xml/*_widget_info.xml`, `AndroidManifest.xml`.
- **Agent 4B (Settings Widget Gallery + Preview/Confirm)**: wire Settings entry in `SettingsPanelController.kt` + `WidgetConfigActivity.kt` / `WidgetPickerActivity.kt` with live in-place preview and **Apply / Cancel** confirmation (and `requestPinAppWidget` support).
- **Agent 4C (`ThemePickerActivity` Preview/Confirm)**: add in-place live preview + **Apply / Cancel** confirmation for both **top header box** (`HEADER_STYLES`) and **countdown / layout** (`LAYOUTS`) inside `ThemePickerActivity.kt` (and any companion preview layout XML).
- **Agent 4D (Donate Screen UI-Only Update)**: remove current external donate link flow (`SUPPORT_URL` / Donito) and replace with two UI-only buttons (`۵۰ هزار تومان` / `۱۰۰ هزار تومان`, no payment logic) in `DonateActivity.kt`, `activity_donate.xml`, `DonationConfig.kt`, `DonationManager.kt`, and both `strings.xml` files.
- **Reviewer 4R (read-only)**: check manifest security (`exported="false"` on action receiver / proper widget intent filters), `onDeleted` cleanup, upgrade safety, `LargeTextLayoutTest` & `StringParityTest`, verify nothing mutates `SettingsStore` before **Apply** is tapped, and verify no donate URL or payment logic remains on the two placeholder buttons.
- **Controller gate**: `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleRelease`.

### Wave 5 — Device Verification (Controller Only)
- Install release/debug build cleanly (verify single app version on device via `pm list users` & `pm list packages`).
- Verify **in-app previews**:
  - In Settings → Widgets: tap multiple widgets, confirm in-place preview renders live data, verify Cancel changes nothing, verify Apply updates the placed widget (and pin flow works).
  - In Theme Picker: tap Top Header Box styles and Countdown layouts, confirm in-place preview renders live, verify Cancel changes nothing, verify Apply updates the main screen.
- Place widgets on home screen; verify:
  - Persian & English locales, Day & Night themes, Largest font-size setting (no clipped/overflowed boxes).
  - Tap Qibla, Prayer Log, Mute-once toggle (and verify UI updates immediately without opening app), Refresh.
  - Verify mute-once skips only the muted occurrence and does not disable future prayers.

---

## 7. Risks & Rollback

- **APK size**: 12 XML layouts + ~10 shape drawables add <40 KB to the APK (negligible).
- **Maintenance surface**: mitigated by `WidgetSnapshot` (single calculation path) — business logic lives in one file, while layouts stay declarative XML.
- **Rollback**: all new code is isolated under `com.azangoo.adhan.widget` plus one `SettingsStore` key; reverting leaves `NextPrayerWidgetProvider` intact.
