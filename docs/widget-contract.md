# Home-screen widget contract (next prayer + today's date)

Feature: a home-screen AppWidget for azangoo showing the next prayer and its time, plus today's
Jalali date (and optionally Hijri). Tapping it opens the app. No live per-minute countdown - the
widget repaints only when the alarm layer re-arms (see "Refresh" below), so a low-end phone is not
woken every minute.

Everything below is a decision already made from repository evidence. Do not re-decide it.

## Rules that apply to this task

- Build with framework `AppWidgetProvider` + `RemoteViews`. No Glance, no new dependency.
- Layout must live in `res/layout/` and obey `LargeTextLayoutTest`: no element may declare
  `android:textSize` AND a fixed numeric `android:layout_height`. Use `wrap_content`; every text
  view gets `android:maxLines="1"` and `android:ellipsize="end"` so a big font step clips with an
  ellipsis instead of overflowing the 2-cell box.
- Never use `?attr/` in a RemoteViews layout (theme attrs do not resolve reliably in the launcher
  process). Reference `@color/...` resources only.
- Strings go in `values/strings.xml` and `values-fa/strings.xml`; `StringParityTest` requires the
  same keys in both files, so add each new key to both in the same edit.
- App name forms: `azangoo` (Latin) and «اذانگو» (Persian, ZWNJ) only. New Persian text must use
  the ZWNJ where the language needs it.
- Do NOT run Gradle or any build. Do NOT commit. The controller builds and commits.

## 1. Resources

### `app/src/main/res/xml/next_prayer_widget_info.xml` (new)

```xml
<?xml version="1.0" encoding="utf-8"?>
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:initialLayout="@layout/widget_next_prayer"
    android:minWidth="250dp"
    android:minHeight="110dp"
    android:targetCellWidth="4"
    android:targetCellHeight="2"
    android:resizeMode="horizontal|vertical"
    android:widgetCategory="home_screen"
    android:updatePeriodMillis="0"
    android:description="@string/widget_description" />
```

`updatePeriodMillis="0"`: the app pushes updates itself; a periodic wake-up would only burn battery.

### `app/src/main/res/drawable/widget_background.xml` (new)

Rounded rectangle, 20dp corners, vertical gradient `@color/widget_bg_top` -> `@color/widget_bg_bottom`,
1dp stroke `@color/widget_accent`.

### Colors

Add to `res/values/colors.xml`:
```xml
<!-- Home-screen widget. Dedicated names: a RemoteViews layout cannot read ?attr/ tokens, and the
     widget keeps the brand teal in every in-app skin. -->
<color name="widget_bg_top">#0E6E63</color>
<color name="widget_bg_bottom">#084A43</color>
<color name="widget_ink">#F2EFE6</color>
<color name="widget_accent">#D9B45C</color>
<color name="widget_ink_soft">#D8E4E0</color>
```
Add to `res/values-night/colors.xml`:
```xml
<color name="widget_bg_top">#1B2C29</color>
<color name="widget_bg_bottom">#0E1413</color>
<color name="widget_ink">#E8E6DE</color>
<color name="widget_accent">#D9B45C</color>
<color name="widget_ink_soft">#9DAFAA</color>
```

### `app/src/main/res/layout/widget_next_prayer.xml` (new)

```xml
<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/widget_root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical"
    android:padding="12dp"
    android:background="@drawable/widget_background">

    <TextView
        android:id="@+id/widget_date"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:maxLines="1"
        android:ellipsize="end"
        android:textSize="13sp"
        android:textColor="@color/widget_ink_soft"
        android:text="@string/app_name" />

    <TextView
        android:id="@+id/widget_prayer"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="4dp"
        android:maxLines="1"
        android:ellipsize="end"
        android:textStyle="bold"
        android:textSize="17sp"
        android:textColor="@color/widget_ink"
        android:text="@string/none" />

    <TextView
        android:id="@+id/widget_time"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:maxLines="1"
        android:ellipsize="end"
        android:textStyle="bold"
        android:textSize="26sp"
        android:textColor="@color/widget_accent" />

    <TextView
        android:id="@+id/widget_caption"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="2dp"
        android:maxLines="1"
        android:ellipsize="end"
        android:textSize="12sp"
        android:textColor="@color/widget_ink_soft" />
</LinearLayout>
```

Use a fixed `lineSpacingExtra` of 0; do not add weights. Total natural height must stay under
~106dp at the system default font.

### Strings (add to BOTH files)

| key | en | fa |
|---|---|---|
| `widget_description` | Next prayer and today's date | وقت نماز بعدی و تاریخ امروز |
| `widget_open_hint` | Tap to open | برای باز کردن، لمس کنید |

Existing keys to reuse (do NOT retranslate): `app_name`, `none`, `not_set`, `next_day_tomorrow`,
`fajr`, `sunrise`, `dhuhr`, `asr`, `maghrib`, `isha`, `all_prayers_disabled`,
`jalali_with_year`, `hijri_with_year`, `jalali_month_1..12`, `hijri_month_1..12`, `weekday_1..7`.

