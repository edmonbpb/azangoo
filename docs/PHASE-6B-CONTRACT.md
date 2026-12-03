# قرارداد فاز ۶ب — تقویم قمری، مناسبت‌ها، شبکهٔ ماه

مبنا: `docs/PLAN-2026-11-17-fixes-and-calendar.md` بند «فاز ۶ب».

## چرا جدول تصحیح لازم است (سنجیده شده، نه حدس)

حساب جدولیِ موجود در `core/HijriDate.kt` برای امروز (۲۰۲۶-۱۱-۱۷) می‌گوید **۶ جمادی‌الثانی ۱۴۴۸**،
ولی تقویم رسمی می‌گوید **۷ جمادی‌الثانی ۱۴۴۸**. یعنی یک روز عقب. برای «چند روز مانده تا
محرم/رمضان» این اختلاف یک روزه هم غلط است، پس تاریخ هر ماه قمری از یک جدول خوانده می‌شود،
نه از حساب.

داده‌ها با `api.aladhan.com/v1/hToG/01-MM-YYYY?calendarMethod=HJCoSA` برای
`۱۴۴۷-۰۱` تا `۱۴۵۷-۰۱` سنجیده می‌شود و هر ردیف `start` و `days` دارد (طول ماه آخر از همین ستون خوانده می‌شود)؛ ماه‌های ۲۹ یا ۳۰ روزه‌اند و ابتدای هر ماه باید دقیقاً
یک روز بعد از پایان ماه پیش باشد — اگر نبود، اسکریپت باید رد کند.

## قاعدهٔ کار

- **Gradle اجرا نکن.** کنترل‌کننده می‌سازد و آزمون می‌دود.
- رشته‌ها و فایل‌های کامیت مالِ کنترل‌کننده است؛ هرچه در دامنهٔ خودت نیست، دست نزن.
- متن فارسی را با `\uXXXX` بنویس، نه کاراکتر خام. بعد از نوشتن، کدپوینت را چاپ کن.

---

## ۶ب-۱ — جدول قمری

1. `tools/build_hijri_calibration.py` (تازه) — تک‌فایل، الگویش `tools/build_cities_fa.py`:

   - برای `year in 1447..1451` و `month in 1..12`:
     `GET https://api.aladhan.com/v1/hToG/01-{MM}-{YYYY}?calendarMethod=HJCoSA`
   - از پاسخ `data.gregorian.date` به شکل `DD-MM-YYYY` را بردار و به ISO برگردان.
   - کش در `tools/hijri_calibration_cache.json` (کلید `YYYY-MM`) تا اجرای دوباره سریع باشد.
   - اعتبارسنجی پیش از نوشتن، سخت:
     * تاریخ‌ها صعودی و یکتا؛
     * طول هر ماه ۲۹ یا ۳۰ روز؛
     * مجموع طول ۱۲ ماه ۳۵۴ یا ۳۵۵.
   - خروجی: `app/src/main/assets/hijri_calibration.csv` با سرستون `year,month,start`
     و ۶۰ سطر، مثلاً `1448,6,2026-11-11`.
   - اگر شبکه شکست، اسکریپت باید با پیام روشن و کد ناموفق خارج شود، نه فایل ناقص بنویسد.

2. `core/HijriCalendar.kt` (تازه، بدون Context و بدون R):

   ```kotlin
   class HijriCalendar private constructor(
       private val starts: Map<Long, LocalDate>,   // کلید = year * 12 + (month - 1)
       private val lengths: Map<Long, Int>
   ) {
       fun gregorianOf(hijri: HijriDate): LocalDate?   // null اگر سال در جدول نبود
       fun hijriOf(gregorian: LocalDate): HijriDate?   // null اگر بیرون بازه بود
       val firstYear: Int
       val lastYear: Int

       companion object {
           /** متن CSV را می‌خواند؛ هر سطر ناقص یا بدشکل نادیده گرفته می‌شود. */
           fun fromCsv(text: String): HijriCalendar
       }
   }
   ```

   `hijriOf` باید با جست‌وجوی دودویی روی ابتدای ماه‌ها کار کند (۶۰ سطر است، جست‌وجوی خطی هم
   مجاز، ولی بیرون‌زدگیِ روز نباید رخ دهد).

3. `data/HijriCalendarStore.kt` (تازه): `fun get(context: Context): HijriCalendar?` —
   `assets/hijri_calibration.csv` را یک‌بار می‌خواند و کش می‌کند؛ هر خطا → `null`، نه کرش.

4. آزمون `app/src/test/kotlin/com/azangoo/adhan/core/HijriCalendarTest.kt`:
   - CSV واقعیِ روی دیسک را بخوان (مسیر نسبی، مثل `CitiesFaDataTest`) و:
     * ۶۰ سطر، ۵ سال، ۱۲ ماه هر سال؛
     * هر ماه ۲۹ یا ۳۰ روز، بدون سوراخ و بدون هم‌پوشانی؛
     * `gregorianOf(HijriDate(1448,6,7))` = `2026-11-17` (امروز، لنگر رسمی)؛
     * `hijriOf(2026-11-17)` = `1448/6/7`؛
     * رفت‌وبرگشتِ همهٔ روزهای سال ۱۴۴۸؛
     * سال بیرون جدول → `null`؛ متن خراب → جدول خالی، بدون استثنا.

