# قرارداد اجرا — بازگردانی ۱۲ ویجت، دسته‌بندی و تغییر اندازه واکنش‌گرا

منبع الزامات: C:\Users\edmon\.gemini\antigravity\brain\6c9e0384-3ff5-4dda-b2be-798310894438\implementation_plan.md

## وضعیت پایه
- شاخه master، کامیت پایه f275d1a. نسخه قدیمی کامل در 290156f هست (WidgetStyle با ۴ پروایدر، WidgetUpdater قدیمی، ۱۲ چیدمان widget_d01..d12، WidgetRenderer ۸۰۸ خطی با fillWeekStrip/fillStrip5/fillStrip6 و پشتیبانی Taqib).
- در master فعلی: دو پوسته widget_shell_slim/square، WidgetRenderer فقط slim/square را پر می‌کند، WidgetPrefs همه امکانات سفارشی‌سازی و شمارنده‌ها را دارد.
- فایل‌های تغییریافته فعلی کاربر در وضعیت گیت دست نخورده می‌مانند؛ هیچ‌کس آن‌ها را لمس نمی‌کند.

## قرارداد مدل (WidgetStyle.kt — مالک: لایه دامنه)
- WidgetProvider: STANDARD("standard"), SLIM("slim"), SQUARE("square"), FULL("full") — ترتیب و کلیدها دقیقاً مثل نسخه قدیمی.
- افزودن enum class WidgetCategory { SIMPLE, ADVANCED }
- افزودن enum class WidgetSizeBucket { SLIM, SQUARE, STANDARD, EXPANDED } و تابع bucketFor(widthDp, heightDp) با قانون پلن: ارتفاع کمتر از ۹۵ ← SLIM؛ عرض کمتر از ۲۰۵ و ارتفاع حداقل ۹۵ ← SQUARE؛ عرض حداقل ۲۰۵ و ارتفاع ۹۵ تا ۱۶۴ ← STANDARD؛ عرض حداقل ۲۰۵ و ارتفاع حداقل ۱۶۵ ← EXPANDED.
- WidgetStyle(val key, val provider): نگاشت قدیمی — DEMO_1 STANDARD، DEMO_2 STANDARD، DEMO_3 SLIM، DEMO_4 SQUARE، DEMO_5 تا DEMO_11 STANDARD، DEMO_12 FULL.
- فیلدهای جدید روی هر استایل: category: WidgetCategory، titleRes: Int، descRes: Int (رشته‌های widget_style_dXX و widget_style_dXX_desc). API نهایی: style.category، style.titleRes، style.descRes باید وجود داشته باشند.
- category: SIMPLE = DEMO_3، DEMO_4، DEMO_2. ADVANCED = بقیه ۹ تا.
- companion: forCategory(category) در ترتیب پلن — SIMPLE: d03,d04,d02؛ ADVANCED: d12,d09,d08,d01,d07,d06,d05,d10,d11.
- defaultFor: STANDARD←DEMO_1، SLIM←DEMO_3، SQUARE←DEMO_4، FULL←DEMO_12. STANDARD_CHOICES و forProvider مثل قدیم بمانند.
- ZikrCounterStyle بدون تغییر.

## Intents.kt (مالک: لایه دامنه)
- افزودن ACTION_WIDGET_TAQIB_SELECT و ACTION_WIDGET_PIN_COMPLETED با همان الگوی نام‌گذاری موجود.
- افزودن homeScreen(): Intent با ACTION_MAIN و CATEGORY_HOME و FLAG_ACTIVITY_NEW_TASK.
- بررسی کن EXTRA_PRAYER موجود است؛ اگر نیست اضافه کن.

## WidgetPrefs.kt (مالک: لایه دامنه)
- افزودن selectTaqibPrayer(context, prayer): ذخیره نام نماز و صفرکردن taqib_count.
- بقیه رفتار بدون تغییر؛ کلیدهای standard/full خودکار از provider.prefKey خوانده می‌شوند.

## پروایدرها و متادیتا (مالک: پروایدرها)
- NextPrayerWidgetProvider و FullPrayerWidgetProvider از 290156f بازگردانده شوند ولی هر چهار پروایدر در onUpdate و onAppWidgetOptionsChanged به WidgetUpdater.updateWidget(appContext, provider, id, options) وصل شوند.
- AndroidManifest: ثبت هر ۴ پروایدر با exported=false.
- هر ۴ فایل xml متادیتا: resizeMode="horizontal|vertical"، initialLayout روی چیدمان واقعی سایزش (widget_d01_calm / widget_d03_slim / widget_d04_square / widget_d12_full)، minResizeWidth/minResizeHeight/maxResizeWidth/maxResizeHeight منطقی، targetCellWidth/Height و updatePeriodMillis=0 مثل نسخه قدیمی.

## چیدمان‌ها (مالک: چیدمان‌ها)
- ۱۲ فایل widget_d01_calm.xml تا widget_d12_full.xml از کامیت 290156f برگردانده شوند (دستور: git show 290156f:app/src/main/res/layout/<file>).
- در widget_d09_controls.xml اگر ۵ تب تعقیب نیست، ۵ تب با شناسه‌های button_taqib_tab0 تا button_taqib_tab4 اضافه شود.
- شناسه‌های کانتینر واکنش‌گرایی روی بخش‌های متناظر گذاشته شوند: widget_week_strip، widget_zikr_box، widget_ayah_box، widget_occasions_box، widget_taqib_tabs، widget_taqib_fa، widget_subdates — هر جا بخش هست؛ بخشی که نیست خلق نشود.
- هیچ شناسه‌ای از نسخه قدیمی حذف نشود.

