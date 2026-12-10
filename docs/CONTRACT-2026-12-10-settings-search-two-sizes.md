# CONTRACT — Settings accordion + full search, and widgets reduced to 4x1 / 2x2

Date: 2026-12-10
Owner: controller (this session). Read this whole file before editing anything.

## 0. Rules for every agent

- Work only on the files listed for your dispatch. Other files belong to other agents.
- Do not run Gradle, do not install, do not use a device, do not commit. The controller builds and commits.
- Do not reformat untouched code. Keep the existing comment voice (short, factual, explains why).
- All user-visible text comes from resources, never a Kotlin literal. Every new string is added to
  BOTH `app/src/main/res/values/strings.xml` (English) and `app/src/main/res/values-fa/strings.xml`
  (Persian), same `name`, Persian text right-to-left.
- All colours and surfaces come from the theme tokens (`?attr/azSurface`, `?attr/azCard`, `?attr/azRow`,
  `?attr/azRowElevation`, `?attr/colorPrimary`, `?android:attr/textColorPrimary/Secondary`). No hardcoded
  hex in layouts. Widget skins are the one exception: they use `@color/widget_*` as today.
- RTL: use `layout_marginStart/End`, `paddingStart/End`, `gravity="start|end"`. Anything LTR (times,
  numbers) stays in the widget's existing bidi-safe formatting.
- `item_section.xml` is also inflated by `ThemePickerActivity` and `WidgetPickerActivity`, which set only
  `section_title`. So `section_subtitle`, `section_chevron` and `section_icon` default to `GONE` and
  everything must survive being inflated without them.
- `item_setting_value.xml` is also inflated by `AboutActivity` and must keep `@+id/setting_title` and
  `@+id/setting_value`. `item_setting_switch.xml` must keep a `@+id/setting_value` TextView that has no
  `maxLines` and no `ellipsize` (`LocationControlsTest` parses both facts).
- `activity_main.xml` includes `include_settings_content.xml` too, so the search field must live inside
  that include, not in `SettingsActivity`.

## 1. Settings: categories

`SettingsPanelController` renders all rows into `binding.settingsContainer` (inside `settings_scroll`).
Each category is a card header + a body container. Body is `GONE` until the header is tapped.

Enum `SettingsCategory` (new, in `SettingsPanelController.kt` or a small `SettingsCategory.kt` owned by
the same agent) with: stable `id: String`, `titleRes: Int`, `iconRes: Int`.

