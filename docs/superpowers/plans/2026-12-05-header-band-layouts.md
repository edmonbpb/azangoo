# باکس بالایی اوقات نماز — چیدمان‌های انتخاب‌شونده Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** تبدیل باکس بالای تب اوقات نماز از یک چیدمان ثابت به شش چیدمانِ انتخاب‌شونده که همهٔ آنها ساعتِ روز را نشان می‌دهند و با همهٔ تم‌ها در هر دو حالت شب/روز هماهنگ‌اند.

**Architecture:** شش باکس به‌عنوان شش بلوکِ جدا در `activity_main.xml` داخل `header_band` تعریف می‌شوند؛ در هر زمان فقط یکی نمایان است و بقیه مخفی. چون هر بلوک فقط از ویژگی‌های تمِ موجود (`?attr/azToolbarInk`, `?attr/azTextSecondaryGlass`, `?attr/azHeroTop`, و …) استفاده می‌کند، با همهٔ ۷ تم و در هر دو حالت، خودکار و بدون کدِ اضافه درست می‌شود. داده‌ها (جلالی، هجری، میلادی، مناسبت، روش، محل، ساعت) با آیدی‌های یکتا برای هر بلوک پر می‌شوند؛ یک متدِ مرکزی همهٔ نسخه‌ها را با یک مقدار پر می‌کند چون فقط یکی نمایان است. انتخابِ کاربر در `SettingsStore.headerStyle` ذخیره شده و در صفحهٔ تم، زیر بخشِ «چیدمان»، با شرحِ کاربرد ارائه می‌شود.

**Tech Stack:** Android View (بدون Compose)، XML layout، Kotlin، JUnit 4 برای تست‌های ایستا.

**Spec:** [docs/superpowers/specs/2026-12-05-header-band-layouts-design.md](../../../docs/superpowers/specs/2026-12-05-header-band-layouts-design.md)

## Global Constraints