## رندرر و آپدیتر (مالک: رندر)
- WidgetUpdater: classNameFor هر ۴ پروایدر؛ updateAll با مسیر size-aware؛ افزودن updateWidget(context, provider, appWidgetId, options: Bundle?) که از options عرض/ارتفاع میانگین (MIN/MAX) را می‌خواند؛ buildViews(context, provider) و buildViews(context, style) و buildFallback.
- روی API 31+ در updateAll برای هر id یک RemoteViews(sizeMap) با ۴ SizeF ساخته شود: (250,52) و (140,140) و (260,120) و (260,200) — هر کدام renderForDimensions با ابعاد متناظر.
- WidgetRenderer: نسخه 290156f پایه باشد + ورودی‌های جدید:
  - render(context, style): چیدمان اختصاصی خود استایل (layoutForStyle).
  - renderForDimensions(context, style, widthDp, heightDp): با bucketFor. اگر bucket با سایز طبیعی استایل فرق دارد: SLIM ← widget_d03_slim، SQUARE ← widget_d04_square، STANDARD ← اگر استایل d03/d04 بود widget_d01_calm وگرنه چیدمان خود استایل، EXPANDED ← اگر استایل d12 بود widget_d12_full وگرنه چیدمان خود استایل. رنگ و پس‌زمینه همیشه از WidgetSkins.forStyle(style انتخابی).
  - renderPreview(context, style) = همان render تک‌سایز.
  - fallback روی widget_d03_slim.
  - در ارتفاع محدود ۹۵ تا ۱۱۸ یا fontScale بیشتر از 1.15: widget_subdates و widget_ayah_box و widget_taqib_fa در صورت وجود در چیدمان GONE شوند (با runCatching دور هر setViewVisibility).
  - تب‌های d09 با Intent ACTION_WIDGET_TAQIB_SELECT و EXTRA_PRAYER هر نوبت.
  - همه پرکننده‌های قدیمی (هفته، نوار ۵ و ۶ نوبتی، تعقیبات، شمارنده‌ها، بی‌صدا، آیه، مناسبت) کامل بمانند؛ رفتار زنده master (ساعت زنده، مدل‌های شمارنده) گم نشود.
- WidgetActionReceiver: افزودن ACTION_WIDGET_TAQIB_SELECT (خواندن Prayer از EXTRA_PRAYER + selectTaqibPrayer + updateAll) و ACTION_WIDGET_PIN_COMPLETED (updateAll).

## گالری (مالک: گالری)
- activity_widget_picker.xml: حذف نوار دو دکمه سایز و باکس pin_block/button_pin.
- item_widget_style.xml: نام + چیپ سایز widget_style_size در ردیف اول؛ توضیح widget_style_desc در ردیف دوم.
- item_preview_panel.xml: preview_hint از کد پر می‌شود.
- WidgetPickerActivity: حذف selectedProvider/refreshSizeButtons/pinBlock/buttonPin/updatePinBlock؛ نمایش بخش شخصی‌سازی، بعد دو سربرگ SIMPLE و ADVANCED؛ تیک فعال widget_style_check روی استایل فعال همان سایز؛ ارتفاع preview_host هنگام کلیک: SLIM ‏68dp، SQUARE ‏164dp، STANDARD ‏184dp، FULL ‏256dp؛ استفاده از renderPreview و apply با applicationContext.
- applyPending() دقیقاً طبق کد پلن: ذخیره استایل، updateAll، بستن پیش‌نمایش، build، اگر getAppWidgetIds خالی نبود navigateHomeWithoutClosing وگرنه requestPinAppWidget با PendingIntent به ACTION_WIDGET_PIN_COMPLETED و در صورت موفقیت pendingHomeAfterPin=true.
- BroadcastReceiver سبک برای ACTION_WIDGET_PIN_COMPLETED در onStart/onStop که وقتی pendingHomeAfterPin فعال است navigateHomeWithoutClosing را صدا می‌زند.
- navigateHomeWithoutClosing(): startActivity(Intents.homeScreen()) بدون finish().

## رشته‌ها (مالک: رشته‌ها) — هر دو فایل values و values-fa با برابری کامل
- widget_category_simple، widget_category_advanced
- widget_style_d01_desc تا widget_style_d12_desc (فارسی از جدول پلن؛ انگلیسی هم‌تراز)
- widget_badge_slim/square/standard/full
- widget_pin_unsupported_hint
- به‌روزرسانی widget_picker_hint

## تست قرارداد (مالک: تست)
- WidgetStyleLayoutContractTest: وجود ۴ پروایدر در enum و Updater و Manifest؛ عضویت ۱۲ استایل در SIMPLE ‏(۳) / ADVANCED ‏(۹) با titleRes و descRes؛ resizeMode در هر ۴ فایل xml برابر horizontal|vertical و هرگز none نباشد؛ شناسه‌های اصلی هر ۱۲ چیدمان بررسی شوند.

## ممنوعیت‌ها برای همه اعضا
- گریدل اجرا نکن (دست کنترلر است). فقط فایل‌های مالک خودت را ویرایش کن.
- فایل‌های تغییریافته فعلی کاربر را لمس نکن؛ در strings.xml خط settings_collapse_section تغییریافته را حفظ کن و فقط رشته‌های ویجت را اضافه کن.
- کامیت نکن؛ کنترلر کامیت می‌کند.
