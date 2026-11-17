# Implementation contract — toggles, theme picker, bottom nav, qibla page

Project: `C:\Users\edmon\Desktop\azangoo v2.1` (Android, Kotlin, views + viewBinding, minSdk 26,
targetSdk 29, no extra libraries beyond appcompat + core-ktx + localbroadcastmanager).

Source of truth for the visuals: `design/theme-lab.html`, `docs/THEME-CONTRACT.md`,
`design/glass-design.md`, `design/stitch-prompt-main.txt`.
Do not introduce new colour literals in layouts. Every colour is a theme attribute (`?attr/...`).

Hard rules for every agent:

- Own only the files listed in your section. Do not touch any other file.
- No Gradle, no `adb`, no device work. The controller builds.
- Indonesian? No. Kotlin comments in English. User-facing strings in `values/` (English) and
  `values-fa/` (Persian), both files, every new name.
- Persian text: write it into the file, then verify with a script that (a) the file still contains
  U+200C where the word needs ZWNJ, and (b) no code point outside Latin/Persian/Arabic/punctuation/
  digits appears. Report the counts. Do not retype from memory.
- Do not rename or delete existing ids or strings. Add only.

---

## 1. Model additions

### 1.1 Layout style (new, orthogonal to skin)

Storage: `SettingsStore` key `"layout_style"`.

| value | name | what changes on the main screen |
|---|---|---|
| `arc` (default) | Arc | countdown card carries a semicircular gauge drawn by a custom View; big countdown under it |
| `minimal` | Minimal | no card fill/shadow; the next-prayer block is plain text over a hairline rule; rows separated by hairline dividers |
| `celestial` | Celestial | hero band gets a star field drawable behind the card; the card is glass |

Sk stored value that is not one of the three falls back to `arc`, exactly like `skin` falls back to
glass. Constant list: `SettingsStore.LAYOUTS = listOf("arc", "minimal", "celestial")`,
`SettingsStore.LAYOUT_ARC = "arc"`.

### 1.2 Theme picker screen

New activity `ThemePickerActivity` (package `com.azangoo.adhan.ui`), registered in the manifest
with `parentActivityName=".ui.MainActivity"`, `exported="false"`, and the same `configChanges`
list every other activity carries.

Screen content, top to bottom:
1. Toolbar bar identical to `activity_settings.xml`'s toolbar (back button + `toolbar_title`).
2. Section header: `section_skin` (new string), then one row per skin, each row a horizontal card
   with a small colour swatch (three 12dp circles using `@color/<skin>_primary`,
   `@color/<skin>_hero_top`, `@color/<skin>_hero_bottom`), the skin name from the existing
   `skin_glass`, `skin_kashi`, `skin_celestial`, `skin_ink` strings, and a check mark
   `@drawable/ic_check` shown only on the active skin.
3. Section header: `section_layout` (new string), then one row per layout with the name from
   `layout_arc`, `layout_minimal`, `layout_celestial` (new strings) and the same check mark.
4. A footer hint `theme_picker_hint` (new string).

Behaviour: tapping any row writes the setting and calls `(application as App).onSkinChanged()`
so every live screen re-inflates, then rebuilds this screen's own list to move the check mark.

### 1.3 Bottom navigation on the main screen

Four destinations, `activity_main.xml` gains a bottom bar of four equally-weighted items:

| id | label string | icon drawable | action |
|---|---|---|---|
| `nav_times` | `nav_times` (new) | `ic_nav_times` (new) | nothing (already here); shown as active |
| `nav_qibla` | `nav_qibla` (new) | `ic_nav_qibla` (new) | opens `QiblaActivity` |
| `nav_theme` | `nav_theme` (new) | `ic_nav_theme` (new) | opens `ThemePickerActivity` |
| `nav_settings` | `nav_settings` (new) | `ic_nav_settings` (new) | opens `SettingsActivity` |

The existing bottom button row (`button_location`, `button_settings`) is removed from the layout
and its two click listeners removed from `MainActivity`. The other existing ids stay exactly as
they are.

### 1.4 Qibla page

New activity `QiblaActivity`, manifest entry like the others. Layout has:
- the same toolbar (back + `toolbar_title`, title string `qibla_title` (new)),
- a dial: a circular `View` (`az_compass_dial`) 240dp, drawn by a custom View class,
- the bearing line: `qibla_bearing` existing string, reused,
- one explanation line `qibla_hint` (new).

