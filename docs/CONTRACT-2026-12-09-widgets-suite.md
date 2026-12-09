# CONTRACT — Widget Suite, Theme Previews, Donate Placeholders (2026-12-09)

Binding contract for all agents. Read this file completely before writing code.
Controller owns all Gradle builds, device runs and commits.

## Global rules (non-negotiable)

- Build with framework `AppWidgetProvider` + `RemoteViews` + XML. No Glance, no new Gradle dependency.
- Do NOT run Gradle, do NOT commit, do NOT touch `app/build/**`.
- Every widget layout is inflated in the launcher process: use `@color/...` and `@drawable/...` only.
  NEVER use `?attr/` or `?android:attr/` inside `res/layout/widget_*.xml` or their drawables.
- `LargeTextLayoutTest`: no element may declare `android:textSize` together with a numeric
  `android:layout_height`. Use `wrap_content` (or `match_parent`/`0dp`+weight) plus `minHeight`.
- `TextReadabilityTest`: EVERY `TextView` in every layout must have its own `android:textColor`.
- `StringParityTest`: every key added to `values/strings.xml` must also exist in `values-fa/strings.xml`.
- App name only `azangoo` / «اذان‌گو» (ZWNJ). Persian text uses ZWNJ where the language needs it.
- Widget text views: `android:maxLines="1"` + `android:ellipsize="end"` unless the contract says otherwise.
- No silent catch: log with `android.util.Log.w` and ship a visible fallback.

## Files by owner (disjoint — do not edit another owner's file)

| Owner | Files |
|---|---|
| A | `widget/WidgetStyle.kt`, `widget/WidgetMath.kt`, `widget/WidgetPrefs.kt`, `app/src/test/kotlin/com/azangoo/adhan/widget/WidgetMathTest.kt` |
| B | `data/SettingsStore.kt`, `alarm/AlarmReceiver.kt`, `Intents.kt`, `res/values/strings.xml`, `res/values-fa/strings.xml` |
| C | `res/layout/widget_d01..d12*.xml`, `res/drawable/widget_*.xml` (new ones), `res/values/colors.xml`, `res/values-night/colors.xml` |
| D | `widget/WidgetRenderer.kt`, `widget/WidgetUpdater.kt` |
| E | `widget/NextPrayerWidgetProvider.kt`, `widget/SlimPrayerWidgetProvider.kt`, `widget/SquarePrayerWidgetProvider.kt`, `widget/FullPrayerWidgetProvider.kt`, `res/xml/*_widget_info.xml`, `AndroidManifest.xml` |
| F | `ui/WidgetPickerActivity.kt`, `res/layout/activity_widget_picker.xml`, `res/layout/item_widget_style.xml`, `ui/SettingsPanelController.kt` |
| G | `ui/ThemePickerActivity.kt`, `res/layout/item_preview_panel.xml`, `ui/DonateActivity.kt`, `res/layout/activity_donate.xml`, `data/DonationConfig.kt`, `data/donation/DonationManager.kt` |

## Existing APIs to reuse (verified, do not re-invent)

- `App.effectiveContext(context)` → localised `Context` for strings/digits.
- `App.locale()` → `Locale`.
- `ScheduleRepository.get(ctx)`: `zone(): ZoneId`, `countdown(now: LocalDateTime): NextPrayer?`
  with `NextPrayer(prayer: Prayer, at: LocalDateTime, duration: Duration)`,
  `positionLabel(ctx: Context): String`, `timesFor(date): PrayerTimes`.
- `PrayerTimes.timeOf(prayer: Prayer): LocalDateTime?`.
- `SettingsStore.get(ctx)`: `enabledPrayers: Set<Prayer>`, `hasCoordinates`, `onboardingDone`,
  `display24Hour: Boolean`, `showHijri: Boolean`, `hijriOffsetDays: Int`, `cityName`, `countryName`.
- `TimeFormat.civil(at: LocalDateTime, use12h: Boolean, locale: Locale): String`,
  `TimeFormat.number(value: Int, locale: Locale): String`.
