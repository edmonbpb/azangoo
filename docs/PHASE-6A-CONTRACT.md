# قرارداد فاز ۶الف — مبدل شمسی و سربرگ سه‌تقویمی

مبنا: `docs/PLAN-2026-11-17-fixes-and-calendar.md` بند «فاز ۶الف».

## قطعه‌های آماده (کنترل‌کننده ساخته، دست نزن)

- `core/JalaliDate.kt` — `of(LocalDate)`, `toLocalDate`, `lengthOfMonth`, `isLeapYear`,
  `dayOfYear`, `daysUntil(LocalDate, JalaliDate)`. با ۱۲ آزمون لنگر سبز شده.
- رشته‌های `jalali_month_1..12`، `weekday_1..7` (شنبه = ۱) و `jalali_with_year`
  (`%1$s %2$s %3$s` = روز، ماه، سال) در هر دو فایل زبان.

## قاعدهٔ کار

- **Gradle اجرا نکن.**
- رشته‌ها مالِ کنترل‌کننده است.

## دامنه — یک فایل کاتلین و یک فایل چیدمان

1. فایل تازه `app/src/main/kotlin/com/azangoo/adhan/core/PersianCalendarText.kt`:

   ```kotlin
   object PersianCalendarText {
       /** The Jalali header line, in the app's language and digits. */
       fun line(
           date: JalaliDate,
           monthNames: List<String>,     // resolved from R.string.jalali_month_1..12
           pattern: String,              // resolved from R.string.jalali_with_year
           dayText: String,
           yearText: String
       ): String
   }
   ```
   پیاده‌سازی مثل `core/HijriText.kt` موجود: `String.format` یا `pattern` با سه آرگومان،
   ترتیبِ فراخوان باید مطابق `docs` باشد. `HijriText.kt` را بخوان و همان الگو را بگیر.

   اضافه کن:
   ```kotlin
   /** Index 0..6, Saturday first, from a java.time DayOfWeek. */
   fun weekdayIndex(dayOfWeek: java.time.DayOfWeek): Int
   ```
   شنبه = 0 … جمعه = 6.

2. `app/src/main/kotlin/com/azangoo/adhan/ui/MainActivity.kt`:
   - در `renderHeader`، تاریخ شمسی را بساز و در `text_jalali` بگذار (ویو در مرحلهٔ ۳ اضافه
     می‌شود).
   - `text_gregorian` فقط تاریخ میلادی باشد (مثل امروز).
   - `text_hijri` همان خط قمری موجود بماند.
   - ساعت: در `renderCountdown` (که هر ثانیه اجرا می‌شود) `binding.textClock.text` را با
     `TimeFormat.civil(now.toLocalTime(), !settings.display24Hour, locale)` پر کن. اگر ویو
     نبود، صفحه نباید کرش کند — این را با `findViewById` یا viewBinding انجام بده؛ چون
     viewBinding نوع را می‌داند، اگر ویو در چیدمان نباشد کامپایل می‌شکند، پس هر دو را با هم
     اضافه کن.

3. `app/src/main/res/layout/activity_main.xml`: در داخل `LinearLayout` سربرگ، یک `TextView`
   با شناسهٔ `text_clock` بالای `text_city` اضافه کن (`textSize="@dimen/text_headline"`،
   `textColor="?attr/azTextOnTeal"`)، و یک `TextView` با شناسهٔ `text_jalali` بین
   `text_gregorian` و `text_method` (`textSize="@dimen/text_caption"`،
   `textColor="?attr/azTextOnTeal"`).
   چیدمان فعلی را حفظ کن؛ هیچ ویوی دیگری جابه‌جا یا حذف نشود.

4. `MainActivity` باید آرایهٔ شناسه‌های ماه شمسی را کنار `HIJRI_MONTH_RES` نگه دارد.

## دروازه

- `assembleDebug` سبز و ۹۷ آزمون سبز (کنترل‌کننده اجرا می‌کند).
- روی صفحهٔ اول: ساعت زنده در بالای سربرگ، سه تاریخ شمسی/میلادی/قمری زیر شهر.
- هیچ کرشی اگر `showHijri` خاموش باشد (خط قمری مخفی، بقیه سر جایشان).

## رشته‌هایی که کاتلین لازم دارد

هیچ کلید تازه‌ای لازم نیست.
