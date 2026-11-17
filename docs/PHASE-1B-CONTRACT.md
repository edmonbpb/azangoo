# قرارداد فاز ۱ب — صفحهٔ اذان: پیش‌نمایش هرگز صدا پخش نمی‌کند

مبنا: `docs/PLAN-2026-11-17-fixes-and-calendar.md` بند «فاز ۱». این قرارداد فقط دربارهٔ
`AdhanActivity` است.

## قاعدهٔ کار

- فقط `app/src/main/kotlin/com/azangoo/adhan/ui/AdhanActivity.kt` را دست بزن.
- **Gradle اجرا نکن**؛ ساخت و آزمون کارِ کنترل‌کننده است.
- هیچ رفتاری در مسیر «اذان واقعی» عوض نشود.

## مسئله

`AdhanActivity` دو راه ورود دارد و هر دو را یکسان می‌بیند:

1. **اذان واقعی** — از اعلان/زنگ (`AlarmReceiver`) با `eventId` مثبت. صدا از قبل توسط
   `AdhanService` شروع شده و این صفحه فقط نمایش می‌دهد.
2. **پیش‌نمایش** — از تنظیمات با `AdhanActivity.PREVIEW_EVENT` (مقدار `-1`). این مسیر
   نباید هیچ صدایی تولید کند.

الان در خط ۹۳ اگر چیزی در حال پخش نباشد، سرویس اذان برای **هر دو** مسیر شروع می‌شود؛
پس پیش‌نمایش هم صدا پخش می‌کند. همچنین `button_stop` در پیش‌نمایش یک سرویس را می‌بندد
که ممکن است اذان واقعیِ در حال پخش باشد.

## کار

1. یک فیلد `private var preview = false` اضافه کن و در `onCreate` بعد از خواندن `eventId`
   مقدارش را `eventId == PREVIEW_EVENT` بگذار.
2. شرط شروع سرویس را ببند: سرویس فقط وقتی شروع شود که **پیش‌نمایش نباشد** و چیزی در حال
   پخش نباشد:

   ```
   if (!preview && !AdhanService.Playing.active) AdhanService.start(this, prayer, eventId)
   ```

3. در حالت پیش‌نمایش:
   - `startProgressPulse()` صدا زده نشود (نوار پیشرفت معنا ندارد).
   - `autoClose()` صدا زده نشود (پیش‌نمایش تا بستن دستی بماند).
   - `binding.progressAdhan.visibility = View.GONE`
   - `binding.buttonStop.visibility = View.GONE` (دکمهٔ توقف برای سرویسی که شروع نشده
     بی‌معناست).
   - `binding.textRemain` متن «پیش‌نمایش — صدایی پخش نمی‌شود» را نشان دهد. یک رشتهٔ تازه
     لازم است، ولی رشته‌ها در فایل مشترک‌اند و مال تو نیست: از
     `R.string.adhan_preview_silent` استفاده کن و در گزارش پایانی بگو که این کلید باید در
     هر دو فایل رشته اضافه شود (کنترل‌کننده اضافه می‌کند).
4. `stopEverything()` در حالت پیش‌نمایش باید فقط صفحه را ببندد:
   - `AdhanService.stop` صدا نشود
   - `AlarmReceiver.markDismissed` صدا نشود
   - `Notifier.cancel` صدا نشود (ممکن است اعلان اذان واقعی باشد)
   - فقط `close()`

   پیشنهاد: در `stopEverything()` شاخهٔ `if (preview) { close(); return }` اول اضافه شود.
5. `onBackPressed()` در پیش‌نمایش همان `stopEverything()` است؛ با تغییر بالا درست می‌شود.
6. بعد از ویرایش، همان بلوک‌ها را بازخوانی کن تا مطمئن شوی تغییر نشسته است.

## دروازهٔ پذیرش (خودت بسنج)

- در فایل نهایی، هیچ مسیری جز `if (!preview && !AdhanService.Playing.active)` سرویس را
  شروع نمی‌کند.
- با `preview = true`، `stopEverything()` به `AdhanService.stop` / `markDismissed` /
  `Notifier.cancel` نمی‌رسد.
- هیچ تغییر دیگری در فایل نمانده باشد (`git diff` را خودت بخوان و در گزارش خلاصه کن).

## گزارش پایانی

در کمتر از ۲۰۰ کلمه: چه عوض شد، `git diff` خلاصه، و کلید رشته(های) تازه‌ای که لازم است.