- `JalaliDate.of(LocalDate)`, `PersianCalendarText.weekdayIndex(DayOfWeek)`,
  `PersianCalendarText.line(...)`, `HijriDate.of(date, offset)`, `HijriText.format(...)`,
  `HijriCalendarStore.get(ctx)?.hijriOf(date)`.
- `Intents.main(ctx)`, `Intents.qibla(ctx)`, `Intents.prayerLog(ctx)` already exist.
- `Prayer` enum: `FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA`; `Prayer.alarmOrder` excludes SUNRISE.
- Existing label resources: `fajr, sunrise, dhuhr, asr, maghrib, isha`, `none`, `not_set`,
  `next_day_tomorrow`, `all_prayers_disabled`, `weekday_1..7`, `jalali_month_1..12`,
  `hijri_month_1..12`, `jalali_with_year`, `hijri_with_year`, `app_name`.

## Decision (simplification, user-visible behaviour unchanged)

Widget style is stored **per provider type**, not per placed widget id. Tapping Apply in the
in-app gallery sets the default style for that size and repaints every placed widget of that size.
No per-`appWidgetId` override. This removes an entire preferences layer for no user-visible loss.

## Widget sizes → providers

| Provider class | Size | Default style | Styles offered |
|---|---|---|---|
| `NextPrayerWidgetProvider` | 4×2 (resizable) | `DEMO_1` | d01,d02,d05,d06,d07,d08,d09,d10,d11 |
| `SlimPrayerWidgetProvider` | 4×1 | `DEMO_3` | d03 |
| `SquarePrayerWidgetProvider` | 2×2 | `DEMO_4` | d04 |
| `FullPrayerWidgetProvider` | 4×3 | `DEMO_12` | d12 |

## EXACT strings to add (owner B — both files, same keys)

| key | en | fa |
|---|---|---|
| `widget_section` | Home-screen widget | ویجتِ صفحهٔ اصلی |
| `widget_picker_title` | Home-screen widget | ویجتِ صفحهٔ اصلی |
| `widget_picker_hint` | Tap a style to see it here, then apply. | روی هر طرح بزن تا همین‌جا ببینی‌اش، بعد اعمال کن. |
| `widget_preview_title` | Preview | پیش‌نمایش |
| `widget_apply` | Apply | اعمال |
| `widget_cancel` | Cancel | انصراف |
| `widget_active` | Active | فعال |
| `widget_mute_once` | Silence this adhan | این اذان را بی‌صدا کن |
| `widget_muted_once` | This adhan is silenced | این اذان بی‌صدا شده |
| `widget_refresh` | Refresh | تازه‌سازی |
| `widget_test_adhan` | Adhan test | تستِ اذان |
| `widget_prayer_log` | Prayer log | گزارشِ نماز |
| `widget_progress` | %1$d%% until %2$s | %1$d٪ تا %2$s |
| `widget_following` | Next: %1$s · %2$s | بعدی: %1$s · %2$s |
| `widget_previous` | Earlier | قبلی |
| `widget_next` | Next prayer | نمازِ بعدی |
| `widget_qibla` | Qibla | قبله‌نما |
| `widget_pin_hint` | Add it from your home screen's widget list | از فهرستِ ویجت‌های صفحهٔ اصلی اضافه کنید |
| `widget_style_d01` | Calm | آرام |
| `widget_style_d02` | Full day | تمامِ روز |
| `widget_style_d03` | Slim bar | نوارِ باریک |
| `widget_style_d04` | Square | مربعی |
| `widget_style_d05` | High contrast | کنتراستِ بالا |
| `widget_style_d06` | Glass | شیشه‌ای |
| `widget_style_d07` | Calendar | تقویم |
| `widget_style_d08` | Timeline | خطِ زمان |
| `widget_style_d09` | Controls | دکمه‌ها |
| `widget_style_d10` | Paper | کاغذی |
| `widget_style_d11` | Two prayers | دو وقت |
| `widget_style_d12` | Complete | کامل |
| `header_preview_hint` | See it here first, then apply. | اول همین‌جا ببین، بعد اعمال کن. |
| `donate_amount_50` | 50,000 Toman | ۵۰ هزار تومان |
| `donate_amount_100` | 100,000 Toman | ۱۰۰ هزار تومان |
| `donate_amount_hint` | Choosing an amount is not connected to a payment yet. | انتخابِ مبلغ هنوز به پرداخت وصل نیست. |

