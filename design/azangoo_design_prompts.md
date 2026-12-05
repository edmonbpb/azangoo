# پرامپت‌های کامل پیاده‌سازی و طراحی برای ۳ کانسپت آذان‌گو (Azangoo v2.1 → v3.0)

این فایل شامل **پرامپت‌های کامل و آماده کپی** برای هر ۳ طرح دمو است:
1. **طرح ۱: نگارستان مینیمال (Minimalist Glass)**
2. **طرح ۲: فیروزه و کاشی (پیشنهادی کافه‌بازار و مایکت)**
3. **طرح ۳: آسمان شب (Celestial OLED)**

---

## پرامپت طرح ۱: «نگارستان مینیمال» (Minimalist Glass — الهام از Pillars)

```text
Implement the "Minimalist Glass" (نگارستان مینیمال) UI/UX redesign for Azangoo (Kotlin, Android XML Views, NO Jetpack Compose, minSdk 26, targetSdk 29, preserving ~3.6 MB APK size and 1-2 GB RAM budget).

1. Main Screen (`activity_main.xml` & `MainActivity.kt`):
   - Replace the 7 stacked TextViews in `header_band` with a compact single-row top bar:
     * Right side (RTL start): Tappable pill chip showing the current city name with a location pin icon + dropdown arrow (opens `CityPickerActivity` directly on tap).
     * Left side (RTL end): Concise Jalali + Hijri date string (e.g., "سه‌شنبه ۱۲ آذر · ۱۴ جمادی‌الثانی").
   - Hero Countdown Card (`card_next`):
     * Soft glass-emerald gradient background (`#0D221E` to `#091513` in dark, warm off-white in light) with 1dp subtle border (`#14FFFFFF`) and 20dp corner radius.
     * Centered next prayer label ("تا اذان ظهر"), large tabular-numerals countdown (`#5CE5C7`, 36sp bold), and a single subtitle line showing exact prayer time + calculation method.
   - Today's Prayer Times (`times_container`):
     * Move `times_container` ABOVE `card_calendar` so today's 6 times (صبح، طلوع، ظهر، عصر، مغرب، عشا) are visible immediately without scrolling.
     * Render them as a clean 2-column grid of rounded 15dp tiles (`item_prayer_time.xml`), where past prayers are dimmed (`alpha = 0.48`), the current/next prayer is highlighted with a `#5CE5C7` border and `#2938D3B0` fill, and future prayers use neutral glass fill.
   - Monthly Calendar (`card_calendar`):
     * Replace the wide text buttons `button_prev_month` and `button_next_month` with compact 40dp circular/pill icon buttons (`‹` and `›`).
     * Make the month header (`text_month_title`) tappable to collapse/expand `month_grid` smoothly, keeping `calendar_events` visible below.

2. Qibla Screen (`activity_qibla.xml` & `QiblaActivity.kt`):
   - Add a top status card showing the current city pill and exact Qibla bearing angle.
   - Enhance `CompassDialView` with a smooth alignment glow (`#38D3B0` ring shadow + subtle haptic tick) when `text_qibla_facing` is active.
   - Place "اطلاعات پیشرفته" and "مختصات دستی" side-by-side as compact pill buttons below the status text.

3. Settings Screen (`SettingsActivity.kt` & `activity_settings.xml`):
   - Group rows into rounded card containers (`18dp` radius) per section with 1dp dividers.
   - Group the 15 per-prayer rows (5 prayers × 3 rows) into a single summary row "مدیریت زنگ ۵ نماز (صبح تا عشا)" that opens a dedicated sub-screen/dialog, keeping the main Settings screen concise under 4 sections: مکان و محاسبه، زنگ اذان و صدا، ظاهر و نمایش، پایداری پخش و درباره.
   - Keep `pref_health` ("بررسی مواردی که ممکن است مانع پخش اذان شوند") directly above `section_about` ("درباره") with no stray value text.