The dial draws on a `Canvas`: outer ring, N/E/S/W ticks, a gold needle rotated by the bearing from
`Qibla.bearing(ScheduleRepository.get(this).coordinates())`. No sensors. If the call throws, the
needle points north and the text shows `—`.

---

## 2. File sets

### Agent R1 — string and icon resources only
Files you own:
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/values-fa/strings.xml`
- `app/src/main/res/drawable/ic_nav_times.xml`, `ic_nav_qibla.xml`, `ic_nav_theme.xml`,
  `ic_nav_settings.xml`, `ic_check.xml`, `ic_bell_on.xml`, `ic_bell_off.xml`
- `app/src/main/res/drawable/bg_nav_bar.xml`, `bg_nav_pill.xml`, `bg_swatch.xml`
- `app/src/main/res/drawable/bg_hero_sky_stars.xml` (star field overlay for the celestial layout)

New string names, all in both locales:
`section_skin, section_layout, theme_picker_hint, layout_arc, layout_minimal, layout_celestial,
nav_times, nav_qibla, nav_theme, nav_settings, qibla_title, qibla_hint, theme_back, prayer_alarm_on,
prayer_alarm_off`

Rules:
- Icons are 24dp vector drawables, `android:tint="?attr/colorPrimary"` is NOT baked in; the tint is
  applied in the layout so the nav bar can dim inactive items.
- `bg_nav_bar`: a solid `?attr/azSurface`, top 1dp `?attr/azStrokeEdge` line, no radius.
- `bg_nav_pill`: rounded 14dp `?attr/azRowSelected` — the active nav item background.
- `bg_swatch`: 12dp circle, solid `?attr/azStrokeEdge`, used as a ring around each skin swatch.
- `bg_hero_sky_stars`: tiled 1dp stars at low alpha over transparent, tileMode repeat.
- Persian text follows the existing vocabulary in `values-fa` (e.g. «پوستهٔ رنگ» already means skin).
  Read that file first and match its register.

### Agent L1 — layouts only
Files you own:
- `app/src/main/res/layout/item_prayer_time.xml` (add the toggle)
- `app/src/main/res/layout/activity_main.xml` (restructure for the bottom bar)
- new: `app/src/main/res/layout/activity_theme_picker.xml`, `item_theme_card.xml`,
  `activity_qibla.xml`

Pinned ids the Kotlin side will bind to — do not rename:
- `item_prayer_time.xml` adds `prayer_toggle` (an `ImageButton`, `?attr/selectableItemBackgroundBorderless`,
  40dp, `src` = `@drawable/ic_bell_on`, placed after `prayer_time`).
- `activity_main.xml` adds `nav_bar`, `nav_times`, `nav_qibla`, `nav_theme`, `nav_settings`,
  and `header_band` (a `FrameLayout` id on the header block so the celestial layout can put the
  star field behind it). Keeps: `text_city, text_hijri, text_gregorian, text_method, card_next,
  text_next_prayer, text_next_day, text_countdown, text_next_at, progress_next, group_playing,
  group_welcome, button_use_location, button_choose_city, times_container, text_imsak,
  text_midnight, text_qibla, group_health, text_health, button_health, button_location`.
  `button_settings` is REMOVED.
- `activity_theme_picker.xml`: `button_back, toolbar_title, picker_container`.
- `item_theme_card.xml`: `theme_swatch_a/b/c`, `theme_name`, `theme_check`.
- `activity_qibla.xml`: `button_back, toolbar_title, az_compass_dial, text_qibla_hint`.

Structure of `activity_main.xml`: root `LinearLayout` vertical,
child 1 = the existing `ScrollView` with `layout_weight="1"`,
child 2 = `<include layout="@layout/bg_nav_bar" ...>`? No — put the four items inline in a
`LinearLayout` with the `bg_nav_bar` background and 56dp min height.

Do not change text, sizes or colours of anything you were not asked to change. Keep every existing
`?attr/...` colour reference as it is.

### Agent K1 — settings, intents, manifest, theme picker activity
Files you own:
- `app/src/main/kotlin/com/azangoo/adhan/data/SettingsStore.kt` (add `layoutStyle` only)
- new `app/src/main/kotlin/com/azangoo/adhan/ui/Layouts.kt`
- new `app/src/main/kotlin/com/azangoo/adhan/ui/ThemePickerActivity.kt`
- `app/src/main/kotlin/com/azangoo/adhan/Intents.kt` (add `themePicker`, `qibla`)
- `app/src/main/AndroidManifest.xml` (register both new activities)

`Layouts.kt` mirrors `Skins.kt`: `const val ARC/MINIMAL/CELESTIAL`, `fun isArc(String)` etc.
`SettingsStore.layoutStyle` validates against `LAYOUTS` and falls back to `LAYOUT_ARC`.
`ThemePickerActivity` inflates `activity_theme_picker.xml`, builds rows from
`item_theme_card.xml`, and on tap writes `settings.skin` or `settings.layoutStyle` then calls
`(application as App).onSkinChanged()`.

### Agent K2 — main screen behaviour and qibla activity
Files you own:
- `app/src/main/kotlin/com/azangoo/adhan/ui/MainActivity.kt`
- new `app/src/main/kotlin/com/azangoo/adhan/ui/QiblaActivity.kt`
- new `app/src/main/kotlin/com/azangoo/adhan/ui/CompassDialView.kt`
- new `app/src/main/kotlin/com/azangoo/adhan/ui/ArcGaugeView.kt`

`MainActivity`:
- `buildRows()` gains the toggle: for every prayer except `SUNRISE`, `prayer_toggle` visibility
  VISIBLE, `isSelected = settings.isEnabled(prayer)`, `contentDescription` from
  `prayer_alarm_on`/`prayer_alarm_off`, `imageResource` = `ic_bell_on` when on else `ic_bell_off`,
  `alpha` 1f when on else 0.4f; click → `settings.setEnabled(prayer, !current)`,
  `AlarmScheduler.rescheduleAll(this, "toggle")`, update that one row's visuals in place (no full
  rebuild, so the list does not jump). For `SUNRISE` the toggle is INVISIBLE.
- the row's own click must no longer fire when the toggle is tapped (the toggle consumes it).
- `renderRows` stops dimming the whole row alpha; the disabled state is carried by the toggle.
- Layout differences: when `Layouts` says minimal, `card_next` background is cleared
  (`setBackgroundResource(android.R.color.transparent)`), `progress_next` is INVISIBLE, and the
  countdown is left as text; when arc, `progress_next` stays GONE and `ArcGaugeView` (id
  `arc_gauge`, added by L1 inside `card_next` — coordinate through the contract, not by editing
  the layout yourself) is VISIBLE with `setProgress(progressOf(...)/1000f)` and
  `setLabel(countdown text)`; when celestial, `header_band` gets the star drawable background.
- nav clicks: `nav_qibla` → `startActivity(Intents.qibla(this))`, `nav_theme` →
  `Intents.themePicker(this)`, `nav_settings` → `Intents.settings(this)`, `nav_times` → no-op.
  Active item (`nav_times`) carries `bg_nav_pill` and full alpha; the others 0.55 alpha.

`ArcGaugeView`: draws a 180° arc track plus a filled arc for the given progress, dot at the end,
text label centred under it. Colour from `?attr/colorPrimary`, track from `?attr/azStrokeEdge`.
No allocation in `onDraw`.

`CompassDialView`: draws ring, 4 cardinal ticks, gold needle at `bearing` degrees (0 = north up).
Setter `setBearing(Float)`; invalidate only when the value changes.

`QiblaActivity`: computes the bearing in `onCreate` via `Qibla.bearing(...)`, feeds the view,
sets `text_qibla_hint` and the `qibla_bearing` string.

---

## 3. Pinned extra layout requirement for L1

`card_next` must contain, in this order: `text_next_prayer`, `text_next_day`, `text_countdown`,
`text_next_at`, `<com.azangoo.adhan.ui.ArcGaugeView android:id="@+id/arc_gauge" ... GONE/>`,
`progress_next`.

---

## 4. Acceptance gates (controller runs them)

| # | gate | proof |
|---|---|---|
| G1 | compiles | `:app:assembleDebug` SUCCESSFUL |
| G2 | no raw colours in new layouts | grep for `@color/` in `res/layout` = 0 hits outside swatches |
| G3 | string parity | every new name present in both `values` and `values-fa` |
| G4 | Persian integrity | ZWNJ count > 0, zero foreign-script code points in `values-fa/strings.xml` |
| G5 | unit tests | `:app:testDebugUnitTest` all green |
| G6 | ids agree | every `binding.<id>` in Kotlin exists in the layout |

Not gated, and stated plainly: no device run, because no emulator/phone is attached from the
controller's side in this session. That must be reported as an unverified item, never as passing.