Existing keys to reuse (do not retranslate): `app_name`, `none`, `not_set`, `next_day_tomorrow`,
`all_prayers_disabled`, `fajr`, `sunrise`, `dhuhr`, `asr`, `maghrib`, `isha`, `back`,
`donate_title`, `donate_intro`, `donate_bottom_note`, `donate_offline`, `donate_thanks`,
`donate_not_connected`, `section_style`, `section_layout`.

Remove the key `donate_row` usage only where it refers to the link button; keep the key itself
(other code may use it) unless owner G confirms no other reference remains.

## New Intents (owner B)

```kotlin
const val ACTION_WIDGET_TOGGLE_MUTE = "com.azangoo.adhan.action.WIDGET_TOGGLE_MUTE"
const val ACTION_WIDGET_REFRESH = "com.azangoo.adhan.action.WIDGET_REFRESH"
const val ACTION_WIDGET_TEST_ADHAN = "com.azangoo.adhan.action.WIDGET_TEST_ADHAN"
```

Plus: `fun widgetAction(context, action, eventId: Int): Intent` targeting
`com.azangoo.adhan.widget.WidgetActionReceiver` (owner E creates that receiver; owner B only
writes the Intent builder and the constants).

## SettingsStore mute-once (owner B)

```kotlin
/** Epoch millis of the single upcoming adhan the user silenced from the widget; 0 = none. */
var mutedPrayerEpochMillis: Long
    get() = prefs.getLong(KEY_MUTED_PRAYER_AT, 0L)
    set(value) = prefs.edit().putLong(KEY_MUTED_PRAYER_AT, value).apply()
```
`private const val KEY_MUTED_PRAYER_AT = "muted_prayer_at"`.

`AlarmReceiver.onReceive`: after the `duplicate` claim and before the "dismissed today" check,
compare `settings.mutedPrayerEpochMillis` with `triggerAt` (both epoch millis). When equal and
`triggerAt != 0L`: clear the key, record
`PrayerLog.record(appContext, prayer, PrayerOutcome.SILENT, "muted_once")`,
call `AlarmScheduler.chainNext(appContext, LocalDateTime.now(zone))`,
`runCatching { WidgetUpdater.updateAll(appContext) }`, then `pendingResult.finish()` and return
(no sound, no notification).

## WidgetMath (owner A) — pure Kotlin, JVM-testable, no Android imports

```kotlin
package com.azangoo.adhan.widget

enum class SlotState { PAST, NEXT, UPCOMING }
data class StripCell(val prayer: Prayer, val at: LocalDateTime, val state: SlotState)

object WidgetMath {
    /** Five cells: FAJR, SUNRISE, DHUHR, MAGHRIB, ISHA. Only enabled prayers may be NEXT. */
    fun strip(times: PrayerTimes, enabled: Set<Prayer>, next: Prayer?, now: LocalDateTime): List<StripCell>
    /** 0..100, clamped. Null/late inputs give 0 or 100, never an exception. */
    fun percent(previous: LocalDateTime?, next: LocalDateTime?, now: LocalDateTime): Int
    /** True when [next] falls on a later calendar day than [today]. */
    fun isTomorrow(next: LocalDateTime?, today: LocalDate): Boolean
}
```

`strip`: a cell is `PAST` when `at <= now`, `NEXT` when `prayer == next`, else `UPCOMING`.
`percent`: `0` when either bound is null or `next <= previous`; `100` when `now >= next`;
otherwise `((now - previous) / (next - previous) * 100).toInt()` clamped `0..100`.

Tests must cover: normal mid-window value, exact boundaries, null previous, next before previous,
and tomorrow detection across midnight.

## WidgetStyle / WidgetPrefs (owner A)