- **همهٔ متنِ داخل باکس روشن است:** فقط از `?attr/azToolbarInk` یا `?attr/azTextOnDark` برای متن اصلی و `?attr/azTextSecondaryGlass` برای متن ثانویه استفاده شود. هرگز `android:textColorPrimary` یا رنگِ روشنِ روز به‌کار نرود (آن‌ها در حالت روزِ تم‌های شفاف تیره‌اند و روی پس‌زمینهٔ تیرهٔ باکس می‌روند). این ناپایستار است و توسط تست بررسی می‌شود.
- **بدون رنگِ سادهٔ `#RRGGBB` روی بلوک‌های باکس:** هر رنگِ پس‌زمینه/متن جداکننده یا یک `?attr/` است یا یک `@color/` که در `values-night/colors.xml` هم تعریف شده. دلیل: تستِ `ContrastGuardTest` همین را برای drawableها اجرا می‌کند؛ یک رنگِ literal روی باکس پیمی‌شود و در حالت شب به‌هم می‌خورد.
- **هیچ متنِ باکیس نباید ارتفاعِ ثابت داشته باشد:** `LargeTextLayoutTest` این را برای همهٔ فایل‌های layout اجرا می‌کند — یک `<TextView>` با `android:textSize` نباید `layout_height` را به عددِ ثابت بچسباند (از `wrap_content` یا `minHeight` استفاده شود) وگرنه متن در بزرگ‌ترین وضوحِ متن بریده می‌شود.
- **همهٔ رشته‌ها در هر دو `values/strings.xml` و `values-fa/strings.xml`:** `StringParityTest` کلیدها را در هر دو جهت می‌سنجد؛ یک کلید که در فایلِ فارسی نباشد یا اضافه باشد، تست را قرمز می‌کند.
- **روش تستِ فایل‌ها:** فایل‌های res را با `locate()`/پیمایشِ بالاروندهٔ همین تست‌ها پیدا کن (کارِ Gradle از `app/` و از ریشهٔ repo هر دو باید کار کند). نمونه: `App.kt` در `src/main/kotlin/com/azangoo/adhan/App.kt` از ریشهٔ پروژه.
- **ساعتِ روز باید بصری باشد:** فعلاً `android:id="@+id/text_clock"` با `visibility="gone"` مخفی است [activity_main.xml:65](../../../app/src/main/res/layout/activity_main.xml#L65). در هر ۶ بلوکِ جدید، ساعتِ آن بلوک باید نمایان و با `time_display` روزانه پر شود.
- **شش گزاره‌ای که باید افزوده شوند (ثابت):** `H "center"`, `H "spread"`, `H "chips"`, `H "columns"`, `H "trio"`, `H "glass"`. پیش‌فرض `HERO_CENTER`.

---

### Task 1: رشته‌های گزینه‌های باکس بالایی (هر دو زبان)

**Files:**
- Modify: `app/src/main/res/values/strings.xml` (بعد از کلیدهای `layout_desc_celestial`، ~خط ۲۷۰)
- Modify: `app/src/main/res/values-fa/strings.xml` (بعد از ~خط ۲۳۲)
- Test: `app/src/test/kotlin/com/azangoo/adhan/i18n/StringParityTest.kt` (نوشتنِ تستِ کلیدهای جدید)

**Interfaces:**
- Consumes: هیچ
- Produces: رشته‌های `header_section_hint`, `header_center`, `header_spread`, `header_chips`, `header_columns`, `header_trio`, `header_glass`. Taskهای بعدی این نام‌ها را در `ThemePickerActivity` و برچسب‌ها استفاده می‌کنند.

- [ ] **Step 1: نوشتنِ تستِ کلیدهای جدید (قرمز)**

به `StringParityTest.kt` یک متد تست اضافه کن که کلیدهای نویِ این شش گزینه را الزامی می‌کند:

```kotlin
@Test
fun headerStyleDescriptionsExistInBothLocales() {
    val baseText = locate("src/main/res/values/strings.xml").readText()
    val faText = locate("src/main/res/values-fa/strings.xml").readText()
    val keys = listOf(
        "header_section_hint", "header_center", "header_spread", "header_chips",
        "header_columns", "header_trio", "header_glass"
    )
    for (key in keys) {
        val pattern = Regex("<string name=\"$key\">")
        assertTrue("values/strings.xml lacks <string name=\"$key\">", baseText.contains(pattern))
        assertTrue("values-fa/strings.xml lacks <string name=\"$key\">", faText.contains(pattern))
    }
}
```

- [ ] **Step 2: اجرا و دیدنِ شکست**

Run: `./gradlew :app:testDebugUnitTest --tests "com.azangoo.adhan.i18n.StringParityTest.headerStyleDescriptionsExistInBothLocales"`
Expected: FAIL — کلیدها هنوز موجود نیستند.

- [ ] **Step 3: افزودنِ کلیدها به `values/strings.xml`**

در `app/src/main/res/values/strings.xml`، بعد از کلیدِ `layout_desc_arc` و پیش از `layout_arc`، این کلیدهای انگلیسی را اضافه کن (ترجمهٔ دقیقِ مفهوم، با `%` هیچ‌کدام format ندارند پس `formatSpecifiers` صفر است):

```xml
    <string name="header_section_hint">Top header box: how the date and time are arranged</string>
    <string name="header_center">Center clock — big time in the middle</string>
    <string name="header_spread">Right-to-left — clock on one side, dates opposite</string>
    <string name="header_chips">Calendar chips — one per calendar with a label</string>
    <string name="header_columns">Two columns — clock and day left, calendars right</string>
    <string name="header_trio">Three columns — clock then a row of three data columns</string>
    <string name="header_glass">Glass card — data grouped inside a translucent card</string>
```

- [ ] **Step 4: افزودنِ کلیدها به `values-fa/strings.xml`**

در `app/src/main/res/values-fa/strings.xml`، بعد از `layout_desc_celestial` همین کلیدها را با ترجمهٔ فارسی اضافه کن. (فقط نیم‌فاصلهٔ یکنواخت برای «می‌شود». از حروفِ فارسیِ واقعی، نه بازتولیدِ code point.)

```xml
    <string name="header_section_hint">کادر بالای صفحه: تاریخ و ساعت روز چطور چیده شود</string>
    <string name="header_center">ساعت وسط — زمان بزرگ در میانه</string>
    <string name="header_spread">راست‌به‌چپ — ساعت در یک سو و تاریخ‌ها روبرو</string>
    <string name="header_chips">نشانِ تقویم — هر تقویم با برچسب خودش</string>
    <string name="header_columns">دو ستون — ساعت و روز از یک سو، تقویم‌ها از دیگر سو</string>
    <string name="header_trio">سه ستون — ساعت سپس ردیفی از سه ستونِ داده</string>
    <string name="header_glass">کادر شیشه‌ای — داده‌ها درون یک کادر نیمه‌شفاف</string>
```

- [ ] **Step 5: اجرا و دیدنِ سبز بودنِ هر دو تست**

Run: `./gradlew :app:testDebugUnitTest --tests "com.azangoo.adhan.i18n.StringParityTest"`
Expected: PASS — هم تستِ جدید و هم بررسیِ کلید-به-کلیدِ `everyLocaleTranslatesEveryTranslatableKey` و `formatSpecifiersMatchTheBaseFileInOrder` سبز.

- [ ] **Step 6: کمیت**

```bash
git add app/src/main/res/values/strings.xml app/src/main/res/values-fa/strings.xml \
        app/src/test/kotlin/com/azangoo/adhan/i18n/StringParityTest.kt
git commit -m "feat: add header-style option strings in both locales"
```

---

### Task 2: تنظیمِ `headerStyle` و ثابت‌های آن در SettingsStore + تست قراردادی

**Files:**
- Modify: `app/src/main/kotlin/com/azangoo/adhan/data/SettingsStore.kt` (نزدیک `layoutStyle` ~خط ۲۶۱ و بلوکِ ثابت‌ها ~خط ۳۲۴، کلید ~خط ۳۸۸)
- Create: `app/src/test/kotlin/com/azangoo/adhan/data/HeaderStylesContractTest.kt`

**Interfaces:**
- Produces: `SettingsStore.headerStyle: String` (getter/setter با fallback به `HERO_CENTER`)، ثابت‌های `HERO_CENTER/HERO_SPREAD/HERO_CHIPS/HERO_COLUMNS/HERO_TRIO/HERO_GLASS`، فهرستِ `HEADER_STYLES: List<String>`، و `KEY_HEADER_STYLE`.
- Consumes: Task 4 (`MainActivity` خواندن `settings.headerStyle`) و Task 5 (`ThemePickerActivity` خواندن `settings.headerStyle` و آپدیت آن).

- [ ] **Step 1: نوشتنِ تستِ قراردادی (قرمز)**

`HeaderStylesContractTest.kt` بساز که فهرستِ ثابت‌ها را از سورسِ `SettingsStore.kt` می‌خواند و شش مقدارِ مجاز + پیش‌فرض را الزامی می‌کند و از تکرار جلوگیری می‌کند:

```kotlin
package com.azangoo.adhan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HeaderStylesContractTest {

    @Test
    fun headerStylesListHasExactlyTheSixExpectedValues() {
        val source = locateSettingsStore()
        val listBlock = Regex("val HEADER_STYLES = listOf\\(([^)]*)\\)")
            .find(source)?.groupValues?.get(1)
            ?: throw AssertionError("HEADER_STYLES declaration not found in SettingsStore.kt")
        val values = Regex("\"([^\"]+)\"").findAll(listBlock).map { it.groupValues[1] }.toList()

        assertEquals(listOf("center", "spread", "chips", "columns", "trio", "glass"), values)
        // Fallback must always be a member of the list.
        assertTrue("fallback HERO_CENTER must be the first head of HEADER_STYLES", values.first() == "center")
    }

    private fun locateSettingsStore(): String {
        val tried = ArrayList<String>()
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val direct = File(dir, "app/src/main/kotlin/com/azangoo/adhan/data/SettingsStore.kt")
            tried.add(direct.path)
            if (direct.isFile) return direct.readText()
            dir = dir.parentFile
        }
        throw AssertionError("Could not locate SettingsStore.kt; tried: $tried")
    }
}
```

- [ ] **Step 2: اجرا و دیدنِ شکست**

Run: `./gradlew :app:testDebugUnitTest --tests "com.azangoo.adhan.data.HeaderStylesContractTest.headerStylesListHasExactlyTheSixExpectedValues"`
Expected: FAIL — پیامِ `HEADER_STYLES declaration not found`.

- [ ] **Step 3: پیاده‌سازی ثابت‌ها و خصوصیت در SettingsStore**

در بلوکِ `companion object` (جایی که `LAYOUTS` و `LAYOUT_ARC` تعریف شده‌اند، ~خط ۳۲۴) اضافه کن:

```kotlin
        const val HERO_CENTER = "center"
        const val HERO_SPREAD = "spread"
        const val HERO_CHIPS = "chips"
        const val HERO_COLUMNS = "columns"
        const val HERO_TRIO = "trio"
        const val HERO_GLASS = "glass"
        val HEADER_STYLES = listOf(HERO_CENTER, HERO_SPREAD, HERO_CHIPS, HERO_COLUMNS, HERO_TRIO, HERO_GLASS)
```

کنارِ کلیدها، بعد از `KEY_LAYOUT_STYLE` (~خط ۳۸۸) اضافه کن:

```kotlin
        private const val KEY_HEADER_STYLE = "header_style"
```

بعد از بلوکِ `layoutStyle` (~خط ۲۶۳)، همان الگو را برای باکس اضافه کن:

```kotlin
    /**
     * The chosen arrangement of the top date/time header box. Independent of [layoutStyle]:
     * the layout styles the countdown card, the header style arranges the box above it. A stored
     * value no longer in [HEADER_STYLES] falls back to [HERO_CENTER], the same way the skin and
     * layout style fall back when a stored name no longer maps.
     */
    var headerStyle: String
        get() = prefs.getString(KEY_HEADER_STYLE, HERO_CENTER)?.takeIf { it in HEADER_STYLES } ?: HERO_CENTER
        set(value) = prefs.edit().putString(KEY_HEADER_STYLE, value).apply()
```

- [ ] **Step 4: اجرا و دیدنِ سبز**

Run: `./gradlew :app:testDebugUnitTest --tests "com.azangoo.adhan.data.HeaderStylesContractTest"`
Expected: PASS.

- [ ] **Step 5: کمیت**

```bash
git add app/src/main/kotlin/com/azangoo/adhan/data/SettingsStore.kt \
        app/src/test/kotlin/com/azangoo/adhan/data/HeaderStylesContractTest.kt
git commit -m "feat: add headerStyle setting with six header arrangements"
```

---

### Task 3: شش بلوکِ XML باکس + تستِ ناپایستارِ متنِ روشن

**Files:**
- Modify: `app/src/main/res/layout/activity_main.xml` — بلوکِ `header_band` (خط ۲۶-۱۲۱ را کامل بازسازی کن)
- Create: `app/src/test/kotlin/com/azangoo/adhan/ui/HeaderBandLayoutTest.kt`

**Interfaces:**
- Produces: شش بلوک با آیدیِ ریشه: `header_center`, `header_spread`, `header_chips`, `header_columns`, `header_trio`, `header_glass`. هر بلوک داده‌های خود را دارد، هر داده با آیدیِ یکتا و با پسوندِ نام بلوک (`text_jalali_center`, `text_hijri_spread`, …). همهٔ بلوک‌ها ابتدا `android:visibility="gone"`.
- Produces برای Task 4: آیدی‌های یکتای همهٔ داده‌ها که `MainActivity` از طریق `binding` به همین نام به آن‌ها می‌رسد (نمونه: `binding.textClockCenter`, `binding.textJalaliSpread`).
- Consumes: هیچ.

- [ ] **Step 1: نوشتنِ تستِ ناپایستار (قرمز)**

`HeaderBandLayoutTest.kt` بساز که دو ناپایستارِ اصلیِ ویژگی را جلوی باکس می‌گیرد: هیچ متنِ داخلِ باکس با `android:textColorPrimary` رنگی نشود و هیچ `android:textColor="#"`ِ literal مستقیم روی بلوک‌های باکس نیفتد:

```kotlin
package com.azangoo.adhan.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.NodeList
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Guards the six header boxes against the failure the theme system is built to prevent.
 *
 * The header band sits on ?attr/azHeroTop, which is dark in every skin and both columns, so its
 * text must always be light ink. A view that inks itself with android:textColorPrimary or with a
 * literal #RRGGBB turns dark in a light theme at day, and its text vanishes into the dark band.
 * Both failure modes are silent — no compile error — so they are asserted here the same way
 * ContrastGuardTest guards drawables.
 */
class HeaderBandLayoutTest {

    @Test
    fun headerBlocksExistAndStartHidden() {
        val nodes = parse(locateLayout()).getElementsByTagName("*")
        for (blockId in HEADER_BLOCKS) {
            val block = elementById(nodes, blockId)
                ?: throw AssertionError("activity_main.xml has no element with id @+id/$blockId")
            val visibility = block.getAttributeNS(ANDROID, "visibility")
            assertTrue(
                "block $blockId must start hidden (android:visibility=\"gone\") so exactly one is " +
                    "shown at runtime; found visibility=$visibility",
                visibility == "gone"
            )
        }
    }

    @Test
    fun headerTextNeverUsesPrimaryInkOrALiteralColor() {
        val nodes = parse(locateLayout()).getElementsByTagName("*")
        withInHeaderBlocks(nodes) { element ->
            val color = element.getAttributeNS(ANDROID, "textColor")
            if (color.isBlank()) return@withInHeaderBlocks
            val id = element.getAttributeNS(ANDROID, "id")
            if (color == "?android:attr/textColorPrimary" || color == "?attr/textColorPrimary") {
                throw AssertionError("header view $id inks a dark text role; it sits on the dark " +
                    "azHeroTop so must use light ink like ?attr/azToolbarInk")
            }
            if (color.startsWith("#")) {
                throw AssertionError("header view $id uses a literal colour $color; use a ?attr/ " +
                    "reference or a @color/ name with a night twin")
            }
        }
    }

    /** Runs [check] on every element that lives under one of the six header blocks. */
    private fun withInHeaderBlocks(nodes: NodeList, check: (Element) -> Unit) {
        val roots = HEADER_BLOCKS.mapNotNull { elementById(nodes, it) }
        val descendants = mutableSetOf<Element>()
        for (root in roots) collectDescendants(root, descendants)
        for (element in descendants) check(element)
    }

    private fun collectDescendants(element: Element, out: MutableSet<Element>) {
        val children = element.childNodes
        for (index in 0 until children.length) {
            val child = children.item(index) as? Element ?: continue
            out.add(child)
            collectDescendants(child, out)
        }
    }

    private fun elementById(nodes: NodeList, id: String): Element? {
        for (index in 0 until nodes.length) {
            val element = nodes.item(index) as? Element ?: continue
            val value = element.getAttributeNS(ANDROID, "id")
            if (value == "@+id/$id" || value == "@id/$id") return element
        }
        return null
    }

    private fun parse(file: File): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        runCatching { factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        return factory.newDocumentBuilder().parse(file)
    }

    private fun locateLayout(): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val direct = File(dir, "app/src/main/res/layout/activity_main.xml")
            if (direct.isFile) return direct
            dir = dir.parentFile
        }
        return File("src/main/res/layout/activity_main.xml")
    }

    private companion object {
        private const val ANDROID = "http://schemas.android.com/apk/res/android"
        private val HEADER_BLOCKS = listOf(
            "header_center", "header_spread", "header_chips",
            "header_columns", "header_trio", "header_glass"
        )
    }
}
```

> نکته‌ی پیاده‌سازی: `getAttributeNS(ANDROID, "visibility")` و `getAttributeNS(ANDROID, "textColor")` و `getAttributeNS(ANDROID, "id")` متدِ استانداردِ DOM روی `Element`‌اند — namespace-aware parser را `factory.isNamespaceAware = true` می‌کند تا این‌ها مقدارِ واقعی را برگردانند. هیچ کلاسِ کمکیِ سفارشی لازم نیست.

- [ ] **Step 2: اجرا و دیدنِ شکست**

Run: `./gradlew :app:testDebugUnitTest --tests "com.azangoo.adhan.ui.HeaderBandLayoutTest"`
Expected: FAIL — بلوک‌هایی با این آیدی‌ها هنوز وجود ندارند.

- [ ] **Step 3: افزودنِ شش بلوک در activity_main.xml**

بلوکِ فعلیِ `FrameLayout @+id/header_band` (خط ۲۶-۱۲۱) را **نگه دار** (چون `MainActivity` هنوز به `binding.textClock`, `textLocation`, `textJalali`, … وابسته است و گرنه در این تابعِ جدا کامپایل نمی‌شود). بعد از آن، داخل همان `FrameLayout`، **شش `LinearLayout` فرزندِ جدید** اضافه کن، یکی برای هر بلوک، همه با `android:visibility="gone"`. هر بلوک همان ۷ داده را نشان می‌دهد (محل، ساعت، جلالی، هجری، میلادی، مناسبت، روش) و همهٔ خروجی‌های داده با آیدیِ یکتای `_center/_spread/_chips/_columns/_trio/_glass`.

الگو برای بلوکِ ۱ (Center، پیش‌فرض) — بقیه را دقیقاً با همین ساختار و آیدیِ متناظر بساز (فقط چیدمان و ظاهر متفاوت):

```xml
<LinearLayout
    android:id="@+id/header_center"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:orientation="vertical"
    android:paddingBottom="10dp"
    android:visibility="gone">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:gravity="center"
        android:orientation="vertical">

        <TextView
            android:id="@+id/text_clock_center"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:textColor="?attr/azToolbarInk"
            android:textSize="30sp"
            android:textStyle="bold" />

        <TextView
            android:id="@+id/text_jalali_center"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginTop="2dp"
            android:textColor="?attr/azToolbarInk"
            android:textSize="@dimen/text_body"
            android:textStyle="bold" />

        <View
            android:layout_width="match_parent"
            android:layout_height="1dp"
            android:layout_marginTop="8dp"
            android:background="?attr/azToolbarBand" />

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="6dp"
            android:gravity="center"
            android:orientation="horizontal">

            <TextView
                android:id="@+id/text_location_center"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:background="@drawable/bg_location_pill"
                android:clickable="true"
                android:focusable="true"
                android:paddingStart="12dp"
                android:paddingTop="5dp"
                android:paddingEnd="12dp"
                android:paddingBottom="5dp"
                android:textColor="?attr/azToolbarInk"
                android:textSize="@dimen/text_caption"
                android:textStyle="bold" />

            <TextView
                android:id="@+id/text_hijri_center"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginStart="12dp"
                android:textColor="?attr/azTextSecondaryGlass"
                android:textSize="@dimen/text_caption" />

            <TextView
                android:id="@+id/text_gregorian_center"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginStart="12dp"
                android:textColor="?attr/azTextSecondaryGlass"
                android:textSize="11sp" />
        </LinearLayout>

        <TextView
            android:id="@+id/text_occasion_center"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginTop="4dp"
            android:textColor="?attr/azTextSecondaryGlass"
            android:textSize="@dimen/text_caption" />

        <TextView
            android:id="@+id/text_method_center"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:textColor="?attr/azTextSecondaryGlass"
            android:textSize="11sp" />
    </LinearLayout>
</LinearLayout>
```

برای بلوک‌های دیگر فقط به‌اندازه‌ی مفهومِ دکم‌والنون تغییر کن:
- `spread` (۲): دو سطر؛ سطرِ بالا ساعت راست و جلالی چپ؛ سطرِ پایین هجری راست و میلادی چپ؛ زیر همه محل+مناسبت+روش در یک خطِ کم‌رنگ.
- `chips` (۳): سطرِ بالا ساعت بزرگ + پیلّ محل؛ زیرش سه چیپ (هجری/جلالی/میلادی) هرکدام با یک برچسبِ `text_caption` روی خود؛ پایین مناسبت+روش.
- `columns` (۴): یک ستونِ عمودیِ چپ (ساعت، روزِ هفته، محل) + یک `View` عمودیِ `1dp` جداکننده + یک ستونِ راست (جلالی، هجری، میلادی)؛ پایین روش.
- `trio` (۹): ساعت بزرگ + جلالی بالا، خطِ جداکننده، سپس یک سطرِ افقیِ سه‌ستونه (هجری/میلادی/روش) هر ستون با برچسبِ caption روی خود.
- `glass` (۱۰): یک `LinearLayout` فرزند با `background="?attr/azCard"` و `padding`، که داخلش ساعت، جلالی، و خطِ جزئیات هجری+میلادی+محل+روش به‌صورت جمع‌وجور چیده شود.

**قوانین سخت در همهٔ بلوک‌ها:**
- همهٔ `TextView`ها فقط `?attr/azToolbarInk` یا `?attr/azTextSecondaryGlass` (یا `?attr/azTextOnDark` برای متن اصلی) — هیچ `android:textColorPrimary` و هیچ `#`.
- هیچ `layout_height` عددیِ ثابت روی یک `TextView` با `textSize` — همه `wrap_content`/نامشخص (پیمایشِ `LargeTextLayoutTest`).
- بلوکِ `glass` از `?attr/azCard` به‌عنوان پس‌زمینه استفاده کند؛ «کارت شیشه‌ای» یک رنگِ literal نیست و در شب به‌درستی رنگ می‌شود (همین attribute را `ContrastGuardTest` در `azCard` می‌سنجد).
- برای جداکننده‌ها از `?attr/azToolbarBand` یا `?attr/azDivider` استفاده شود (تن‌های `@color/` که در شب هم تعریف‌اند) — هرگز `#`.
- پیلّ محل `@drawable/bg_location_pill` (موجود) نگه داشته شود.

- [ ] **Step 4: اجرای تست‌های موجودِ layout (سبز ماندن)**

Run: `./gradlew :app:testDebugUnitTest --tests "com.azangoo.adhan.ui.HeaderBandLayoutTest" --tests "com.azangoo.adhan.ui.LargeTextLayoutTest"`
Expected: هر دو PASS. اگر `LargeTextLayoutTest` شکست خورد، یعنی یک `TextView` ارتفاعِ ثابت دارد — آن را `wrap_content` (با `minHeight` اگر نیاز است) کن و دوباره اجرا کن.
Also run: `./gradlew :app:testDebugUnitTest --tests "com.azangoo.adhan.i18n.StringParityTest"` — باید همچنان سبز باشد (فقط رشته‌های Task 1 در بازی است).

- [ ] **Step 5: کمیت**

```bash
git add app/src/main/res/layout/activity_main.xml \
        app/src/test/kotlin/com/azangoo/adhan/ui/HeaderBandLayoutTest.kt
git commit -m "feat: add six selectable header-box layouts to the times layout"
```

---

### Task 4: اعمالِ چیدمانِ باکس در اجرا + رندرِ مرکزیِ داده‌ها

**Files:**
- Modify: `app/src/main/kotlin/com/azangoo/adhan/ui/MainActivity.kt` — `applyLayoutStyle()` (~خط ۵۵۸)، `renderHeader()` (~خط ۲۶۸)، `renderCountdown()` (~خط ۵۸۸)
- Modify: `app/src/main/res/layout/activity_main.xml` — **حذفِ بلوکِ قدیمیِ هفت‌آیدی** (`text_clock`, `text_location`, `text_jalali`, `text_hijri`, `text_gregorian`, `text_occasion`, `text_method`) که Task 3 آن را نگه داشته بود؛ الآن که جدیدها جایگزین و `applyHeaderStyle` حاضر است، حذفِ آن کامپایل را نمی‌شکند.
- Test: `app/src/test/kotlin/com/azangoo/adhan/ui/HeaderBandLayoutTest.kt` (از Task 3) — باید همچنان سبز بماند.

**Interfaces:**
- Consumes: `SettingsStore.headerStyle`, آیدی‌های یکتای داده‌ها از Task 3 (`binding.textClockCenter`, `binding.textJalaliSpread`, …).
- Produces: `applyHeaderStyle()` که دقیقاً یک بلوک را `VISIBLE` و بقیه را `GONE` می‌کند؛ و متدِ مرکزیِ `headerTexts()` که همهٔ نسخه‌های داده را با یک مقدار پر می‌کند.

- [ ] **Step 1: بسطِ «رندرِ مرکزی» به یک متدِ واحد + لیستِ گروهِ متن**

در `MainActivity`، بعد از `buildRows()` یک ساختارِ کمکی و لیستِ بلوک‌ها اضافه کن. این یک `data class` محلی و یک `val` است که در `renderHeader` و `renderCountdown` استفاده می‌شود:

```kotlin
    /** One copy of every data field for a header block; all copies are written, only one is shown. */
    private data class HeaderTexts(
        val location: TextView, val clock: TextView, val jalali: TextView,
        val hijri: TextView, val gregorian: TextView, val occasion: TextView, val method: TextView
    )

    private fun headerTexts(): List<HeaderTexts> = listOf(
        HeaderTexts(binding.textLocationCenter, binding.textClockCenter, binding.textJalaliCenter,
            binding.textHijriCenter, binding.textGregorianCenter, binding.textOccasionCenter, binding.textMethodCenter),
        HeaderTexts(binding.textLocationSpread, binding.textClockSpread, binding.textJalaliSpread,
            binding.textHijriSpread, binding.textGregorianSpread, binding.textOccasionSpread, binding.textMethodSpread),
        HeaderTexts(binding.textLocationChips, binding.textClockChips, binding.textJalaliChips,
            binding.textHijriChips, binding.textGregorianChips, binding.textOccasionChips, binding.textMethodChips),
        HeaderTexts(binding.textLocationColumns, binding.textClockColumns, binding.textJalaliColumns,
            binding.textHijriColumns, binding.textGregorianColumns, binding.textOccasionColumns, binding.textMethodColumns),
        HeaderTexts(binding.textLocationTrio, binding.textClockTrio, binding.textJalaliTrio,
            binding.textHijriTrio, binding.textGregorianTrio, binding.textOccasionTrio, binding.textMethodTrio),
        HeaderTexts(binding.textLocationGlass, binding.textClockGlass, binding.textJalaliGlass,
            binding.textHijriGlass, binding.textGregorianGlass, binding.textOccasionGlass, binding.textMethodGlass)
    )
```

> قاعده: در Task 3 هر ۷ داده (محل، ساعت، جلالی، هجری، میلادی، مناسبت، روش) باید در هر ۶ بلوک حاضر باشد تا `HeaderTexts` ساده بماند و `headerTexts()` با همهٔ فیلدِ غیر-تهی همان‌طور که بالاست کار کند. اگر یک بلوک عمداً داده‌ای را نمایش نمی‌دهد، آن را با `View.GONE` در خودِ layout حل کن (و داده هنوز پر شود) یا — اگر واقعاً لازم شد — فیلدِ همان گروهِ خاص را `null` کن و نوع را `TextView?` بگذار و در حلقه `?.text = …` بزن. ترجیح: نگه‌دارندهٔ همهٔ ۷ در هر بلوک.

- [ ] **Step 2: بازنویسیِ `renderHeader` برای پر کردنِ همه‌ی نسخه‌ها**

در `renderHeader(today)`، همهٔ `binding.textGregorian.text=…`، `binding.textHijri.visibility=…`، `binding.textJalali.text=…`، `binding.textOccasion.*` و `binding.textMethod.text=…` را با یک حلقه‌ی `for (t in headerTexts()) { … }` جایگزین کن که همان پنج مقدارِ امروز را روی هر نسخه می‌گذارد. `binding.textLocation` را هم در همین حلقه پر کن و کلیکِ آن را به «گشودن شهر» وصل نگه دار (یک شنونده که متنِ همان گروهِ فعال را تغییر می‌دهد — در ساده‌ترین حالت، چون فقط یک بلوک نمایان است، `binding.textLocationCenter` و … همه یک کار را انجام می‌دهند؛ کافی است `startActivity(Intents.cityPicker(this))` را به همهٔ نسخه‌ها ببندی یا شنونده را روی `header_band` بگذاری).

- [ ] **Step 3: بازنویسیِ `renderCountdown` برای ساعتِ روزِ همه‌ی بلوک‌ها**

در `renderCountdown()`، به‌جای `binding.textClock.text = …` (که الان به `TextView`ی مخفی با همان آیدی ست می‌شود) از حلقه استفاده کن:

```kotlin
        val clockText = TimeFormat.civil(
            now.toLocalTime(), !settings.display24Hour, resources.configuration.locales[0]
        )
        for (t in headerTexts()) t.clock.text = clockText
```

سپس بلوکِ قدیمیِ هفت‌آیدی (`text_clock`, `text_location`, `text_jalali`, `text_hijri`, `text_gregorian`, `text_occasion`, `text_method`) را از `activity_main.xml` **حذف کن** — اکنون که `headerTexts()` همهٔ نسخهٔ جدید را پر می‌کند و `binding.textClock` دیگر استفاده نمی‌شود، حذفِ آن همراهِ همین تغییرِ کد، کامپایل را نمی‌شکند.

- [ ] **Step 4: افزودنِ `applyHeaderStyle()` و صدا زدنِ آن**

یک تابعِ جدید بعد از `applyLayoutStyle()` اضافه کن که دقیقاً یک بلوک را نمایان می‌کند:

```kotlin
    /** Shows exactly one header box; the other five stay hidden. Defaults to the center clock. */
    private fun applyHeaderStyle() {
        val selected = settings.headerStyle
        binding.headerCenter.visibility = if (selected == SettingsStore.HERO_CENTER) View.VISIBLE else View.GONE
        binding.headerSpread.visibility = if (selected == SettingsStore.HERO_SPREAD) View.VISIBLE else View.GONE
        binding.headerChips.visibility = if (selected == SettingsStore.HERO_CHIPS) View.VISIBLE else View.GONE
        binding.headerColumns.visibility = if (selected == SettingsStore.HERO_COLUMNS) View.VISIBLE else View.GONE
        binding.headerTrio.visibility = if (selected == SettingsStore.HERO_TRIO) View.VISIBLE else View.GONE
        binding.headerGlass.visibility = if (selected == SettingsStore.HERO_GLASS) View.VISIBLE else View.GONE
    }
```

و در انتهای `applyLayoutStyle()` (یا بلافاصله بعد از آن در `onCreate`/`onResume` که `applyLayoutStyle()` صدا می‌شود) خطِ `applyHeaderStyle()` را اضافه کن. دو جایی که `applyLayoutStyle()` صدا زده می‌شود: `onCreate` (~خط ۱۲۳) و `onResume` (~خط ۲۰۴).

- [ ] **Step 5: اجرای کل تست‌های واحد**

Run: `./gradlew :app:testDebugUnitTest`
Expected: همه‌ی تست‌ها PASS — به‌ویژه `HeaderBandLayoutTest`, `LargeTextLayoutTest`, `StringParityTest`, و هر تستِ `ui/*` که `activity_main.xml` را می‌خواند (`SkinContractTest` لزوماً در لیستِ `BAND_LAYOUTS` نیست؛ اگر شکست خورد، بررسی کن که آیدی‌های باکس تأثیری بر گاردِ تم نگذاشته‌اند).

- [ ] **Step 6: کمیت**

```bash
git add app/src/main/kotlin/com/azangoo/adhan/ui/MainActivity.kt \
        app/src/main/res/layout/activity_main.xml
git commit -m "feat: apply the selected header box and render all its fields at runtime"
```

---

### Task 5: ردیف‌های انتخاب در صفحهٔ تم

**Files:**
- Modify: `app/src/main/kotlin/com/azangoo/adhan/ui/ThemePickerActivity.kt` — `build()` (~خط ۳۷) و اضافه‌کردنِ `chooseHeaderStyle()` و `headerDescRes()`
- Modify: `app/src/main/kotlin/com/azangoo/adhan/ui/SettingsPanelController.kt` — `layoutLabel()` (نمونه برای برچسب) — فقط اگر لازم بود که خلاصهٔ انتخاب نشان داده شود؛ اختیاری
- Test: `app/src/test/kotlin/com/azangoo/adhan/ui/HeaderBandLayoutTest.kt` — افزودنِ بررسی اینکه هر شش آیدی در layout حاضر است (قبلاً در Task 3 اضافه شد)

**Interfaces:**
- Consumes: `SettingsStore.headerStyle`, رشته‌های Task 1.
- Produces: انتخابِ کاربر، `settings.headerStyle` را ست می‌کند و `(application as App).onSkinChanged()` را می‌زند تا صفحهٔ زنده دوباره ساخته شود.

- [ ] **Step 1: افزودنِ زیربخش «باکس بالایی» بعد از ردیف‌های چیدمان**

در `ThemePickerActivity.build()`، بعد از حلقه‌ی `for (layout in SettingsStore.LAYOUTS)` (که به خط ~۶۹ ختم می‌شود) و قبل از کامنتِ style_picker_hint، این زیربخش را اضافه کن:

```kotlin
        // The header box is a second, independent composition inside the same layout section:
        // it arranges the date/time at the top of the times tab, and is orthogonal to the three
        // card compositions above.
        val headerHint = LayoutInflater.from(this)
            .inflate(R.layout.item_setting_text, container, false)
        headerHint.findViewById<TextView>(R.id.setting_text).setText(R.string.header_section_hint)
        container.addView(headerHint)
        for (header in SettingsStore.HEADER_STYLES) {
            val row = cardRow(container)
            row.findViewById<View>(R.id.theme_swatch_a).visibility = View.GONE
            row.findViewById<View>(R.id.theme_swatch_b).visibility = View.GONE
            row.findViewById<View>(R.id.theme_swatch_c).visibility = View.GONE
            row.findViewById<TextView>(R.id.theme_name).setText(headerDescRes(header))
            row.findViewById<ImageView>(R.id.theme_check).visibility =
                if (header == settings.headerStyle) View.VISIBLE else View.INVISIBLE
            row.setOnClickListener { chooseHeaderStyle(header) }
            container.addView(row)
        }
```

- [ ] **Step 2: افزودنِ `chooseHeaderStyle()` و `headerDescRes()`**

در `ThemePickerActivity`، کنارِ `chooseLayout()` (~خط ۱۲۳) اضافه کن:

```kotlin
    private fun chooseHeaderStyle(style: String) {
        if (style == settings.headerStyle) return
        settings.headerStyle = style
        (application as App).onSkinChanged()
        rebuild()
    }
```

و کنارِ `layoutDescRes()` (~خط ۱۵۶) اضافه کن:

```kotlin
    private fun headerDescRes(header: String): Int = when (header) {
        SettingsStore.HERO_SPREAD -> R.string.header_spread
        SettingsStore.HERO_CHIPS -> R.string.header_chips
        SettingsStore.HERO_COLUMNS -> R.string.header_columns
        SettingsStore.HERO_TRIO -> R.string.header_trio
        SettingsStore.HERO_GLASS -> R.string.header_glass
        else -> R.string.header_center
    }
```

- [ ] **Step 3: اجرای تست‌ها**

Run: `./gradlew :app:testDebugUnitTest`
Expected: همه PASS — `StringParityTest` ثابت می‌کند که نام‌های رشته موجودند، `HeaderBandLayoutTest` می‌گوید بلوک‌ها هست.

- [ ] **Step 4: کمیت**

```bash
git add app/src/main/kotlin/com/azangoo/adhan/ui/ThemePickerActivity.kt
git commit -m "feat: offer the six header-box layouts in the appearance screen"
```

---

### Task 6: بررسیِ کامل روی شبیه‌ساز/گوشی (کنترلر می‌زند، نه ساب‌اجنت)

**Files:**
- هیچ — فقط اجرای موبایل و گرفتن اسکرین‌شات.
- مدرک: به `docs/reports/` یا پوشهٔ فعلیِ اسکرین‌شات‌ها (`test_*.png` در ریشه) ذخیره کن.

**Consumes:** همهٔ شش بلوکِ فعالِ Task 4.

- [ ] **Step 1: ساختِ دیباگ و نصب**

Run: `./gradlew :app:installDebug` و نصب روی شبیه‌ساز. (قانون: فقط `emulator-5554`؛ دستگاهِ UFI را لمس نکن.)

- [ ] **Step 2: هر ۶ گزینه در ۲ تم × ۲ حالت**

برای هر تمِ `glass` و `celestial` و هر حالتِ روز و شب، هر ۶ مقدارِ `headerStyle` را از تنظیمات انتخاب کن و اسکرین‌شات بگیر:
- متنِ داخلِ باکس خواناست (روی پس‌زمینهٔ تیرهٔ `azHeroTop`).
- ساعتِ روز نمایش داده می‌شود.
- با کارتِ نمازِ بعدی و نوارِ پایین تداخلِ فضایی/رنگی ندارد.
- switch روز/شب را عوض کن و دوباره چک کن.

- [ ] **Step 3: گزارشِ مدرک‌دار**

نتیجه را مثل سایر اسکرین‌شات‌های ریشه (`test_*.png`) ذخیره کن و در گزارشِ پایانی به‌صورت «کدام تم/حالت در کدام گزینه چه شد» بنویس. اگر جایی متنِ باکس با `azToolbarInk` قابل‌خوانی نبود (تداخلِ رنگی)، آن را گزارش کن و دنبالِ راهِ بی‌خطر قرائت کن.

- [ ] **Step 4: کمیت (اگر تغییری لازم شد)**

اگر گزینه‌ای نیاز به اصلاح داشت، همان اصلاحِ کوچک را با یک کمیتِ جدا ثبت کن؛ وگرنه از کمیت صرف‌نظر کن (چیزی به‌جز لوح‌عکسی ثبت نمی‌شود).

---

## Self-Review Notes

- **پوششِ spec:** — تنظیمِ جدیدِ independent از `Layouts` ✓ (Task 2/4)، شش دمویِ مشخص ✓ (Task 3)، ساعتِ روز در هر دمو ✓ (Task 4)، زیربخشِ باکس در بخشِ چیدمان با شرح ✓ (Task 5/1)، از دموهای ۵/۶/۷/۸ صرف‌نظر شد ✓.
- **ناپایستارِ متنِ روشن و شب/روز:** کاملاً از طریقِ `HeaderBandLayoutTest` (ممنوعیتِ `textColorPrimary` و رنگِ literal) سنجیده می‌شود؛ این همان قانونی است که `ContrastGuardTest` برای drawableها دارد.
- **کلیدهای رشته در دو زبان:** `StringParityTest` هم کلیدِ جدیدِ من و هم کلید-به-کلیدِ موجود را می‌سنجد؛ Task 1 هر دو را اضافه می‌کند.
- **ارتفاعِ ثابتِ متن:** `LargeTextLayoutTest` روی همهٔ layoutها اجرا می‌شود و Task 3 را مجبور به `wrap_content` نگه می‌دارد.
- **ترتیبِ کامپایل‌شدنی:** Task 3 بلوکِ قدیمیِ هفت‌آیدی را نگه می‌دارد و شش بلوکِ جدیدِ مخفی را کنار آن می‌گذارد، پس بعد از Task 3 کدِ `MainActivity` (که هنوز `binding.textClock` و … را می‌خواند) کامپایل می‌شود. Task 4 هم‌زمان بلوکِ قدیمی را حذف می‌کند و کد را به آیدی‌های جدیدِ پسونددار پیوند می‌دهد — پس هیچ کامیتی پروژه را با ارجاعِ به آیدیِ حذف‌شده نمی‌شکند.
- **نوعِ `headerTexts`:** با فیلدهای غیر-تهیِ `TextView` نگه داشته می‌شود. برای سادگی، Task 3 هر ۷ داده را در هر ۶ بلوک قرار می‌دهد؛ اگر یک بلوک عمداً داده‌ای را نمی‌خواهد، آن را با `View.GONE` روی همان عنصر حل کن نه با حذفِ آیدی.
