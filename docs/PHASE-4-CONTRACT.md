# قرارداد فاز ۴ — حذف سه پوستهٔ رنگ، نگه‌داشتن سه چیدمان

مبنا: `docs/PLAN-2026-11-17-fixes-and-calendar.md` بند «فاز ۴».
تصمیم کاربر: فقط چهار رنگ (شیشه/کاشی/شبانه/مرکب) حذف شوند. سه چیدمان (قوسی/مینیمال/شبانه)
باقی می‌مانند و صفحهٔ انتخاب ظاهر فقط همان‌ها را نشان می‌دهد.

## قاعدهٔ کار

- **Gradle اجرا نکن.** ساخت و آزمون کارِ کنترل‌کننده است.
- فقط فایل‌های دامنهٔ خودت. رشته‌ها مالِ کنترل‌کننده است.
- هیچ چیدمانی (layout style) حذف نشود.

## وضعیت فعلی (سنجیده)

- `SettingsStore.SKINS = listOf("glass","kashi","celestial","ink")` — خط ۲۸۸
- `ui/Skins.kt` دو تابع دارد که نام پوسته را به استایل نگاشت می‌کنند.
- `themes.xml` (روز) استایل‌های `Skin.Kashi` (۵۷–۸۷)، `Skin.Celestial` (۹۰–۱۲۰)،
  `Skin.Ink` (۱۲۴–۱۵۴)، `Adhan.Skin.Kashi` (۱۹۳–۲۰۴)، `Adhan.Skin.Celestial` (۲۰۶–۲۱۷)،
  `Adhan.Skin.Ink` (۲۱۹–۲۳۰) را دارد. `values-night/themes.xml` هم سه استایل `Skin.*`
  در خط‌های ۴۵–۷۵، ۷۷–۱۰۷، ۱۰۹–۱۳۹ دارد (نسخهٔ شبانهٔ Adhan.Skin.* وجود ندارد).
- `colors_skins.xml` در دو پوشه: ۶۹ رنگ، همه با پیشوند `kashi_`/`celestial_`/`ink_`.
- پنج drawable فقط برای این سه پوسته: `bg_card_ink`، `bg_row_ink`، `bg_hero_kashi`،
  `bg_hero_celestial`، `bg_hero_ink`.
- سه مصرف‌کنندهٔ `Skins`: `LocalizedActivity.kt:24`، `AdhanActivity.kt:52`،
  `OverlayService.kt:103`.

---

## دامنهٔ نمایندهٔ الف — داده و نگاشت

فایل‌ها:
- `app/src/main/kotlin/com/azangoo/adhan/data/SettingsStore.kt`
- `app/src/main/kotlin/com/azangoo/adhan/ui/Skins.kt`
- `app/src/main/kotlin/com/azangoo/adhan/ui/LocalizedActivity.kt`
- `app/src/main/kotlin/com/azangoo/adhan/ui/AdhanActivity.kt`
- `app/src/main/kotlin/com/azangoo/adhan/overlay/OverlayService.kt`

### کار

1. `SettingsStore`:
   - `SKINS` فقط `listOf("glass")` شود.
   - `SKIN_GLASS` بماند.
   - `skin` getter مثل قبل مقدار ذخیره‌شده را با `SKINS` می‌سنجد؛ با `SKINS` تک‌عضوی، هر
     مقدار قدیمی خودبه‌خود به `glass` می‌افتد. لازم نیست کد اضافه کنی.
   - **مهاجرت یک‌باره** در `init` (کنار `migrateRetiredLanguageTags()`): اگر مقدار
     ذخیره‌شده یکی از `kashi`/`celestial`/`ink` بود، آن را به `glass` بنویس. یک تابع
     خصوصی کوچک `migrateRetiredSkins()` با همان الگوی idempotent.
2. `Skins.kt`: امضا را ساده کن به دو تابع بدون پارامتر:
   ```kotlin
   fun theme(): Int = R.style.Theme_Azangoo_Skin_Glass
   fun adhanTheme(): Int = R.style.Theme_Azangoo_Adhan_Skin_Glass
   ```
   توضیح کلاس را به‌روز کن: سه پوسته حذف شده‌اند و فقط شیشه مانده؛ سه چیدمان‌اند که در
   `Layouts` هستند و به رنگ کاری ندارند.
3. سه مصرف‌کننده به `Skins.theme()` / `Skins.adhanTheme()` تغییر کنند:
   `LocalizedActivity.themeRes()`، `AdhanActivity.themeRes()`، `OverlayService.kt:103`.
   Import های بی‌مصرف پاک شوند.