Compile-order rule: these files must reference **no** `R.*` and **no** provider class, so Wave 1
builds before the layouts and receivers exist. Layout mapping lives in `WidgetRenderer` (owner D)
and component mapping in `WidgetUpdater` (owner D).

```kotlin
enum class WidgetProvider(val prefKey: String) { STANDARD, SLIM, SQUARE, FULL }

enum class WidgetStyle(val key: String, val provider: WidgetProvider) {
    DEMO_1("d01", WidgetProvider.STANDARD),
    DEMO_2("d02", WidgetProvider.STANDARD),
    DEMO_3("d03", WidgetProvider.SLIM),
    DEMO_4("d04", WidgetProvider.SQUARE),
    DEMO_5("d05", WidgetProvider.STANDARD),
    DEMO_6("d06", WidgetProvider.STANDARD),
    DEMO_7("d07", WidgetProvider.STANDARD),
    DEMO_8("d08", WidgetProvider.STANDARD),
    DEMO_9("d09", WidgetProvider.STANDARD),
    DEMO_10("d10", WidgetProvider.STANDARD),
    DEMO_11("d11", WidgetProvider.STANDARD),
    DEMO_12("d12", WidgetProvider.FULL);
    companion object {
        val STANDARD_CHOICES = listOf(DEMO_1, DEMO_2, DEMO_5, DEMO_6, DEMO_7, DEMO_8, DEMO_9, DEMO_10, DEMO_11)
        fun forProvider(p: WidgetProvider): List<WidgetStyle>
        fun defaultFor(p: WidgetProvider): WidgetStyle
        fun fromKey(key: String?): WidgetStyle?
    }
}
```

`WidgetPrefs`: `styleFor(provider): WidgetStyle` (reads `SharedPreferences("widget_prefs")`,
key = `provider.prefKey`, default `defaultFor`), `setStyle(provider, style)`.

## Exact layout view IDs (owners C and D must agree)

| layout file | required IDs |
|---|---|
| `widget_d01_calm.xml` | `widget_root, widget_date, widget_city, widget_kicker, widget_prayer, widget_time, widget_status, button_qibla, button_mute` |
| `widget_d02_strip.xml` | `widget_root, widget_date, widget_city, widget_prayer, widget_time, widget_next_day, button_qibla` + for each of fajr,sunrise,dhuhr,maghrib,isha: `cell_<name>` (TextView holding time) and `cell_<name>_label` (TextView holding name) |
| `widget_d03_slim.xml` | `widget_root, widget_prayer, widget_time, widget_caption, button_qibla` |
| `widget_d04_square.xml` | `widget_root, widget_kicker, widget_prayer, widget_time, widget_caption` |
| `widget_d05_contrast.xml` | `widget_root, widget_prayer, widget_time, widget_date, button_mute` |
| `widget_d06_glass.xml` | `widget_root, widget_prayer, widget_time, widget_caption, widget_progress, widget_progress_text` |
| `widget_d07_calendar.xml` | `widget_root, widget_weekday, widget_day_number, widget_month_year, widget_hijri, widget_prayer, widget_time, widget_following` |
| `widget_d08_timeline.xml` | `widget_root, widget_prayer, widget_time, widget_caption, widget_prev_time, widget_progress, widget_progress_text, button_refresh` |
| `widget_d09_controls.xml` | `widget_root, widget_prayer, widget_time, button_qibla, button_mute, button_test, button_log` |
| `widget_d10_paper.xml` | `widget_root, widget_date, widget_city, widget_kicker, widget_prayer, widget_time, widget_following, button_qibla` |
| `widget_d11_dual.xml` | `widget_root, widget_date, widget_city, widget_prev_label, widget_prev_time, widget_next_label, widget_next_time` |
| `widget_d12_full.xml` | `widget_root, widget_date, widget_city, widget_prayer, widget_time, widget_next_day, button_qibla, button_mute, button_log` + the same `cell_*` / `cell_*_label` pairs as d02 |

`widget_progress` is a `ProgressBar` with `android:max="100"`, `style` not used, and
`android:progressDrawable="@drawable/widget_progress"`; it must NOT declare `textSize`.