## ۶ب-۲ — مناسبت‌ها

5. `app/src/main/assets/events.csv` با سرستون `kind,month,day,key,holiday`:
   - `kind` یکی از `jalali` یا `hijri`؛ `holiday` = `true`/`false`.
   - شمسی: نوروز ۱–۴ فروردین (`event_nowruz_1..4`)، ۱۲ فروردین (`event_republic`)،
     ۱۳ فروردین (`event_nature`)، ۱۴ خرداد (`event_khomeini`)، ۱۵ خرداد (`event_khordad15`)،
     ۲۲ بهمن (`event_bahman22`)، ۲۹ اسفند (`event_oil`).
   - قمری: ۱ محرم، ۹ محرم (تاسوعا)، ۱۰ محرم (عاشورا)، ۲۰ صفر (اربعین)، ۲۸ صفر،
     ۸ ربیع‌الاول، ۱۷ ربیع‌الاول، ۳ جمادی‌الثانی، ۱۳ رجب، ۲۷ رجب، ۱۵ شعبان،
     ۱ و ۲ و ۳ شوال، ۱۸ ذی‌الحجه (غدیر)، ۲۵ ذی‌الحجه.
   - کلیدها: `event_muharram_1`, `event_tasua`, `event_ashura`, `event_arbaeen`,
     `event_safar_28`, `event_rabi1_8`, `event_rabi1_17`, `event_jumada2_3`,
     `event_rajab_13`, `event_rajab_27`, `event_shaban_15`, `event_fitr_1..3`,
     `event_ghadir`, `event_dhulhijjah_25`.

6. `data/CalendarEvents.kt` (تازه، بدون Context و بدون R). یک منبعِ حقیقت برای هر دو تقویم —
   تقویم شمسی از `JalaliDate` و قمری از `HijriCalendar` خودش گرفته می‌شود، نه از فراخوان:

   ```kotlin
   data class Occasion(
       val kind: String,      // "jalali" | "hijri"
       val month: Int,
       val day: Int,
       val key: String,       // R.string key name, e.g. "event_ashura"
       val holiday: Boolean   // official day off
   )

   object CalendarEvents {
       fun parse(csv: String): List<Occasion>

       /** Both calendars for today, resolved inside: nothing to get out of step. */
       fun on(date: LocalDate, calendar: HijriCalendar): List<Occasion>

       /** Every day of one Jalali month that is an official holiday, as a set of days 1..31. */
       fun holidaysIn(jalali: JalaliDate, calendar: HijriCalendar): Set<Int>

       /** The nearest occasion ahead within 400 days, with its distance in days. */
       fun next(today: LocalDate, calendar: HijriCalendar): Pair<Occasion, Int>?

       /** Days since the start of a Hijri decade (day-of-month), when today is inside one. */
       fun decadeDay(date: LocalDate, calendar: HijriCalendar, month: Int): Int?
   }
   ```

   قواعد:
   - مناسبت شمسی: تاریخش از `JalaliDate.toLocalDate(JalaliDate(year, month, day))` در همان سالِ
     شمسیِ `today`؛ برای `next` سال بعد هم بررسی شود.
   - مناسبت قمری: تاریخ میلادی از `calendar.gregorianOf(...)`؛ اگر سال در جدول نبود، آن مناسبت
     کنار گذاشته شود (نه حدس زده شود).
   - `next` هرگز تاریخ گذشته برنگرداند؛ فاصله همیشه ≥ ۱ برای فردا و ۰ نداشته باشد.
   - `decadeDay` فقط برای دههٔ محرم (ماه ۱): روز ۱..۱۰ → همان عدد، بقیه → `null`.

7. آزمون `data/CalendarEventsTest.kt`:
   - CSV واقعی را بخوان؛ هر `kind` معتبر؛ هر `month` در ۱..۱۲؛ هر `day` در ۱..۳۱ و برای ماه
     قمری در محدودهٔ طول همان ماه؛
   - هیچ کلید تکراری؛
   - نوروز ۱۴۰۵ = `2026-03-21` از مسیر `on`؛
   - عاشورا در سال ۱۴۴۸ تاریخش همان چیزی است که جدول می‌گوید (نه حساب جدولی)؛
   - `next` برای `2026-11-17` فاصلهٔ مثبت بدهد؛
   - `parse` روی متن خراب → لیست خالی، بدون استثنا.

**دروازه:** آبان ۱۴۰۵ باز شود، ۲۶ آبان برجسته، مناسبت‌های روز درست، سربرگ سه‌تقویمی.

---

## ۶ب-۳ (قطعه‌بندی نهایی)

API ثابتِ `MonthGridView` که هر دو کارگر روی آن توافق دارند:

