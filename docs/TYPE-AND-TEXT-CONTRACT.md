# Text readability + font size + Persian font choice

This contract is the only source of truth for this change set. Read it fully before editing.
Repo root: `C:\Users\edmon\Desktop\azangoo v2.1`. Module: `app`. Kotlin only, classic XML views,
viewBinding. **No Compose, no Material, no new Gradle dependency.**

Build commands (the controller runs these; agents must NOT run Gradle):

```
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

---

## 1. The bug that was measured (do not re-diagnose)

Screenshot evidence on the real phone, style `maximal`, night mode, Settings screen.
In one and the same row:

- the value text ("استان البرز") is cream and measures **8.03:1** against the row background;
- the title text ("شهر") is near-black `#040A11` and measures **1.46:1**.

Cause: `?android:attr/textColorPrimary` **is** correctly set by every `Theme.Azangoo.Skin.*`
style (verified for all eight, both day and night files). The problem is that a `TextView`
with **no explicit `android:textColor`** does not fall back to the theme's
`android:textColorPrimary` on this AppCompat/API-29 combination; it keeps the widget's own
default ink (`#DD000000` = near-black). Section captions only looked readable because they
carry an explicit `?attr/colorPrimary` (gold in maximal).

So the fix is **explicit colour on every text view that currently has none** — not a theme edit.
Do not touch `themes.xml`, `attrs.xml`, or any colour value.

## 2. What "readable" means here (gate)

- Body/title text: contrast >= 4.5:1 against the surface it sits on, in all eight styles and
  both modes.
- Large text (>= 24sp, e.g. the countdown) : >= 3.0:1.
- `?android:attr/textColorPrimary` and `?android:attr/textColorSecondary` were already measured
  in `SKINS-CONTRACT.md` §4 against each style's `colorPrimary`/surface; reusing them keeps this
  change inside a palette that is already proven.

Token choice rules for part 1 (follow exactly):

| Where the text sits | Use |
| --- | --- |
| On `?attr/azRow`, `?attr/azCard`, or the plain window background | `?android:attr/textColorPrimary` |
| Already-correct secondary/detail text (leave alone) | `?android:attr/textColorSecondary` |
| Toolbar (sits on `?attr/colorPrimary`) | `?attr/azTextOnPrimary` — already present, do not change |
| Text on a drawn accent circle/fill | stays as is |

---

## 3. Part 1 — file set A (11 layout files, disjoint)

Add **one** attribute, `android:textColor="?android:attr/textColorPrimary"`, to each view listed
below. Do not reformat, reorder, or touch any other attribute or file.

1. `res/layout/activity_main.xml`
   - `@+id/text_next_prayer` (line ~101)
   - `@+id/text_month_title` (line ~175)
   - the two unnamed `TextView`s inside `@+id/group_welcome` (lines ~241 and ~247)
2. `res/layout/activity_permission_health.xml` — `@+id/text_summary`
3. `res/layout/activity_qibla.xml` — `@+id/text_qibla_bearing`
4. `res/layout/item_city.xml` — `@+id/city_name`
5. `res/layout/item_health.xml` — `@+id/health_title`
6. `res/layout/item_prayer_time.xml` — `@+id/prayer_name`
7. `res/layout/item_setting_slider.xml` — `@+id/setting_title`
8. `res/layout/item_setting_stepper.xml` — `@+id/setting_title`, `@+id/stepper_value`
9. `res/layout/item_setting_switch.xml` — `@+id/setting_title`
10. `res/layout/item_setting_value.xml` — `@+id/setting_title`
11. `res/layout/item_theme_card.xml` — `@+id/theme_name`

Verification the agent must do itself (no Gradle): count that every id above now has a
`android:textColor`, and that the count of the string `android:textColor` in each of those files
went up by exactly the number of edits. Print the counts.

---

## 4. Part 2 — font size and Persian font choice

### 4.1 Choices

Font size: four steps, stored as an integer 0..3, default 0 (= system default, 1.00).

| value | label key | fontScale |
| --- | --- | --- |
| 0 | `font_size_normal` | 1.00 |
| 1 | `font_size_large` | 1.15 |
| 2 | `font_size_larger` | 1.30 |
| 3 | `font_size_largest` | 1.45 |

Font family: five choices, stored as a string, default `"default"`.

| value | label key | res |
| --- | --- | --- |
| `"default"` | `font_default` | device default (no override) |
| `"vazir"` | `font_vazir` | `R.font.vazir` |
| `"sahel"` | `font_sahel` | `R.font.sahel` |
| `"shabnam"` | `font_shabnam` | `R.font.shabnam` |
| `"samim"` | `font_samim` | `R.font.samim` |
| `"gandom"` | `font_gandom` | `R.font.gandom` |

The five `.ttf` files are already in `app/src/main/res/font/` (downloaded, glyph-verified,
SIL OFL 1.1). Never copy, rename, or re-download them. Licence texts alone are in
`docs/fonts-src/`.

### 4.2 File set B — plumbing (disjoint from A and C)

**`data/SettingsStore.kt`**
```kotlin
val FONT_FAMILIES = listOf("default", "vazir", "sahel", "shabnam", "samim", "gandom")

var fontFamily: String
    get() = prefs.getString(KEY_FONT_FAMILY, "default")?.takeIf { it in FONT_FAMILIES } ?: "default"
    set(value) = prefs.edit().putString(KEY_FONT_FAMILY, value).apply()

var fontSize: Int
    get() = prefs.getInt(KEY_FONT_SIZE, 0).coerceIn(0, 3)
    set(value) = prefs.edit().putInt(KEY_FONT_SIZE, value.coerceIn(0, 3)).apply()
```
with `private const val KEY_FONT_FAMILY = "font_family"` and `KEY_FONT_SIZE = "font_size"`
next to the other keys. Mirror the comment style of `skin`.