Order and contents (row order matters; keep today's order inside each group):

1. `location` — `section_location`, `ic_setting_location`
   - `pref_position` value row (city picker)
   - `pref_use_gps` switch with `setting_value` = location status / city label
2. `calculation` — `section_calculation`, `ic_setting_calculation`
   - `pref_method`, `pref_asr` value rows, `pref_imsak` stepper
3. `prayers` — `section_prayers`, `ic_setting_prayers`
   - for each `Prayer.alarmOrder`: prayer switch, `pref_reminder_before`, `pref_sound`,
     `pref_vibrate` switch, `vibrate_pattern` (only when vibrate on), `flash` switch,
     `sound_vibrate_only` action (only when not already vibrate-only). All children `indent = true`.
4. `sound` — `section_sound`, `ic_setting_sound`
   - `pref_stop_preview` action, `pref_volume` slider, `pref_vibrate` switch,
     `always_use_speaker` switch + its description text row, `pref_quiet_mode` switch
5. `adhan_screen` — `section_adhan_screen`, `ic_setting_adhan`
   - `pref_launch_mode`, `pref_auto_dismiss`, `pref_keep_screen_on`, `pref_adhan_now` action
6. `overlay` — `section_overlay`, `ic_setting_overlay`
   - `pref_overlay_ticker` switch + `overlay_explained` text row
7. `display` — `section_display`, `ic_setting_display`
   - `pref_24h`, `pref_show_hijri`, `pref_show_extras` switches, `pref_language`,
     `section_style`, `section_layout`, `widget_section` (opens `WidgetPickerActivity`),
     `skin_applied_hint` text row, `pref_theme`, `pref_font_family`, `pref_font_size` value rows
8. `diagnostics` — new `section_diagnostics`, `ic_setting_support`
   - `pref_health` (opens permission health) and `prayer_log_row` (opens prayer log)
   - this category always exists, even when the support block is hidden
9. `support` — `section_support`, `ic_setting_support`, only when
   `FeatureFlags.supportVisible(BuildConfig.DEBUG)` (unchanged condition)
   - `donate_row`, `report_row`, debug preview switch + hint (unchanged)
10. `update` — `section_update`, `ic_setting_update`, only when
    `AppUpdateChecker.isSupported(activity)` (unchanged condition)
    - `update_row`
11. `about` — `section_about`, `ic_setting_about`
    - `about_row_title`

Header subtitle (a short live summary, `GONE` when empty):
- location → `positionLabel(activity)`
- calculation → method label + `asrLabel()` combined with " · "
- prayers → new `settings_summary_prayers` ("%1$d of %2$d enabled" / «%1$d از %2$d وعده فعال») using
  `Prayer.alarmOrder.count { settings.isEnabled(it) }`
- sound → `percent_value` of `settings.volume` or `volume_device`
- adhan_screen → `launchModeLabel()`
- display → `styleLabel()` + " · " + `layoutLabel()`
- update → `BuildConfig.VERSION_NAME` (no new string needed)
- others → no subtitle

Every row builder takes the category (or writes into the current category body) and registers its
search text. Suggested internals (agent may reshape as long as behaviour and ids match):

```
private var currentBody: LinearLayout? = null
private data class RowEntry(val view: View, val category: SettingsCategory, val haystack: String)
private val rowEntries = ArrayList<RowEntry>()
private val expanded = LinkedHashSet<String>()   // category ids, survives build()
private var searchQuery = ""
```

## 2. Settings search

New pure module `app/src/main/kotlin/com/azangoo/adhan/ui/SettingsSearch.kt` (agent B, JVM-testable,
no Android imports):

```
object SettingsSearch {
    fun normalize(text: String): String
    fun matches(query: String, haystack: String): Boolean   // true when query is blank
    fun matchesAny(query: String, haystacks: List<String>): Boolean
}
```

`normalize`:
- lowercase with `Locale.ROOT`
- unify Arabic/Persian letters: ي→ی, ك→ک, ة/ۀ→ه, أ/إ/آ/ٱ→ا, ؤ→و, ئ→ی
- drop harakat U+064B..U+0652, U+0670, tatweel U+0640, ZWNJ U+200C and ZWJ U+200D
- map Persian digits ۰..۹ and Arabic-Indic ٠..٩ to ASCII 0..9
- collapse all whitespace runs to one space, trim

`matches`: normalize both, split the query on spaces; every token must appear as a substring of the
haystack. Blank query → true.

Haystack for a row = normalized-concatenation of: category title, row title, current value label,
prayer name when the row is a per-prayer child, plus optional keyword literals declared next to the
row (for example `GPS`, `اذان`, `widget`, `فونت`, `پوسته`, `قمری`, `طلوع`, `لرزش`, `فلاش`, `امساک`,
`ساعت`, `زبان`, `تم`, `دانلود`, `بروزرسانی`). `textRow` hints register their own text.

UI (`include_settings_content.xml`, agent A creates, controller wires):

```
LinearLayout (vertical, root)
  LinearLayout id=settings_search_bar  (card background)
    ImageView  id=settings_search_icon  (ic_search, end)
    EditText   id=settings_search       (weight 1, hint settings_search_hint, inputType=text,
                                         imeOptions=actionSearch, maxLines=1, background=null)
    ImageView  id=settings_search_clear (ic_close, start, 32dp, GONE)
  FrameLayout weight=1
    ScrollView id=settings_scroll
      LinearLayout id=settings_container
    LinearLayout id=settings_empty (GONE, centered)
      ImageView/TextView settings_empty_text (settings_search_empty)
      Button settings_empty_clear (settings_search_clear)
```

Behaviour:
- typing filters live (no debounce needed, ~120 rows); the search bar is never rebuilt, so focus and
  keyboard survive.
- blank query: restore accordion mode, each category body visible only if its id is in `expanded`,
  all rows visible, hints visible, chevron points to the collapsed direction.
- non-blank query: a category is visible when its title matches or any of its rows/hints match.
  Visible categories are forced open (body VISIBLE, chevron open) without mutating `expanded`.
  When the category title matches, all its rows show; otherwise only matching rows/hints show.
  Per-prayer children that match also keep their prayer's name in the haystack and show the prayer
  name in the row title (`"$prayerName · $rowTitle"`) so the user knows which prayer it belongs to.
- nothing matches: `settings_empty` VISIBLE, `settings_scroll` GONE.
- clear button (both in the bar and in the empty state) empties the query and restores accordion mode.
- header tap toggles `expanded` and the body; when a search is active, tapping a header is a no-op
  (results are already open).
- `onSaveInstanceState` persists the query and the expanded ids; restore them in `initIfNeeded`.

New strings (both locales):
`settings_search_hint`, `settings_search_clear`, `settings_search_empty`, `section_diagnostics`,
`settings_summary_prayers`.

## 3. Settings visuals (agent A)

New drawables in `app/src/main/res/drawable/` (theme tokens only):
- `bg_settings_card.xml` — ripple over a rounded rectangle (`?attr/azCard`, radius 14dp, 1dp
  `?attr/azRow` border is optional). Used by both row layouts.
- `bg_settings_header.xml` — ripple over a rounded rectangle (`?attr/azSurfaceMuted` or `?attr/azCard`,
  radius 14dp). Used by `item_section.xml`.
- `bg_settings_pill.xml` — rounded capsule (min radius 16dp), fill `?attr/azRow`, 1dp border
  `?attr/colorPrimary` at low alpha is not possible with tokens, so use a solid `?attr/azRow` fill and
  rely on `?attr/colorPrimary` text.
- `ic_search.xml`, `ic_close.xml`, `ic_chevron.xml` (24dp vectors, `#FF000000` fill; tinted in layout),
  `ic_setting_location.xml`, `ic_setting_calculation.xml`, `ic_setting_prayers.xml`,
  `ic_setting_sound.xml`, `ic_setting_adhan.xml`, `ic_setting_overlay.xml`, `ic_setting_display.xml`,
  `ic_setting_support.xml`, `ic_setting_update.xml`, `ic_setting_about.xml`.

`item_section.xml` → a card header:
- root `LinearLayout` horizontal, `background=@drawable/bg_settings_header`, margins
  start/end `@dimen/screen_margin`, top 6dp, min height 56dp, padding 14dp, gravity center_vertical.
- `ImageView id=section_icon` 24dp, `tint=?attr/colorPrimary`, `visibility=gone`.
- vertical block weight 1: `TextView id=section_title` (bold, `?attr/colorPrimary`, `@dimen/text_body`),
  `TextView id=section_subtitle` (`@dimen/text_caption`, `?android:attr/textColorSecondary`,
  maxLines 1, ellipsize end, visibility gone).
- `ImageView id=section_chevron` 20dp, `src=@drawable/ic_chevron`, `visibility=gone`. Controller rotates
  it 90° for "open" or swaps `scaleY`; simplest: controller sets rotation 0 (closed, pointing to the end
  in RTL) and 90/`-90` (open). Do not hardcode a direction in XML beyond the default.

`item_setting_value.xml` → card row:
- root margins start/end 12dp, top 6dp, background `@drawable/bg_settings_card`, elevation
  `?attr/azRowElevation`, padding 14dp, min height `@dimen/row_height`, gravity center_vertical.
- `setting_title` weight 1 (`@dimen/text_body`, `?android:attr/textColorPrimary`).
- `setting_value` becomes the pill: `background=@drawable/bg_settings_pill`, padding start/end 12dp,
  min height 32dp, gravity center, `@dimen/text_caption`, `?attr/colorPrimary`, maxLines 1,
  ellipsize end. Keep the id.

`item_setting_switch.xml` → same card, title weight 1, optional `setting_value`
(`@dimen/text_caption`, `?android:attr/textColorSecondary`, no maxLines/ellipsize, wrap), then
`SwitchCompat id=setting_switch`. Keep switch `clickable=false` / `focusable=false`.

`item_setting_text.xml` → muted hint, start/end padding = `@dimen/screen_margin` + 8dp, size
`@dimen/text_caption`, no card, lineSpacingMultiplier 1.15.

Also restyle `item_setting_stepper.xml` and `item_setting_slider.xml` minimally (same card background,
same margins) so a category body looks consistent. Do not change their ids.

## 4. Widgets: only two sizes

`SLIM` = 4x1 narrow bar, `SQUARE` = 2x2 square. Nothing else.

Files to delete (agent D):
- `app/src/main/kotlin/com/azangoo/adhan/widget/NextPrayerWidgetProvider.kt`
- `app/src/main/kotlin/com/azangoo/adhan/widget/FullPrayerWidgetProvider.kt`
- `app/src/main/res/xml/next_prayer_widget_info.xml`
- `app/src/main/res/xml/widget_full_info.xml`
- all twelve `app/src/main/res/layout/widget_d01_calm.xml` … `widget_d12_full.xml`
- `app/src/main/res/layout/widget_next_prayer.xml` (fallback card) — the renderer builds the slim shell
  as its fallback instead
- unused widget-only drawables may stay; do not delete drawables used by other files.

`WidgetProvider` (agent D1) becomes exactly:
```
enum class WidgetProvider(val prefKey: String) { SLIM("slim"), SQUARE("square") }
```
`WidgetStyle` keeps its twelve entries and their stable `key` values (`d01`…`d12`), loses the
`provider` field and `STANDARD_CHOICES`; add `val ALL: List<WidgetStyle> = entries`. Defaults:
`SLIM -> DEMO_3`, `SQUARE -> DEMO_4`. `WidgetPrefs.styleFor` must fall back safely for unknown stored
keys (already does through `fromKey`).

Metadata XML (agent D2):
- `widget_slim_info.xml`: `targetCellWidth=4`, `targetCellHeight=1`, `minWidth=250dp`,
  `minHeight=40dp`, `resizeMode="none"` (fixed size: the user asked for exactly two sizes),
  `initialLayout=@layout/widget_shell_slim`.
- `widget_square_info.xml`: `targetCellWidth=2`, `targetCellHeight=2`, `minWidth=110dp`,
  `minHeight=110dp`, `resizeMode="none"`, `initialLayout=@layout/widget_shell_square`.
- `AndroidManifest.xml`: keep only the two receivers (`SlimPrayerWidgetProvider`,
  `SquarePrayerWidgetProvider`) with the same private exported=false pattern and the matching
  meta-data. Update the comment above them to say there are two sizes.
- `WidgetUpdater`: `updateAll` loops `WidgetProvider.entries`, `classNameFor` maps only the two
  providers; `buildViews(context, provider)` → `WidgetRenderer.render(context, WidgetPrefs.styleFor(context, provider), provider)`.
  Delete the no-arg `buildViews` and the `STANDARD` fallback path.

### 4.1 Shell layouts (agent D3), id contract

Two new layouts with `match_parent`/`match_parent` root and no fixed size.

`widget_shell_slim.xml` (narrow bar, one row):
`widget_root` (horizontal, padding 10dp/5dp, gravity center_vertical, background set at runtime)
- `widget_ribbon` View 3dp x match_parent, accent colour, `layout_marginEnd=8dp`
- `widget_clock` TextClock (12/24 per settings), 16sp bold
- vertical block weight 1, marginStart 8dp:
  - `widget_date` TextView 10.5sp bold, maxLines 1, ellipsize end
  - `widget_caption` TextView 9.5sp, maxLines 1, ellipsize end
- vertical block `widget_prayer_box` gravity end, marginStart 6dp:
  - `widget_prayer` TextView 10sp
  - `widget_time` TextView 12sp bold
- `button_zikr_count` Button, minHeight 28dp, minWidth 0, paddingStart/End 8dp, textAllCaps false,
  9.5sp bold, background `@drawable/widget_counter_pill`

`widget_shell_square.xml` (2x2):
`widget_root` (vertical, padding 10dp, gravity center_horizontal, background set at runtime)
- `widget_ribbon` View match_parent x 3dp, accent colour, marginBottom 6dp
- `widget_clock` TextClock 18sp bold
- `widget_date` TextView 10sp, gravity center, maxLines 1, ellipsize end, marginTop 2dp
- `widget_nearest` TextView 9sp, gravity center, maxLines 1, ellipsize end, marginTop 2dp
- `widget_prayer_box` horizontal weight 1 gravity center: `widget_prayer` 11sp bold,
  `widget_time` 12sp bold marginStart 4dp
- `button_zikr_count` Button match_parent, minHeight 28dp, 9.5sp bold,
  background `@drawable/widget_counter_pill`

Fonts: `@font/vazir` on every text view (as today). Colours are assigned at runtime from the skin, so
XML defaults may be `@color/widget_ink`; the renderer overrides.

### 4.2 Skins (agent D1: `WidgetSkins.kt`)

New pure file `app/src/main/kotlin/com/azangoo/adhan/widget/WidgetSkins.kt`:

```
enum class CaptionMode { SUB_DATES, OCCASIONS, CITY, TIMES, NONE }
data class WidgetSkin(
    @DrawableRes val background: Int,
    @ColorRes val ink: Int,
    @ColorRes val softInk: Int,
    @ColorRes val accent: Int,
    val captionMode: CaptionMode,
    val zikrAlwaysVisible: Boolean = false
)
object WidgetSkins { fun forStyle(style: WidgetStyle): WidgetSkin }
```

Mapping (existing colours only):

| style | background | ink | soft | accent | caption | notes |
|---|---|---|---|---|---|---|
| DEMO_1 | widget_bg_teal | widget_ink | widget_ink_soft | widget_accent | SUB_DATES | |
| DEMO_2 | widget_bg_kashi | widget_ink | widget_ink_soft | widget_kashi_accent | OCCASIONS | |
| DEMO_3 | widget_bg_amoled | widget_hc_ink | widget_ink_soft | widget_amoled_accent | SUB_DATES | |
| DEMO_4 | widget_bg_teal | widget_ink | widget_ink_soft | widget_accent | SUB_DATES | |
| DEMO_5 | widget_bg_amoled | widget_hc_ink | widget_hc_ink | widget_hc_accent | NONE | |
| DEMO_6 | widget_bg_glass | widget_ink | widget_ink_soft | widget_accent | SUB_DATES | |
| DEMO_7 | widget_bg_kashi | widget_ink | widget_ink_soft | widget_kashi_accent | CITY | |
| DEMO_8 | widget_bg_teal | widget_ink | widget_ink_soft | widget_accent | TIMES | |
| DEMO_9 | widget_bg_kashi | widget_ink | widget_ink_soft | widget_kashi_accent | NONE | zikrAlwaysVisible |
| DEMO_10 | widget_bg_paper | widget_paper_ink | widget_paper_soft | widget_paper_accent | SUB_DATES | |
| DEMO_11 | widget_bg_celestial | widget_ink | widget_ink_soft | widget_celestial_accent | OCCASIONS | |
| DEMO_12 | widget_bg_teal | widget_ink | widget_ink_soft | widget_accent | TIMES | |

`TIMES` caption = "fajr time · maghrib time" built from `WidgetData.strip5`; keep it bidi-isolated the
same way the renderer already formats times.

### 4.3 Renderer (agent E)

`WidgetRenderer` public API becomes:
- `fun layoutFor(provider: WidgetProvider): Int` → the two shells.
- `fun render(context: Context, style: WidgetStyle, provider: WidgetProvider): RemoteViews`
  — background + ribbon + clock + date + caption + prayer/time + zikr pill, sized per provider.
- `fun fallback(context: Context): RemoteViews` — slim shell with the app name in `widget_date` and
  empty other texts.
Delete the twelve `fillD**` functions and the id arrays that only they used (`STRIP5/STRIP6/WEEK_*`).
Keep every helper the new renderer calls. Honour:
- `WidgetPrefs.showClock/showSubDates/showNearest/showOccasions/showZikr/showNextPrayer`, font scale,
  text colour override, accent override. `showAyah` is no longer rendered; leave its pref untouched.
- `zikrCount` + `WidgetPrefs.incrementZikrCount` via `ACTION_WIDGET_ZIKR_INC`; the pill label includes
  the count. Counter style picks the pill background (`widget_counter_pill`, `_circle`, `_thumb`,
  `_explicit`) and the label prefix stays resource text.
- root click → main app (`RC_MAIN`); pill click → zikr increment (`RC_ZIKR_INC`).
- all texts use the skin's colour, `applyScaledText` for font scale, `@font/vazir` is already in XML.
- never write an id a shell does not declare.

## 5. Widget picker (agent F)

- `activity_widget_picker.xml`: add a size switch under the toolbar band, before `pin_block`:
  horizontal, two pills `button_size_slim` / `button_size_square` (`@string/widget_size_slim`,
  `@string/widget_size_square`), selected one uses `?attr/azButtonFilled`, the other `?attr/azButton`.
  Both `minHeight=@dimen/button_height`, weight 1.
- `WidgetPickerActivity`: `selectedProvider` (default SLIM), size buttons rebuild the list; one section
  (no per-size headers) listing all twelve styles for the selected size; check mark = `styleFor(selectedProvider)`;
  preview calls `WidgetRenderer.render(this, style, selectedProvider)`; preview height
  SLIM=64dp / SQUARE=156dp, square preview width = 156dp; apply stores for `selectedProvider`;
  pin uses the two remaining provider classes; `PROVIDERS` list = slim+square.
  Remove imports of deleted providers and `WidgetProvider.STANDARD/FULL` branches everywhere.
- `item_widget_customizer.xml`: delete the `check_show_ayah` row (no shell shows an ayah) and its
  `bindCheck` call. Keep every other control working.
- Strings: `widget_style_d03` → "Minimal Dark (Clock + Zikr)" / «مینیمال تیره (ساعت و ذکر)»,
  `widget_style_d04` → "Teal Square (Clock + Zikr)" / «مربعی فیروزه‌ای (ساعت و ذکر)»,
  `widget_style_d12` → "Comprehensive Spiritual" / «معنوی جامع» (drop the size suffix).
  `widget_picker_hint` → explain that the same style is available in both sizes.
  `widget_size_slim` / `widget_size_square` stay as the 4x1 / 2x2 labels.

## 6. Tests (agent G)

Rewrite `app/src/test/kotlin/com/azangoo/adhan/widget/WidgetStyleLayoutContractTest.kt` to:
1. `providers_are_exactly_two`: `WidgetProvider.entries.map { it.prefKey } == listOf("slim", "square")`.
2. `every_style_has_a_skin`: `WidgetStyle.entries.all { WidgetSkins.forStyle(it) != null }` (the function
   is non-null by type; assert the mapping covers all entries and that backgrounds differ for at least
   five styles to prove it is not one constant).
3. `widget_metadata_is_4x1_and_2x2`: parse `widget_slim_info.xml` and `widget_square_info.xml`, assert
   `targetCellWidth/Height` are `4/1` and `2/2`, and that `next_prayer_widget_info.xml` /
   `widget_full_info.xml` no longer exist.
4. `renderer_writes_only_ids_the_two_shells_declare`: collect every `R.id.*` mentioned in
   `WidgetRenderer.kt`, compare against the union of ids declared in both shell layouts; fail listing
   the unknown ids. Skip ids referenced only for `Intent` extras? There are none — this is a static
   regex check, so only ids of the form `R.id.` count.
5. `both_shells_declare_the_shared_core`: both layouts declare `widget_root`, `widget_ribbon`,
   `widget_clock`, `widget_date`, `widget_caption` (slim) / `widget_nearest` (square),
   `widget_prayer_box`, `widget_prayer`, `widget_time`, `button_zikr_count`.

Add `app/src/test/kotlin/com/azangoo/adhan/ui/SettingsSearchTest.kt` (agent B):
- Arabic/Persian letter unification: "اذان" matches "أذان", "كتاب" style kaf/yeh variants, "ي" vs "ی".
- Persian digits: query "۲۴" matches "24"; query "24" matches "۲۴ ساعت".
- ZWNJ: "نوارباریک" matches "نوار باریک".
- harakat are ignored.
- token order does not matter and blank query matches everything.
- non-matching query returns false.

## 7. Acceptance (controller)

- `.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease` green.
- Settings screen: every category collapsed on first open; tapping a header opens only that body;
  changing a switch inside keeps the category open; search finds city, method, every per-prayer child
  (reminder, sound, vibrate, pattern, flash), font, skin, widget row; Persian and English queries both
  work; clearing restores the accordion with the previous open set; empty state shows for nonsense.
- Launcher widget list shows exactly two entries (4x1 and 2x2); all twelve styles render in both;
  no clipping of Persian text in the slim bar; square shows prayer + time + countdown + date.
- Galaxy A15 (`R58X30GS9QJ`) visual pass, RTL, dark and light.