4. Verification:
   - Ensure full RTL mirroring, Persian numerals consistency, and zero layout clipping on 1080x2340 and 720x1280 screens.
   - Run `./gradlew :app:testDebugUnitTest :app:assembleDebug` and test on connected device `R58X30GS9QJ`.
```

---

## پرامپت طرح ۲: «فیروزه و کاشی» (پیشنهادی کافه‌بازار و مایکت — الهام از بادصبا)

```text
Implement the "Turquoise & Kashi" (فیروزه و کاشی) commercial UI/UX redesign for Azangoo, tailored for Iranian users on Cafe Bazaar and Myket (Kotlin, Android XML Views, NO Jetpack Compose, minSdk 26, targetSdk 29).

1. Color Palette & Theme (`Skins.kt`, `colors.xml`, `themes.xml`):
   - Light-first warm heritage palette: Canvas background `#F5F2EA` (warm cream), Header gradient `#0F4C45` → `#146B60` → `#1D8A7A`, Gold accent `#F6D37A` for countdown & active highlights, Card surface `#FFFFFF` with subtle `#1A0F4C45` border and soft elevation.
   - Support a matching dark emerald variant in `values-night/colors.xml`.

2. Main Screen (`activity_main.xml` & `MainActivity.kt`):
   - Curved Hero Header (`header_band`):
     * Full-bleed top emerald-turquoise gradient banner with `26dp` bottom-left and bottom-right rounded corners.
     * Top row inside header: Tappable translucent white pill chip for City (`📍 تهران (تغییر)`) on the right, and Jalali date (`۱۲ آذر ۱۴۰۵`) on the left.
     * Center of header: "باقیمانده تا اذان [نام نماز]", large gold countdown (`#F6D37A`, 32sp bold, tabular numerals), and subtitle with exact prayer time + Hijri date.
   - Horizontal Prayer Strip (`times_container` above `card_calendar`):
     * Place a 5-item horizontal pill strip (صبح، ظهر، عصر، مغرب، عشا) directly below the curved hero header.
     * Highlight the next/active prayer pill with solid `#0F4C45` background and white text; inactive pills use `#FFFFFF` with `#1F0F4C45` border.
   - Calendar & Occasions (`card_calendar`):
     * Compact white card with `‹` / `›` chevron buttons around the Jalali month title (`آذر ۱۴۰۵`), `MonthGridView`, and highlighted Iranian/Islamic occasion strip at the bottom.
   - Bottom Navigation (`nav_bar`):
     * Clean white bottom bar (`#FFFFFF`) with `#0F4C45` active pill indicator and 3 destinations: اوقات شرعی، قبله‌نما، تنظیمات.

3. Qibla & Settings (`QiblaActivity.kt`, `SettingsActivity.kt`):
   - Qibla: White card over `#F5F2EA` canvas, city chip + bearing header, turquoise-gold `CompassDialView` with alignment highlight, and side-by-side pill buttons for Advanced Info & Manual Coordinates.
   - Settings: Clean white grouped cards (`18dp` radius) on `#F5F2EA` background, grouped 4-section hierarchy (مکان و محاسبه، زنگ اذان و صدا، ظاهر و نمایش، پایداری پخش و درباره) with `pref_health` directly above `درباره`.

4. Verification:
   - Verify Persian RTL alignment, readability on budget Android 10 Go screens, and run `./gradlew :app:testDebugUnitTest :app:assembleDebug` + device test on `R58X30GS9QJ`.
```

---

## پرامپت طرح ۳: «آسمان شب» (Celestial OLED — الهام از Just Pray)

```text
Implement the "Celestial Night OLED" (آسمان شب) UI/UX redesign for Azangoo (Kotlin, Android XML Views, NO Jetpack Compose, minSdk 26, targetSdk 29).

1. Color Palette & Surface (`Skins.kt`, `colors.xml`, `themes.xml`):
   - Deep midnight-slate OLED background (`#070A12` with subtle `#1A2342` top radial glow), translucent glass cards (`#0AFFFFFF` with `1dp` `#1FB5C6FF` border), warm starlight gold (`#FFD97D`) for countdown and active states, soft periwinkle (`#8BA4FF` / `#B5C6FF`) for secondary accents.