## 2. `app/src/main/kotlin/com/azangoo/adhan/widget/NextPrayerWidgetProvider.kt` (new)

`class NextPrayerWidgetProvider : AppWidgetProvider()` overriding:
- `onUpdate(context, manager, ids)` -> `manager.updateAppWidget(ids, WidgetUpdater.buildViews(context))`
- `onAppWidgetOptionsChanged(...)` -> same single-widget update, so a resize repaints.

No other logic in the provider.

## 3. `app/src/main/kotlin/com/azangoo/adhan/widget/WidgetUpdater.kt` (new)

```kotlin
object WidgetUpdater {
    fun updateAll(context: Context) { ... }
    fun buildViews(context: Context): RemoteViews { ... }
}
```

`updateAll`: get `AppWidgetManager`, `getAppWidgetIds(ComponentName(appContext, NextPrayerWidgetProvider::class.java))`,
return early when empty, build once, one `updateAppWidget(ids, views)`.

`buildViews(context)` must:

1. `val appContext = context.applicationContext`
2. `val ui = App.effectiveContext(appContext)` - localized strings/digits, same as the notification path.
3. `val schedule = ScheduleRepository.get(appContext)`; `val zone = schedule.zone()`;
   `val today = LocalDate.now(zone)`; `val locale = App.locale()`.
4. Date line: `weekday` from `PersianCalendarText.weekdayIndex(today.dayOfWeek)` indexing
   `WEEKDAY_RES` (weekday_1..7, Saturday first), then `"$weekday · $jalali"` where `jalali` =
   `PersianCalendarText.line(JalaliDate.of(today), JALALI_MONTH_RES strings, ui.getString(R.string.jalali_with_year), TimeFormat.number(...day, locale), TimeFormat.number(...year, locale))`.
   When `SettingsStore.get(appContext).showHijri`, append `" · $hijri"` built the same way with
   `HijriCalendarStore.get(appContext)?.hijriOf(today) ?: HijriDate.of(today, settings.hijriOffsetDays)`,
   `HIJRI_MONTH_RES`, `R.string.hijri_with_year`.
5. Prayer + time: `val next = schedule.countdown(LocalDateTime.now(zone))`.
   - `next == null` -> prayer text `ui.getString(R.string.all_prayers_disabled)`, time text `""`.
   - else prayer text = label res for `next.prayer`; time text =
     `TimeFormat.civil(next.at, !settings.display24Hour, locale)`.
6. Caption: `schedule.positionLabel(ui)`; when `next != null && next.at.toLocalDate().isAfter(today)`
   append `" · ${ui.getString(R.string.next_day_tomorrow)}"`.
7. Empty state: when `!settings.onboardingDone || !settings.hasCoordinates`, prayer text =
   `ui.getString(R.string.none)`, time text `""`, caption = `"${ui.getString(R.string.not_set)} · ${ui.getString(R.string.widget_open_hint)}"`.
   The date line still renders (it needs no position).
8. Click: `PendingIntent.getActivity(appContext, 0, Intents.main(ui), FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE)`
   set on `R.id/widget_root`.
9. Wrap the whole body in `runCatching { ... }` and on failure still return a RemoteViews with the
   layout and `app_name` in the date slot - a widget must never throw in the launcher's process.
   Do not swallow silently: `android.util.Log.w("WidgetUpdater", "...", it)`.

Month/weekday resource arrays (private in this file, mirroring `MainActivity`'s companion):
`WEEKDAY_RES`, `JALALI_MONTH_RES` (12), `HIJRI_MONTH_RES` (12).

Imports available in the project: `com.azangoo.adhan.App`, `Intents`, `R`,
`core.{JalaliDate, PersianCalendarText, HijriText, HijriDate}`, `data.{ScheduleRepository, SettingsStore, HijriCalendarStore}`,
`util.TimeFormat`.

## 4. Manifest

Inside `<application>`, after the existing receivers:

```xml
<receiver
    android:name=".widget.NextPrayerWidgetProvider"
    android:label="@string/widget_description"
    android:exported="false">
    <intent-filter>
        <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
    </intent-filter>
    <meta-data
        android:name="android.appwidget.provider"
        android:resource="@xml/next_prayer_widget_info" />
</receiver>
```

## 5. Refresh (controller does this, not the agent)

`AlarmScheduler.rescheduleAll` and `AlarmScheduler.chainNext` end with
`WidgetUpdater.updateAll(appContext)`. That one hook covers boot, clock change, settings change,
city change, onboarding, startup and every adhan delivery, because every one of those already calls
one of those two methods.

## Acceptance

- Widget layout has no `textSize` + fixed `layout_height` pair (LargeTextLayoutTest).
- Both string files contain the two new keys (StringParityTest).
- Persian text uses ZWNJ where needed.
- No `?attr/` in the layout or drawable.