**`ui/Fonts.kt`** (new file, `object Fonts`), with exactly this public API:
```kotlin
object Fonts {
    fun scale(fontSize: Int): Float              // 1.00, 1.15, 1.30, 1.45
    fun overrideStyle(fontFamily: String): Int?  // null for "default", else a style res
    fun typeface(context: Context, fontFamily: String): Typeface?  // null for "default"
    fun withTypefaceScale(context: Context, fontSize: Int): Context
}
```
- `overrideStyle` returns one of five style resources declared in `res/values/themes.xml`:
  `Theme.Azangoo.Font.Vazir` … `.Gandom`, each `parent=""` (no parent) containing only
  `<item name="android:fontFamily">@font/<name></item>`. Declare them in a clearly commented
  block at the end of `themes.xml`. **Do not add anything else to those styles** — they are
  applied with `theme.applyStyle(style, true)` on top of the skin theme.
- `withTypefaceScale(context, fontSize)`: returns a context whose configuration has
  `fontScale = originalFontScale * scale(fontSize)`; return the same context when the scale is
  1.0 (so the default path costs nothing and does not reset a user who has enlarged system text).
  Apply it in exactly ONE place per context chain (App.effectiveContext for the normal path,
  and the non-App fallback inside LocalizedActivity.attachBaseContext), never both: a second
  multiplication turns 1.15 into 1.32.

**`ui/LocalizedActivity.kt`**
- `attachBaseContext` keeps localising through `App.localized()`, and applies the font scale only on
  the fallback branch where the base context is not our `App` (otherwise `App.effectiveContext`
  has already applied it and a second application would square the scale — 1.15 becoming 1.32).
- `onCreate`: after `setTheme(themeRes())` and before `super.onCreate`, add
  `Fonts.overrideStyle(SettingsStore.get(this).fontFamily)?.let { theme.applyStyle(it, true) }`.

**`App.kt`**
- Add `fun onFontChanged()` mirroring `onSkinChanged()` (recreate every live activity).
- Apply the font scale in the app-wide context too: the function that builds the effective app
  context (`effectiveContext`) must also wrap the configuration with `Fonts.scale(...)`, so a
  screen that inflates from `App.localized()` gets the same scale.

**`overlay/OverlayService.kt`**
- It builds a `ContextThemeWrapper`. Apply the font override style the same way
  (`wrapper.theme.applyStyle(Fonts.overrideStyle(...)!!, true)` after construction), and wrap its
  base context with `Fonts.withTypefaceScale`. Leave the rest of the service untouched.

**`ui/MonthGridView.kt`, `ui/CompassDialView.kt`**
- These draw text on a canvas with `* density`, so they ignore the user's text-size choice.
  Replace the text-size uses only (`textSize = …`, `dayPaint.textSize`, `headerPaint.textSize`,
  and the `ch * 0.72f` baseline stays) with `scaledDensity` from the same `displayMetrics`.
  Do **not** change geometry that is measured in dp (radii, stroke widths, paddings).
- In `MonthGridView`, also honour the chosen typeface: resolve `Fonts.typeface(context,
  SettingsStore.get(context).fontFamily)` once in `init` and assign it to `dayPaint` and
  `headerPaint` when it is non-null.

### 4.3 File set C — Settings UI (disjoint from A and B)

**`ui/SettingsActivity.kt`** only. Two new rows in the Display section, both using the existing
`valueRow` helper and writing straight through `SettingsStore`, then calling
`(application as App).onFontChanged()`:

```kotlin
valueRow(R.string.pref_font_family, fontFamilyLabel()) { pickFontFamily() }
valueRow(R.string.pref_font_size, fontSizeLabel()) { pickFontSize() }
```

- `fontFamilyLabel()`: `when (settings.fontFamily)` over the six values → the six labels
  (`R.string.font_default`, `font_vazir`, `font_sahel`, `font_shabnam`, `font_samim`,
  `font_gandom`), falling back to `font_default`.
- `fontSizeLabel()`: `when (settings.fontSize)` 0..3 → `font_size_normal`/`large`/`larger`/
  `largest`.
- `pickFontFamily()` / `pickFontSize()` reuse the existing `singleChoice(...)` helper, exactly
  like `pickTheme()` does; on pick, store the value and call `(application as App).onFontChanged()`.

Every string key used above (`pref_font_family`, `pref_font_size`, `font_default`, `font_vazir`,
`font_sahel`, `font_shabnam`, `font_samim`, `font_gandom`, `font_size_normal`, `font_size_large`,
`font_size_larger`, `font_size_largest`) **already exists** in both `values/strings.xml` and
`values-fa/strings.xml`. Do not add, rename, or translate strings — the controller owns those
files.

---

## 5. Rules for every agent

- Edit only the files in your own file set. If you believe a file outside it must change, stop
  and report instead of editing it.
- No Gradle. No `adb`. No commits. No touching `res/values*/strings.xml`, `colors.xml`,
  `attrs.xml`, or any `res/drawable/*`.
- Match the surrounding comment style: comments explain *why*, and are written in the same
  register as the file's existing comments.
- Report: files changed, one line each with what changed, plus the count checks from §3.