4. `Layouts.kt` و `layoutStyle` دست نخورند.

---

## دامنهٔ نمایندهٔ ب — صفحهٔ انتخاب و تنظیمات

فایل‌ها:
- `app/src/main/kotlin/com/azangoo/adhan/ui/ThemePickerActivity.kt`
- `app/src/main/kotlin/com/azangoo/adhan/ui/SettingsActivity.kt`

### کار

`ThemePickerActivity`:
1. حلقهٔ پوسته‌ها (`section(R.string.section_skin)` و `for (skin in SettingsStore.SKINS)`)
   حذف شود.
2. متدهای فقط-پوسته حذف شوند: `applySwatches`، `swatch`، `edgeColour`، `skinColours`،
   `skinLabelRes`، `chooseSkin`، و فیلد `strokePx`.
3. عنوان نوار بالا از `R.string.nav_theme` به `R.string.section_layout` تغییر کند.
4. Import های بی‌مصرف (`GradientDrawable`، `TypedValue`، `ImageView` اگر ماند،
   `ContextCompat` اگر ماند) پاک شوند. **`ImageView` را اگر در حلقهٔ چیدمان‌ها لازم است
   نگه دار** — چک کن.
5. حلقهٔ چیدمان‌ها و `chooseLayout` و `rebuild` و `layoutLabelRes` دست‌نخورده بمانند.

`SettingsActivity`:
6. ردیف `valueRow(R.string.pref_skin, skinLabel()) { … }` حذف شود.
7. متد `skinLabel()` حذف شود.
8. `textRow(R.string.skin_applied_hint)` بماند (متنش برای چیدمان هم درست است).
9. ردیف چیدمان (`valueRow(R.string.section_layout, layoutLabel())`) بماند.

---

## دامنهٔ نمایندهٔ ج — منابع و مستند

فایل‌ها و کار:
1. `app/src/main/res/values/themes.xml`: استایل‌های `Theme.Azangoo.Skin.Kashi`،
   `Skin.Celestial`، `Skin.Ink` و `Adhan.Skin.Kashi`، `Adhan.Skin.Celestial`،
   `Adhan.Skin.Ink` **کامل** حذف شوند (همراه توضیح‌های بالایشان).
   استایل‌های `Theme.Azangoo.Skin`، `Theme.Azangoo.Adhan.Skin`، `Skin.Glass` و
   `Adhan.Skin.Glass` بمانند.
2. `app/src/main/res/values-night/themes.xml`: همان سه استایل `Skin.Kashi/Celestial/Ink`
   حذف شوند؛ `Skin.Glass` بماند.
3. حذف کامل فایل‌های `values/colors_skins.xml` و `values-night/colors_skins.xml`.
4. حذف کامل پنج drawable: `bg_card_ink.xml`، `bg_row_ink.xml`، `bg_hero_kashi.xml`،
   `bg_hero_celestial.xml`، `bg_hero_ink.xml`.
5. `docs/THEME-CONTRACT.md`: پاراگراف نخست و جدول «Model» را به‌روز کن تا بگوید از
   ۲۰۲۶-۱۱-۱۷ فقط یک پوسته (`glass`) هست و سه چیدمان در `Layouts` باقی مانده‌اند. بقیهٔ
   سند (قواعد اندازه‌گیری کنتراست) بماند ولی جایی که از چهار پوسته حرف می‌زند اصلاح شود.
   **متن را بازنویسی کامل نکن؛ فقط جاهای نادرست را درست کن.**
6. `design/theme-lab.html`: یک یادداشت کوتاه در بالای بخش سبک‌ها اضافه کن که این آزمایشگاه
   تاریخی است و سه پوستهٔ غیرشیشه از برنامه حذف شده‌اند. بقیهٔ فایل دست نخورد.

---

## دروازهٔ پذیرش

- `grep` روی `app/src/main` برای `kashi_|celestial_|ink_` باید **صفر** بدهد (به‌جز متن
  توضیحی داخل کامنت‌ها اگر ماند — ولی ترجیحاً صفر).
- `grep` برای `R.string.skin_` صفر (کنترل‌کننده رشته‌ها را پاک می‌کند).
- `Skins.` سه مصرف‌کننده دارد و هیچ‌کدام پارامتر نمی‌فرستد.
- `Layouts` و `layoutStyle` سالم.
