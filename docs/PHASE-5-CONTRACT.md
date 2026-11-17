# قرارداد فاز ۵ — جست‌وجوی شهر: فارسی + اینترنت

مبنا: `docs/PLAN-2026-11-17-fixes-and-calendar.md` بند «فاز ۵».
تصمیم کاربر: ۴۲۸ شهر ایران + شهرهای بزرگ دنیا نام فارسی داشته باشند؛ خارج از این فهرست،
جست‌وجوی اینترنتی پیشنهاد شود.

## قاعدهٔ کار

- **Gradle اجرا نکن.** ساخت و آزمون کارِ کنترل‌کننده است.
- فایل مشترک رشته‌ها مالِ کنترل‌کننده است؛ کلیدهای تازه را فقط نام ببر.

## قطعه‌های آماده (کنترل‌کننده ساخته، دست نزن)

- `app/src/main/assets/cities_fa.csv` — سرستون `name,countryCode,name_fa`؛ کلید اتصال
  `(name, countryCode)` با `cities.csv`.
- `data/PersianText.kt` — `fold(String)` و `matches(String, String)`.
- `data/CitySearchOnline.kt` — `search(query) { hits -> }`، `cancel()`، `Hit.toCity()`،
  و `parse(body)` که public است و آزمون‌پذیر.

---

## دامنهٔ نمایندهٔ الف — `CityRepository`

فایل: `app/src/main/kotlin/com/azangoo/adhan/data/CityRepository.kt`

### کار

1. `City` یک فیلد تازه بگیرد: `val nameFa: String = ""` (پیش‌فرض خالی تا هر سازندهٔ موجود
   نشکند).
2. `readAsset` همان `cities.csv` را مثل قبل بخواند، بعد یک نقشهٔ
   `nameFa: Map<Pair<String,String>, String>` از `cities_fa.csv` بسازد و به هر `City` وصل
   کند. اگر فایل نبود یا خط خراب داشت: بدون استثنا، نقشه خالی.
3. `matches(query)`:
   - `folded = PersianText.fold(query)`؛ اگر خالی بود `true`.
   - برگرداند true اگر `fold(name)`، `fold(nameFa)`، `fold(country)`، `countryCode` یا
     `displayName` شامل `folded` باشد.
4. `search` روی هر دو نام امتیاز بدهد و همان مرتب‌سازی فعلی را نگه دارد؛ ولی اگر تطبیق
   دقیقاً با شروع نام باشد، اول بیاید (هم لاتین هم فارسی).
5. `nearest` و `byName` و `popular` و `timezoneOf` دست نخورند؛ `byName` هم `nameFa` را
   ببیند.
6. یک متد تازه `fun all(vararg): …` لازم نیست؛ هرچه لازم است فقط در همین فایل.
7. حافظه: اگر روی گوشی ۱ گیگ سنگین شد، فقط `nameFa` را نگه می‌داریم نه نقشهٔ موازی. در
   گزارش بنویس اندازهٔ تقریبی را از روی تعداد ردیف (۵۵۶) حدس زده‌ای.

### دروازه

- `fold` روی همهٔ ردیف‌های `cities_fa.csv` کلید یکتا بسازد (تست را کنترل‌کننده می‌نویسد).
- جست‌وجوی «تهران» و «Tehran» و «teh» هر سه تهران را بیاورند.

---

## دامنهٔ نمایندهٔ ب — `CityPickerActivity` و چیدمانش

فایل‌ها:
- `app/src/main/kotlin/com/azangoo/adhan/ui/CityPickerActivity.kt`
- `app/src/main/res/layout/activity_city_picker.xml`

### کار

1. یک فیلد `private val online = CitySearchOnline()`.
2. در `afterTextChanged`، بعد از رندر آفلاین: اگر نتیجه **خالی** بود و طول متن
   حداقل ۲ است، `online.search(query) { hits -> runOnUiThread { … } }` صدا زده شود. قبل از
   هر جست‌وجوی آفلاین جدید، `online.cancel()`.
3. ردیف‌های آنلاین با همان `item_city` نمایش داده شوند و با `choose(city)` انتخاب شوند.
   یک ردیف بالای آن‌ها با متن `R.string.cities_searching_online` وقتی در جریان است.
4. یک ردیف پایین فهرست، قابل لمس، با متن `R.string.cities_search_online` که جست‌وجوی
   اینترنتی را برای همان عبارت اجرا می‌کند (برای وقتی که فهرست آفلاین نتیجه دارد ولی
   کاربر شهر دیگری می‌خواهد).
5. `text_empty` وقتی خالی است متن `R.string.cities_not_found_offline` را نشان دهد، نه
   `not_set`.
6. در `onDestroy` → `online.cancel()`.
7. اگر `city.nameFa` خالی نبود، در ردیف نام فارسی اول و نام لاتین کوچک زیرش؟ **نه.** تصمیم
   ثابت: ردیف همان `city.name` (لاتین یا آنچه CSV دارد) را بزرگ نشان دهد و اگر `nameFa`
   هست، زیرش کنار کشور در `city_country` نمایش داده شود. چیدمان عوض نمی‌شود.
8. هیچ تغییر دیگر.

### دروازه

- تایپ فارسی که آفلاین نتیجه می‌دهد، بدون شبکه هم نتیجه بدهد.
- تایپ عبارتی که آفلاین نیست، ردیف «جست‌وجو در اینترنت» را نشان دهد.
- بدون شبکه، صفحه کرش نکند و فقط پیام کوتاه بدهد.

## رشته‌های لازم (کنترل‌کننده اضافه می‌کند، تو فقط استفاده کن)

`cities_search_online`، `cities_searching_online`، `cities_not_found_offline`
