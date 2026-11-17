# قرارداد فاز ۲ — یک صدا در یک زمان، و راهی برای قطع

مبنا: `docs/PLAN-2026-11-17-fixes-and-calendar.md` بند «فاز ۲».

## قاعدهٔ کار

- **Gradle اجرا نکن.** ساخت و آزمون کارِ کنترل‌کننده است.
- فقط فایل‌های دامنهٔ خودت را دست بزن.
- مسیر اذان واقعی (`start`، `finishAfterFade`، `onFinished`، فوکوس صدا) نباید رفتار عوض
  کند؛ فقط باید در برابر پیش‌نمایش محافظت شود.

## علتِ ریشه‌ای (برای هر دو نماینده)

در `audio/AdhanPlayer.kt`:

- فیلد `player` مالِ اذان واقعی است.
- `preview()` یک `MediaPlayer` **محلی** می‌سازد و در هیچ فیلدی نگه نمی‌دارد.
- تایمر پایان پیش‌نمایش `release()` را صدا می‌زند، ولی `release()` فقط `player` را آزاد
  می‌کند؛ یعنی همان پخش‌کنندهٔ محلی **هرگز آزاد نمی‌شود** و تا آخر فایل ادامه می‌دهد.
- `preview()` اول `stop()` می‌زند، و `stop()` هم `removeCallbacksAndMessages(null)` دارد؛
  یعنی یک پیش‌نمایش تازه، تایمرِ اذان واقعی را هم پاک می‌کند و اگر اذان واقعی در حال
  پخش باشد، آن را قطع می‌کند.

نتیجه: هر انتخاب صدا یک پخش‌کنندهٔ تازه روی قبلی می‌گذارد و هیچ‌کدام قطع‌شدنی نیست.

## دامنهٔ نمایندهٔ الف — `AdhanPlayer`

فایل: `app/src/main/kotlin/com/azangoo/adhan/audio/AdhanPlayer.kt` (فقط همین).

### API تازه (اسم‌ها ثابت‌اند؛ نمایندهٔ ب به همین تکیه می‌کند)

```kotlin
fun stopPreview()
val isPreviewing: Boolean
```

### کار

1. یک فیلد `private var previewPlayer: MediaPlayer? = null` اضافه کن.
2. دو Runnable با نام نگه دار تا بتوان تایمرِ هرکدام را جدا پاک کرد:
   - `private val realStopTask = Runnable { finishAfterFade() }`
   - `private val previewStopTask = Runnable { releasePreview() }`
   و در `start()` و `preview()` همین‌ها را `postDelayed` کن (نه لامبدای تازه).
3. `preview()`:
   - اول `stopPreview()` (نه `stop()`)، تا اذان واقعی دست‌نخورده بماند.
   - پخش‌کننده را در `previewPlayer` بگذار، نه در متغیر محلی.
   - `previewStopTask` را با `seconds * 1000L` زمان‌بندی کن.
   - اگر ساخت پخش‌کننده شکست خورد، `previewPlayer` باید `null` بماند و هیچ صدای قبلی‌ای
     هم زنده نماند.
4. `releasePreview()` خصوصی: `stop` و `release` روی `previewPlayer` با `runCatching`،
   بعد `previewPlayer = null`. **به `player` دست نزند و فوکوس صدا را رها نکند** (پیش‌نمایش
   عمداً فوکوس نمی‌گیرد).
5. `stopPreview()` عمومی: `mainHandler.removeCallbacks(previewStopTask)` بعد
   `releasePreview()`.
6. `stop()`: تایمرها با `removeCallbacks(realStopTask)` و `removeCallbacks(previewStopTask)`
   پاک شوند (به‌جای `removeCallbacksAndMessages(null)` که تایمرهای ناشناسِ فِید را هم
   می‌کشد)، بعد `release()` و `releasePreview()`.
7. `isPreviewing`: `previewPlayer?.isPlaying == true`.
8. `finishAfterFade()` و `release()` و فوکوس مثل قبل بمانند. تایمرِ `maxSeconds` در
   `start()` به `realStopTask` تبدیل شود.
9. تا جایی که مقدور است، رفتار «فقط یک پیش‌نمایش در یک زمان» با همین دو خط تأمین می‌شود:
   اول `stopPreview()`، بعد ساختن. هیچ شاخهٔ دیگری اضافه نکن.

### دروازهٔ پذیرش (خودت بسنج)

- در فایل نهایی، `preview()` دیگر `stop()` را صدا نمی‌زند.
- `releasePreview` جز `previewPlayer` به چیز دیگری دست نمی‌زند (با بازخوانی تأیید کن).
- هیچ `removeCallbacksAndMessages(null)` جز در جای لازم نمانده باشد؛ اگر جایی لازم است،
  صریح در گزارش بنویس چرا.
- `git diff` را خودت بخوان.

## دامنهٔ نمایندهٔ ب — `SettingsActivity`

فایل: `app/src/main/kotlin/com/azangoo/adhan/ui/SettingsActivity.kt` (فقط همین، و اگر
لازم شد `res/layout/activity_settings.xml`).

نمایندهٔ الف هم‌زمان `stopPreview()` و `isPreviewing` را به `AdhanPlayer` اضافه می‌کند.
تو همان API را صدا بزن.

### کار

1. در بخش `section_sound`، بلافاصله بعد از ردیف `pref_adhan_length`، یک ردیف تازه با
   `valueRow(R.string.pref_stop_preview, null) { player.stopPreview() }` اضافه کن. کلید
   رشته‌اش را تو اضافه نمی‌کنی؛ کنترل‌کننده اضافه می‌کند و در گزارش بنویس.
2. در `pickSound`، بعد از `player.preview(chosen, 5)` همان‌جا بماند؛ چون `preview` خودش
   صدای قبلی را می‌بندد.
3. در `onPause()` (که الان وجود ندارد، اضافه کن) `player.stopPreview()` صدا زده شود تا با
   ترک صفحه، صدا قطع شود. `onDestroy` فعلی `player.stop()` را نگه دار.
4. متغیر `previewing` و منطق `if (previewing) player.preview(settings.defaultSound, 3)` در
   `onStopTrackingTouch` حذف شود؛ به‌جایش همیشه یک پیش‌نمایش کوتاه پخش شود (چون دیگر
   روی هم نمی‌افتد، این پرچم بی‌فایده است). اگر ترجیح می‌دهی رفتار «فقط بعد از یک‌بار
   پیش‌نمایش» بماند، می‌توانی یک فیلد `previewTouched` نگه داری؛ هرکدام، فقط پرچمِ
   `previewing` نباید برای قطع‌کردن استفاده شود.
5. دکمهٔ `slider_preview` همان `player.preview(settings.defaultSound, 5)` را نگه دار.
6. هیچ تغییر دیگر.

### دروازهٔ پذیرش

- ردیف «قطع صدا» در بخش صدا هست و `player.stopPreview()` را صدا می‌زند.
- `onPause` اضافه شده و پیش‌نمایش را قطع می‌کند.
- `git diff` را خودت بخوان و در گزارش خلاصه کن.

## گزارش پایانی (هر دو)

زیر ۲۰۰ کلمه: چه عوض شد، `git diff` خلاصه، و کلید رشتهٔ لازم. اگر با دامنهٔ نمایندهٔ
دیگری برخورد کردی، دست نزن و گزارش کن.
