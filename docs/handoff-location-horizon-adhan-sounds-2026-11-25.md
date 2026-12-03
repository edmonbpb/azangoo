**Superseded 2026-12-03.** The recordings this document discusses were supplied by the app
owner, who states that he holds the rights to them and intends commercial distribution. The
licensing concerns raised below therefore do not apply, and the numbered/Sibseiah sets are no
longer shipped. See `ASSETS.md` §1.6.

# Handoff — Location Horizon and Adhan Audio (2026-11-25)

## وضعیت فعلی

- کار به دستور کاربر متوقف شد؛ این تحویل کامل نیست.
- بازبینی نهایی هنوز `CHANGES REQUIRED` دارد.
- هیچ commit ساخته نشده؛ همهٔ تغییرات uncommitted روی شاخهٔ `master` هستند.
- ایجنت بعدی اول همین سند، طرح اجرا، ledger و گزارش بازبینی آخر را بخواند.

## فایل‌های مرجع

- طرح تأییدشده: `docs/superpowers/plans/2026-11-24-location-horizon-adhan-sounds.md`
- ledger اجرا: `C:\Users\edmon\AppData\Local\Temp\azangoo-location-audio-sdd\progress.md`
- گزارش موج اصلاح نهایی: `.superpowers/sdd/2026-11-24-location-horizon-adhan-sounds/final-fix-report.md`
- یافتهٔ باز و reviewer: `.superpowers/sdd/2026-11-24-location-horizon-adhan-sounds/final-order-review.md`

## آنچه پیاده شده است

### نام مکان

- بالای صفحهٔ اوقات،TextView با شناسهٔ `text_location` اضافه شده و متن `افق شرعی: <نام>` را از `ScheduleRepository.positionLabel()` می‌گیرد.
- در تنظیمات، مقدار کنار سوییچ GPS از `setting_value` نمایش داده می‌شود.
- در انتخابگر شهر، `text_device_location` زیر دکمهٔ GPS نام فعلی یا آخرین نام تشخیص‌داده‌شده را نشان می‌دهد.
- روشن‌کردن GPS یک fix یک‌باره می‌گیرد؛ خاموش‌کردن GPS نام آخر را پاک نمی‌کند.
- مجوز، خطای دریافت، وضعیت finding و پاسخ‌های stale مدیریت می‌شوند.
- وضعیت در حال دریافت و permission request id در `onSaveInstanceState` ذخیره و پس از recreation بازیابی می‌شود.
- `LocationController` اکنون geocoding را از رشتهٔ اصلی خارج کرده، حداکثر ۵ ثانیه صبر می‌کند و fallback شهر نزدیک را برای GPS و cached استفاده می‌کند.
- callback هر caller با `LocationRequestGate` مستقل است؛ نوشتن روی دادهٔ مشترک با `LocationWriteOrder` ترتیب می‌گیرد.
- executorهای ثابت کوچک برای persistence و geocoding، تعداد workerها را محدود می‌کنند.

### صداها

- ۳۴ صدای سیب‌سیاه به‌صورت جداگانه قابل انتخاب شده‌اند (فایل پنجم منبع، نسخهٔ بیت‌به‌بیت تکراری فایل چهارم بود و حذف شد).
- انتخاب تصادفی حذف شده؛ `bundled:azan_sib` قدیمی به `azan_sib_01` مهاجرت می‌کند.
- IDها با `Locale.ROOT` ساخته می‌شوند تا در فارسی/عربی خراب نشوند.
- `SoundResolver` از فهرست مستقیم `R.raw.azan_sib_01..34` استفاده می‌کند.
- preview همان atributهای صوتی alarm و volume تنظیم‌شده را دارد؛ خطای sync و async قابل مشاهده است.
- ۳۵ فایل MP3 سیب از `res/raw` خارج و به `audio-sources/sibseiah/` منتقل شده‌اند؛ این پوشه در `.gitignore` است.
- ۳۴ فایل OGG صوتی در `res/raw` هستند؛ هیچ MP3 سیبی در APK نیست.

## شواهد راستی‌آزمایی

- `./gradlew :app:testDebugUnitTest` → موفق: ۱۹۷ تست در ۳۲ suite، صفر failure/error/skipped.
- `./gradlew :app:assembleDebug` → موفق.
- APK: `app/build/outputs/apk/debug/app-debug.apk`، حجم ۳۸٬۵۱۰٬۴۸۱ بایت (بازسازی پس از `clean`).
- inventory APK: ۳۵ `azan_sib_*.ogg` و صفر `azan_sib_*.mp3`.
- حجم خالص OGGهای سیب: ۴۴٬۹۷۸٬۰۵۰ بایت.
- تست دستگاه، emulator، بازپخش واقعی صدا و release shrink اجرا نشده‌اند.

## مانع باز و اقدام بعدی

یافتهٔ باز اصلی در `AlarmReceiver.refreshPositionAndReschedule()` است:

- timeout فعلی ۳۵ ثانیه است و `BroadcastCompletion` فقط یک‌بار `PendingResult.finish()` را مجاز می‌کند.
- اگر fix بعد از timeout تمام شود، callback می‌رسد اما `finishOnce` جلوی `AlarmScheduler.rescheduleAll(..., "position-refresh")` را می‌گیرد؛ در نتیجه مختصات جدید ذخیره می‌شود ولی alarmها روی موقعیت قدیمی می‌مانند.
- اصلاح لازم: در callback واقعی، reschedule را حتی وقتی completion قبلاً برنده شده اجرا کن؛ فقط finish broadcast یک‌بار بماند.
- یک regression test برای «timeout اول، callback بعد» اضافه کن که هم single finish و هم reschedule tardy را بررسی کند.
- سپس کل تست‌ها، `assembleDebug` و یک scoped re-review دیگر اجرا شود.

## شکاف‌های تأییدنشدهٔ دیگر

- رفتار runtime پس از process death/recreation واقعی تست نشده؛ فقط source guard و helper tests وجود دارد.
- صف‌های executor محدود نیستند؛ زیر backend جغرافیایی گیرکرده، انباشت task سنجیده نشده است.
- پخش واقعی OGG، TalkBack/RTL و permissionهای approximate/denied روی دستگاه بررسی نشده‌اند.
- release shrink و APK release از این تغییرات راستی‌آزمایی نشده‌اند.
- طبق `ASSETS.md`، صداهای سیب و شماره‌دار مجوز انتشار عمومی ندارند؛ این کار فقط برای استفادهٔ شخصی/مخزن خصوصی است.

## ترتیب پیشنهادی ادامه

1. `final-order-review.md` و بالای `AlarmReceiver.kt` را بخوان.
2. اصلاح late-reschedule و regression test را با یک ایجنت implementer انجام بده.
3. controller فقط Gradle/test/build را اجرا کند؛ دستگاه فقط با اجازهٔ صریح کاربر.
4. یک reviewer خواندنی روی diff اصلاح بفرست.
5. اگر سبز شد، گزارش نهایی فارسی بده؛ commit فقط اگر کاربر خواست.