Root of every layout: `LinearLayout` id `widget_root`, `match_parent`/`match_parent`, padding 12dp,
`android:background="@drawable/<per-style bg>"`. That background drawable carries the rounded
corners + stroke.

## New drawables (owner C)

| file | shape |
|---|---|
| `widget_bg_teal.xml` | existing gradient look; reuse `@color/widget_bg_top`→`widget_bg_bottom`, 1dp `@color/widget_accent`, 20dp radius |
| `widget_bg_glass.xml` | solid `@color/widget_glass_fill`, 1dp `@color/widget_glass_border`, 20dp radius |
| `widget_bg_paper.xml` | solid `@color/widget_paper_bg`, 1dp `@color/widget_paper_border`, 20dp radius |
| `widget_bg_contrast.xml` | solid `@color/widget_hc_bg`, 2dp `@color/widget_hc_accent`, 18dp radius |
| `widget_time_box.xml` | solid `@color/widget_box_fill`, 1dp `@color/widget_accent`, 14dp radius |
| `widget_chip.xml` | solid `@color/widget_button_fill`, 1dp `@color/widget_button_border`, 10dp radius |
| `widget_cell.xml` | solid `@color/widget_cell_fill`, 10dp radius |
| `widget_cell_next.xml` | solid `@color/widget_cell_next_fill`, 1dp `@color/widget_accent`, 10dp radius |
| `widget_progress.xml` | `<layer-list>`: background `@color/widget_progress_track`, progress `@color/widget_accent`, both 4dp tall |

## New colors (owner C — both columns)

light: `widget_box_fill #2A0B3B36`, `widget_button_fill #22F2EFE6`, `widget_button_border #40F2EFE6`,
`widget_cell_fill #1AF2EFE6`, `widget_cell_next_fill #33D9B45C`, `widget_progress_track #33F2EFE6`,
`widget_glass_fill #B00A2A26`, `widget_glass_border #55D9B45C`, `widget_paper_bg #F6F1E6`,
`widget_paper_ink #1D3430`, `widget_paper_soft #5A6E69`, `widget_paper_border #D9C9A3`,
`widget_paper_accent #0E6E63`, `widget_hc_bg #0A0D0C`, `widget_hc_ink #FFFFFF`,
`widget_hc_accent #F4D06F`.

night: glass `#CC121A19` / border `#66D9B45C`; paper `#1F1D19` / ink `#F2ECE0` / soft `#B2A998`
/ border `#4A4335` / accent `#D9B45C`; the rest may reuse the light values except
`widget_cell_fill #1AFFFFFF`, `widget_progress_track #33FFFFFF`.

## Owner D — renderer

`WidgetRenderer.render(context: Context, style: WidgetStyle): RemoteViews` builds one RemoteViews
using `style.layoutRes` and fills it from a single `WidgetData` snapshot computed once per call:

```kotlin
private class WidgetData(
  val dateFull: String, val dateShort: String, val city: String, val hijri: String?,
  val configured: Boolean, val allDisabled: Boolean,
  val nextLabel: String, val nextTime: String, val nextTomorrow: Boolean,
  val prevLabel: String?, val prevTime: String?,
  val followingLabel: String?, val followingTime: String?,
  val weekday: String, val dayNumber: String, val monthYear: String,
  val strip: List<Pair<String, String>>, // label, time, in WidgetMath order
  val progress: Int, val nextMuted: Boolean
)
```

Rules:
- Any id absent from the chosen layout must be guarded: use `try { setTextViewText } catch` is NOT
  allowed; instead, each render function only sets the ids that its own layout declares.
- Buttons: `PendingIntent.getActivity` for qibla/log/main with request code
  `appWidgetId-less constant` (use `0x51`, `0x52`, `0x53`) and `FLAG_UPDATE_CURRENT or
  FLAG_IMMUTABLE`; mute/test/refresh use `PendingIntent.getBroadcast` to `WidgetActionReceiver`
  with request codes `0x61`, `0x62`, `0x63`.