2. Main Screen (`activity_main.xml` & `MainActivity.kt`):
   - Top Bar: Tappable city chip (`📍 تهران`) on the right + concise Jalali/Hijri date on the left.
   - Circular Ring Countdown Hero (`card_next`):
     * Center a circular progress ring (`152dp` diameter, `#FFD97D` active arc over `#1AFFFFFF` track — extend `ArcGaugeView` to support a full 360° ring mode) inside the hero card.
     * Inside the ring: "اذان بعدی: [نام]" (11sp), countdown `۰۲:۳۶:۲۹` (`#FFD97D`, 22sp bold, tabular numerals), and exact prayer time (`ساعت ۱۲:۰۴`).
   - Prayer Rows (`times_container` above `card_calendar`):
     * Sleek full-width rounded rows (`12dp` radius) placed right under the ring card.
     * Past prayers dimmed (`alpha = 0.5`), active/next prayer highlighted with a subtle gold-to-indigo gradient and `#73FFD97D` border.
   - Collapsible Calendar (`card_calendar`):
     * Placed below prayer rows, collapsed by default (or expandable on header tap) with `‹` / `›` icon buttons and occasion summary line.
   - Floating Pill Bottom Navigation (`nav_bar`):
     * Detached floating glass pill bar (`12dp` horizontal margin, `10dp` bottom margin, `22dp` corner radius, `#12FFFFFF` fill, `1dp` `#1FFFFFFF` border) with `#FFD97D` active tab pill.

3. Qibla & Settings (`QiblaActivity.kt`, `SettingsActivity.kt`):
   - Qibla: Glowing celestial compass dial with Kaaba badge at top, `#38D3B0` alignment aura + haptic feedback, and compact pill action buttons.
   - Settings: Dark glass grouped cards (`18dp` radius) with `#8BA4FF` switches, grouped 4-section layout, and `pref_health` directly above `درباره`.

4. Verification:
   - Keep zero heavy blur libraries (use lightweight XML gradient/stroke drawables for Android 10 Go performance).
   - Run `./gradlew :app:testDebugUnitTest :app:assembleDebug` and verify on `R58X30GS9QJ`.
```

---

## پرامپت طراحی بصری (برای Figma / Stitch / ابزارهای تولید موکاپ UI)

```text
Design a modern, commercial-grade Persian RTL Islamic Prayer Times & Qibla Android mobile app UI ("آذان‌گو / Azangoo") in 360x800dp mobile frame:
- Language & Direction: Persian (Farsi), strict Right-to-Left (RTL), Vazirmatn / Sahel typography, Persian numerals with tabular spacing.
- Style: [Select one: (1) Minimalist Emerald Glass Dark Mode (#0D221E, #5CE5C7 mint accent) | (2) Warm Persian Turquoise & Cream Heritage (#F5F2EA canvas, #0F4C45 emerald-turquoise gradient header, #F6D37A gold) | (3) Celestial Midnight OLED (#070A12, #FFD97D gold ring, floating glass bottom bar)].
- Screens to generate:
  1. Home (اوقات شرعی): Compact top bar with tappable City Pill + Jalali/Hijri date, Hero Next-Prayer Countdown card, Today's 5-6 Prayer Times clearly visible above the calendar, and a clean Monthly Jalali Calendar with chevron arrows.
  2. Qibla (قبله‌نما): Clean radar compass with Kaaba indicator, exact bearing angle, glowing alignment state, and compact Advanced/Manual coordinate chips.
  3. Settings (تنظیمات): Grouped rounded cards for Location & Calculation, Prayer Alarms & Sound, Appearance & Display, and Playback Health Check directly above a clean About/Version footer.
- Zero ads, clean whitespace, high contrast, ready for Cafe Bazaar & Myket store screenshots.
```
