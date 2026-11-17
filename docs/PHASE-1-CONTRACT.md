# قرارداد فاز ۱ — صفحهٔ اول دیگر صدا پخش نمی‌کند

مبنا: `docs/PLAN-2026-11-17-fixes-and-calendar.md` بند «فاز ۱». این فایل برای هر
نماینده‌ای نوشته شده که روی فاز ۱ کار می‌کند؛ آن را کامل بخوان و دقیقاً همین را انجام بده.

## قاعدهٔ کار

- فقط فایل‌هایی را دست بزن که در بخش «دامنهٔ تو» آمده است. هیچ فایل مشترک دیگری.
- **Gradle را اجرا نکن.** `./gradlew` ممنوع است؛ ساخت و اجرای آزمون کارِ کنترل‌کننده است.
- حرف فارسی را در فایل‌های XML/منابع دقیق تایپ کن و بعد از نوشتن، همان خط را با ابزار
  خواندن بازخوانی کن؛ اگر حرف عوض شد، اصلاح کن.
- هیچ رفتاری بیرون از این قرارداد عوض نشود.

## مسئله

صفحهٔ اول برنامه (اوقات نماز) سه کار نادرست می‌کند:

1. لمس کارت شمارش معکوس (`card_next`) صفحهٔ اذان را باز می‌کند و آن صفحه صدا را شروع
   می‌کند.
2. لمس هر ردیف اوقات همان کار را می‌کند.
3. کنار هر ردیف یک دکمهٔ زنگوله هست که کاربر نمی‌خواهد.

و در انتهای همان صفحه سه خط «امساک»، «نیمه‌شب شرعی» و «قبله» هست که کاربر نمی‌خواهد.

## دامنهٔ تو

- `app/src/main/kotlin/com/azangoo/adhan/ui/MainActivity.kt`
- `app/src/main/res/layout/activity_main.xml`
- `app/src/main/res/layout/item_prayer_time.xml`
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/values-fa/strings.xml`
- حذف فایل `app/src/main/res/drawable/ic_bell_on.xml`
- حذف فایل `app/src/main/res/drawable/ic_bell_off.xml`

## کار

### الف) ردیف‌های اوقات فقط نمایش باشند

در `MainActivity.buildRows()`:

- شنوندهٔ `row.setOnClickListener { ... }` کامل حذف شود.
- بلوک `renderToggle(row, prayer)` و پیدا کردن `prayer_toggle` و شرط `prayer == Prayer.SUNRISE`
  حذف شود.
- متد خصوصی `renderToggle(row, prayer)` کامل حذف شود.
- در `renderRows()` فراخوانی `renderToggle(row, prayer)` حذف شود.
- `row.isSelected` و `prayer_indicator` در `highlightCurrent()` **بمانند**؛ آن نقطهٔ کوچک
  نشانگر نوبت جاری است و کاری به کلیک ندارد.
- ردیف در XML `clickable="false"` و `focusable="false"` داشته باشد تا بازخورد لمسی هم
  ندهد.

در `res/layout/item_prayer_time.xml`:

- کل بلوک `ImageButton` با شناسهٔ `prayer_toggle` حذف شود (با توضیح بالایش).

### ب) کارت شمارش معکوس کاری نکند

در `MainActivity.onCreate`:

- بلوک `binding.cardNext.setOnClickListener { ... }` کامل حذف شود.
- در XML `card_next` صفت‌های `clickable="true"` و `focusable="true"` حذف شوند.
- `import` هایی که بی‌استفاده می‌شوند (`Prayer` اگر جای دیگری نمانده، `Intents` اگر ماند
  نگه دار) پاک شوند. Kotlin اجازهٔ import بی‌استفاده می‌دهد ولی کد باید پاک بماند.

### ج) سه خط پایین صفحه حذف شوند

در `activity_main.xml` این سه `TextView` حذف شوند:

- `text_imsak`
- `text_midnight`
- `text_qibla`

در `MainActivity.renderRows()` این جمله‌ها حذف شوند:

- `val extras = if (settings.showSunriseAndImsak) ...` و `binding.textImsak...`
- `binding.textMidnight.text = ...`
- `binding.textQibla.text = ...`

نکته: `viewBinding` با حذف ویو از XML، خودش خاصیت‌های `textImsak`/`textMidnight`/`textQibla`
را برمی‌دارد، پس اگر در کد بمانند خطای کامپایل می‌دهند. این طبیعی است و باید هر سه حذف شوند.
Import های `Qibla` اگر بی‌استفاده شدند حذف شوند.

### د) رشته‌ها

از **هر دو** فایل `values/strings.xml` و `values-fa/strings.xml` حذف شوند:

- `imsak_at`
- `midnight_at`
- `prayer_alarm_on`
- `prayer_alarm_off`

نگه داشته شوند (مصرف جای دیگر دارند):

- `qibla_bearing` — صفحهٔ قبله از آن استفاده می‌کند.
- `pref_imsak` — در تنظیمات هست؛ حذفش در این فاز نیست.

`pref_show_extras` فقط برچسبش عوض می‌شود، کلید دست نمی‌خورد:

- انگلیسی: از `Show sunrise and imsak` به `Show sunrise`
- فارسی: از `نمایش طلوع آفتاب و امساک` به `نمایش طلوع آفتاب`

اگر `prayer_alarm_on` در `item_prayer_time.xml` به‌عنوان `contentDescription` استفاده شده،
آن هم با خود بلوک حذف می‌شود؛ مطمئن شو هیچ ارجاع دیگری به این چهار رشته نمانده است.

## دروازهٔ پذیرش (خودت بسنج، Gradle نه)

- `grep` بزنی و ببینی در کل `app/src/main` هیچ ارجاعی به `prayer_toggle`، `ic_bell_on`،
  `ic_bell_off`، `text_imsak`، `text_midnight`، `text_qibla`، `imsak_at`، `midnight_at`،
  `prayer_alarm_on`، `prayer_alarm_off`، `renderToggle` نمانده باشد.
- هر کلیدی که از `values/strings.xml` حذف شد، در `values-fa/strings.xml` هم حذف شده باشد
  (آزمون `StringParityTest` این را می‌سنجد و کنترل‌کننده اجرا می‌کند).
- `MainActivity` هیچ `setOnClickListener` روی ردیف اوقات یا کارت شمارش معکوس نداشته باشد.
- متن فارسی فایل‌های تغییرکرده با بازخوانی تأیید شود.

## گزارش پایانی

در پاسخ بنویس: کدام فایل‌ها عوض شدند، چه چیزی حذف شد، و خروجی `grep` بالا. اگر چیزی در
دامنه نبود ولی به آن برخوردی، فقط گزارش کن و دست نزن.