- `widget_progress`: `views.setProgressBar(R.id.widget_progress, 100, data.progress, false)`.
- Mute button text: `widget_mute_once` when not muted, `widget_muted_once` when
  `data.nextMuted`. Prefer the *muted* label only when `next != null`.
- Unconfigured state: prayer = `none`, time = `''`, caption = `not_set · widget_pin_hint`
  (or `widget_open_hint` if that reads better in the layout). No exception, ever.

`WidgetUpdater` (owner D) keeps `updateAll(context)` and `buildViews(context` **plus**:
```kotlin
fun updateAll(context: Context)  // loops WidgetProvider.entries, repaints placed ids per provider
fun buildViews(context: Context, style: WidgetStyle): RemoteViews  // delegates to WidgetRenderer
fun buildFallback(context: Context): RemoteViews  // existing widget_next_prayer fallback card
```
Keep the existing `widget_next_prayer.xml` file untouched as the fallback.

## Owner E — receiver

`WidgetActionReceiver : BroadcastReceiver` handles the three `ACTION_WIDGET_*` actions:
- `ACTION_WIDGET_TOGGLE_MUTE`: read `ScheduleRepository.countdown(now)`; compute its epoch millis
  via `at.atZone(zone).toInstant().toEpochMilli()`; toggle `settings.mutedPrayerEpochMillis`
  between that value and `0L`; then `WidgetUpdater.updateAll(context)`.
- `ACTION_WIDGET_REFRESH`: `WidgetUpdater.updateAll(context)`.
- `ACTION_WIDGET_TEST_ADHAN`: start `AdhanService` for `next.prayer` when a next prayer exists
  (same call the alarm uses: `AdhanService.start(appContext, prayer, eventId)`); otherwise nothing.

Manifest: `exported="false"` for every receiver, each widget receiver with the
`android.appwidget.action.APPWIDGET_UPDATE` intent-filter and its own `meta-data`.

## Owner F — settings gallery

- Add a `valueRow(R.string.widget_section, "")` in `SettingsPanelController.build()` **before**
  `section(R.string.section_display)` rows? No: place it right after the display rows and before
  the health/log rows, so it sits with appearance. Open `WidgetPickerActivity`.
- `WidgetPickerActivity`: lists `WidgetStyle.STANDARD_CHOICES` (and a size selector row with the
  other three providers). Tapping a row shows an inline preview panel (`item_preview_panel.xml`)
  containing a real `RemoteViews` inflated with `AppWidgetHostView`? — **No**: use
  `WidgetRenderer` output applied via `RemoteViews.apply(context, parent)` into the panel container.
  Then `widget_apply` / `widget_cancel` buttons. Apply → `WidgetPrefs.setStyle`, `updateAll`,
  rebuild list. Cancel → hide panel, change nothing.

## Owner G — theme picker previews + donate

**ThemePicker**: `chooseLayout` and `chooseHeaderStyle` must NOT write to settings on first tap.
Tapping a row shows `item_preview_panel.xml` (same panel layout as owner F, reused) containing a
live `RemoteViews`-style preview: build it by inflating `R.layout.activity_main`'s `header_*`
section is too heavy — instead render a compact preview card
(`res/layout/preview_header_section.xml` created by G) that shows the chosen header arrangement
with today's real clock/Jalali/city strings and the current skin colours. Apply → write setting,
`onSkinChanged()`, `rebuild()`. Cancel → hide panel, nothing written.

**Donate**: `activity_donate.xml` loses `button_support`; gains `button_amount_50` and
`button_amount_100` (`wrap_content` + `minHeight="@dimen/button_height"`, text
`@string/donate_amount_50` / `_100`), plus `text_amount_hint` (`@string/donate_amount_hint`).
`DonateActivity` binds both buttons to a single `showStatus(R.string.donate_amount_hint)` —
no payment, no URL, no success claim. `DonationConfig.SUPPORT_URL` becomes blank and
`donationsReady()` returns false (keep the constant so nothing else breaks);
`DirectDonationManager` keeps its offline/blank guards.
