# قرارداد فاز ۳ — پاک‌سازی تنظیمات و دکمه‌های پله

مبنا: `docs/PLAN-2026-11-17-fixes-and-calendar.md` بند «فاز ۳».

## قاعدهٔ کار

- **Gradle اجرا نکن.** ساخت و آزمون کارِ کنترل‌کننده است.
- فقط فایل‌های دامنهٔ خودت. اگر چیزی بیرون دامنه لازم شد، گزارش کن و دست نزن.
- هیچ مقدار ذخیره‌شده‌ای در `SharedPreferences` پاک نشود. فقط ردیف رابط حذف می‌شود.

## تصمیم‌های ثابت (بحث نکن، همین است)

- `pref_imsak` (امساک پیش از فجر) **می‌ماند**؛ در فهرست حذف کاربر نیست.
- `userOffsetMinutes` و `highLatitudeRule` و `roundingRule` و `hijriOffsetDays` در
  `SettingsStore` **می‌مانند**؛ فقط ردیف تنظیماتشان می‌رود. مقدار فعلی کاربر دست‌نخورده
  می‌ماند تا اوقات ناگهان جابه‌جا نشود.
- `stepperRow` برای `pref_imsak` تنها مصرف‌کنندهٔ باقی‌مانده است و باید کار کند.

---

## دامنهٔ نمایندهٔ الف — `SettingsActivity`

فایل: `app/src/main/kotlin/com/azangoo/adhan/ui/SettingsActivity.kt` (فقط همین).

### کار

1. در `build()`، بخش `section_calculation` فقط این ردیف‌ها را نگه دارد:
   `pref_method`، `pref_asr`، و `stepperRow(pref_imsak …)`.
   حذف شوند:
   - `valueRow(R.string.pref_high_latitude, …) { pickHighLatitude() }`
   - `valueRow(R.string.pref_rounding, …) { pickRounding() }`
   - `stepperRow(R.string.pref_offset, …)`
   - `stepperRow(R.string.pref_hijri_offset, …)`
2. متدهای بی‌مصرف حذف شوند: `pickHighLatitude()`، `pickRounding()`،
   `highLatitudeLabel()`، `highLatitudeName()`، `roundingLabel()`، `roundingName()`.
3. Import هایی که بی‌مصرف شدند حذف شوند: `HighLatitudeRule`، `RoundingRule`، و اگر
   `ShadowFactor` جای دیگری استفاده می‌شود نگه دار (در `asrLabel` هست، پس می‌ماند).
4. در `stepperRow`، دکمهٔ کاهش/افزایش دیگر متن نیست. شناسه‌هایش همان `stepper_down` و
   `stepper_up` می‌مانند ولی `ImageButton` می‌شوند؛ کد فعلی که `findViewById<View>(...)` است
   باید `findViewById<android.widget.ImageButton>(...)` شود **یا** با `View` بماند اگر
   کامپایل با آن مشکلی ندارد (viewBinding با `View` هم کار می‌کند؛ تغییر نوع لازم نیست).
   فقط این را اضافه کن: به هر دو دکمه `contentDescription` بده تا برای کاربر صفحه‌خوان
   معنا داشته باشد:
   ```kotlin
   down.contentDescription = getString(R.string.stepper_decrease)
   up.contentDescription = getString(R.string.stepper_increase)
   ```
   (`stepper_decrease`/`stepper_increase` را کنترل‌کننده به رشته‌ها اضافه می‌کند.)
5. اطمینان بده رشته‌های `pref_high_latitude`، `pref_rounding`، `pref_offset`،
   `pref_hijri_offset` و همچنین `high_lat_*` و `round_*` دیگر در این فایل استفاده نمی‌شوند
   و در گزارش بگو (حذف از فایل‌های رشته کارِ کنترل‌کننده است).
6. چیز دیگری عوض نکن.

---

## دامنهٔ نمایندهٔ ب — چیدمان پله و آیکون‌ها

فایل‌های دامنه:

- `app/src/main/res/layout/item_setting_stepper.xml`
- ایجاد `app/src/main/res/drawable/ic_plus.xml`
- ایجاد `app/src/main/res/drawable/ic_minus.xml`

### کار

1. در `item_setting_stepper.xml`، هر دو `Button` (شناسه‌های `stepper_down` و `stepper_up`)
   به `ImageButton` تبدیل شوند:
   - `android:layout_width` و `android:layout_height` = `@dimen/stepper_button_size` (کنترل‌کننده
     این dimen را با مقدار `48dp` اضافه می‌کند)
   - `android:src` = `@drawable/ic_minus` برای پایین و `@drawable/ic_plus` برای بالا
   - `android:background="?attr/selectableItemBackgroundBorderless"`
   - `android:tint="?attr/colorPrimary"`
   - `android:scaleType="fitCenter"`
   - `android:padding="12dp"`
   - `android:contentDescription` را از XML نگذار (کد می‌دهد)، ولی صفت
     `android:importantForAccessibility="yes"` را بگذار.
2. دو وکتور بساز، دقیقاً با همین الگو تا رنگشان با تم بیاید:

   `ic_plus.xml`:
   ```xml
   <vector xmlns:android="http://schemas.android.com/apk/res/android"
       android:width="24dp"
       android:height="24dp"
       android:viewportWidth="24"
       android:viewportHeight="24">
       <path
           android:fillColor="#FF000000"
           android:pathData="M11,5h2v6h6v2h-6v6h-2v-6H5v-2h6z" />
   </vector>
   ```

   `ic_minus.xml`:
   ```xml
   <vector xmlns:android="http://schemas.android.com/apk/res/android"
       android:width="24dp"
       android:height="24dp"
       android:viewportWidth="24"
       android:viewportHeight="24">
       <path
           android:fillColor="#FF000000"
           android:pathData="M5,11h14v2H5z" />
   </vector>
   ```

   (رنگ `#FF000000` عمدی است: `tint` در XML رویش می‌نشیند و رنگ تم را می‌دهد.)

3. هیچ فایل دیگری را دست نزن. رشته‌ها و `dimens.xml` مالِ کنترل‌کننده است.

---

## دروازهٔ پذیرش (هر دو)

- `grep` روی کد نشان دهد `pickHighLatitude`، `pickRounding`، `highLatitudeName`،
  `roundingName`، `pref_offset`، `pref_hijri_offset` صفر ارجاع دارند.
- `item_setting_stepper.xml` هیچ `android:text="+"` یا `android:text="−"` ندارد.
- `git diff` هر کدام را خودت بخوان.