```kotlin
class MonthGridView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    /** [firstDay] is any day inside the month to draw; [today]/[selected] are day-of-month or 0. */
    fun show(firstDay: JalaliDate, today: Int, selected: Int, holidays: Set<Int>, digits: (Int) -> String)
    var onDayClick: ((Int) -> Unit)?
}
```

- شناسهٔ چیدمان `month_grid`، کلاس `com.azangoo.adhan.ui.MonthGridView`، ارتفاع از `onMeasure`.
- `digits` تابعِ عرضه‌شده از `MainActivity` است تا این ویو به `TimeFormat` یا Locale وابسته نباشد.
- سربرگ کارت: `text_month_title` (ماه و سال)، دکمه‌های `button_prev_month` / `button_next_month`
  با متن `@string/calendar_prev_month` / `@string/calendar_next_month`.
- فهرست مناسبت‌ها: `calendar_events` (LinearLayout عمودی)، هر مناسبت یک TextView؛ خالی →
  `@string/calendar_no_events`.
- کلیدهای موجود: `calendar_title`, `calendar_month_year`, `calendar_prev_month`,
  `calendar_next_month`، `event_*`, `weekday_short_1..7`, `event_days_until`, `event_decade_day`,
  `calendar_today`, `calendar_no_events`.

---

## ۶ب-۴ — اتصال به صفحه (API ثابت)

سه قطعهٔ کوچک، هر کدام یک فایل:

1. `data/OccasionStore.kt` — عیناً مثل `data/HijriCalendarStore.kt`:
   ```kotlin
   object OccasionStore { fun get(context: Context): List<Occasion> }
   ```
   `assets/events.csv` را یک‌بار می‌خواند، کش می‌کند، در هر خطا فهرست خالی می‌دهد.

2. `ui/CalendarText.kt` — تنها جایی که کلید متنی به `R.string` وصل می‌شود:
   ```kotlin
   object CalendarText {
       /** شناسهٔ رشتهٔ عنوان مناسبت، یا ۰ اگر کلید ناشناخته بود. */
       fun titleRes(key: String): Int
   }
   ```
   پیاده‌سازی با یک `when (key)` صریح روی ۲۶ کلید موجود در `events.csv`. هیچ reflection،
   هیچ `getIdentifier`.

3. `ui/MainActivity.kt` — کارت تقویم و خط مناسبت سربرگ:
   - حالت: `private var shownMonth: JalaliDate? = null`، `private var selectedDay = 0`.
   - در `onResume` (نزدیک `renderAll`) و ابتدای هر ماه میلادی تازه، `renderCalendar(today)`.
   - `renderCalendar`:
     * `val hijri = HijriCalendarStore.get(this)` (ممکن است null باشد)
     * `val occasions = OccasionStore.get(this)`
     * `val todayJalali = JalaliDate.of(today)`
     * اگر `shownMonth == null` → همین ماه، `selectedDay = todayJalali.day`
     * عنوان: `getString(R.string.calendar_month_year, monthName, TimeFormat.number(year, locale))`
     * `binding.monthGrid.show(shownMonth, if (sameMonth) today.day else 0, selectedDay, holidays, { TimeFormat.number(it, locale) })`
       که `holidays = CalendarEvents.holidaysIn(shownMonth, hijri ?: emptyCalendar, occasions)`
     * `binding.monthGrid.onDayClick = { day -> selectedDay = day; renderEvents(...) }`
     * دکمه‌های ماه قبل/بعد: `shownMonth` را یک ماه جابه‌جا کنند (سال را درست بچرخانند)،
       `selectedDay` را ۱ کنند، و دوباره `renderCalendar` را صدا بزنند.
   - `renderEvents`: تاریخ روز انتخاب‌شده = `JalaliDate.toLocalDate(JalaliDate(shownMonth.year, shownMonth.month, selectedDay))`;
     `CalendarEvents.on(date, hijri, occasions)`؛ برای هر مناسبت یک `TextView` تازه با
     `CalendarText.titleRes(key)` (اگر ۰ بود رد شود)؛ خالی → یک TextView با
     `R.string/calendar_no_events`. قبل از افزودن، `removeAllViews()`.
   - خط سربرگ `text_occasion` (که در چیدمان اضافه می‌شود، بعد از `text_jalali`،
     `@dimen/text_caption`, `?attr/azTextOnTeal`):
     * `decade = CalendarEvents.decadeDay(today, hijri, 1)`؛ اگر null نبود →
       `getString(R.string.event_decade_day, digits(decade), getString(R.string.hijri_month_1))`
     * وگرنه `next = CalendarEvents.next(today, hijri, occasions)`؛ اگر null نبود →
       `getString(R.string.event_days_until, digits(distance), getString(CalendarText.titleRes(next.first.key)))`
     * وگرنه `View.GONE`.
   - هیچ ReflectiveLookup، هیچ رشتهٔ هاردکد فارسی، هیچ Gradle.

**هشدار:** `resources.configuration.locales[0]` الگوی موجود برای ارقام است؛ همان را به کار ببر.
