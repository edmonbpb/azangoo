# Contract — eight appearance styles

Written 2026-11-18. This file is the shared source of truth for every agent working on this change.
Read it fully before touching a file. Do not retype values from memory; copy them from here.

## 1. What is being built

The app has two independent appearance axes and keeps them independent:

| Axis | Values | Storage |
|---|---|---|
| **style** (renamed from "skin") | `skeuo`, `glass`, `neumo`, `clay`, `minimal`, `maximal`, `brutal`, `liquid` | `SettingsStore.skin`, key `"skin"` |
| **composition** | `arc`, `minimal`, `celestial` | `SettingsStore.layoutStyle`, key `"layout_style"` |
| mode | follow system / light / dark | `SettingsStore.darkMode` |

`glass` is the default and is the style the app already ships. Picking a style must never change the
composition, and vice versa.

The stored key stays `"skin"` (not `"style"`) so existing installs keep their value without a
migration. Old values `kashi`, `celestial`, `ink` are already migrated to `glass` by
`SettingsStore.migrateRetiredSkins()`; leave that mechanism alone.

## 2. Mechanism — theme attributes, per-style style names

One theme per style, same layouts. The layouts ask for `?attr/...`; the style in force decides the
concrete value. **Never create a `values-<word>/` folder** — AAPT parses it as a language qualifier
and `resourceConfigurations += listOf("en","fa")` would strip it from the APK silently.

Style names, exact, required in **both** `values/themes.xml` and `values-night/themes.xml`
(except the Adhan variants, which are defined once because the Adhan page is mode-independent):

```
Theme.Azangoo                          parent Theme.AppCompat.DayNight.NoActionBar  (= glass, unchanged)
Theme.Azangoo.Skin                     empty intermediate, must exist
Theme.Azangoo.Skin.Skeuo
Theme.Azangoo.Skin.Glass               parent Theme.Azangoo
Theme.Azangoo.Skin.Neumo
Theme.Azangoo.Skin.Clay
Theme.Azangoo.Skin.Minimal
Theme.Azangoo.Skin.Maximal
Theme.Azangoo.Skin.Brutal
Theme.Azangoo.Skin.Liquid
```

Adhan styles, **values/themes.xml only** (no night copy), because the Adhan page has its own palette
and stays dim in both modes:

```
Theme.Azangoo.Adhan.Skin              empty intermediate, must exist
Theme.Azangoo.Adhan.Skin.Skeuo ... .Glass ... .Neumo ... .Clay ... .Minimal ... .Maximal ... .Brutal ... .Liquid
```

## 3. Attribute set — existing names are frozen, these are added

Existing attributes (do not rename, do not delete, do not change their format):
`azSurface`, `azSurfaceMuted`, `azStrokeEdge`, `azRowSelected`, `azRowPressed`, `azDivider`,
`azTextOnPrimary`, `azTextOnDark`, `azTextOnTeal`, `azTextSecondaryGlass`, `azOk`, `azWarn`,
`azAdhanBg`, `azAdhanAccent`, `azAdhanInk`, `azHeroTop`, `azHeroMid`, `azHeroBottom`, `azCard`,
`azRow`.

New attributes, added to `res/values/attrs.xml` with exactly these names and formats:

| Name | Format | Meaning |
|---|---|---|
| `azHeroBackdrop` | reference | window/hero background drawable for this style |
| `azNavBg` | reference | bottom navigation bar background drawable |
| `azNavPill` | reference | active bottom-nav item pill drawable |
| `azButton` | reference | flat/outline button background drawable |
| `azButtonFilled` | reference | filled button background drawable |
| `azCardElevation` | dimension | elevation for cards, in dp |
| `azRowElevation` | dimension | elevation for prayer rows, in dp |
| `azTextHeadline` | dimension | the clock size (replaces `@dimen/text_headline` in layouts only) |
| `azTextCountdown` | dimension | the countdown size (replaces `@dimen/text_countdown` in layouts only) |
| `azTitleTracking` | float | letter spacing for the clock line, 0 for most styles |

Every one of these must be present in **every** style listed in §2, including
`Theme.Azangoo` and both Adhan styles' base, or inflating that style crashes with
`Resources$NotFoundException`.

## 4. Colour tables — measured, do not "improve" by eye

Every pair below was measured at WCAG contrast >= 4.5:1 on 2026-11-18 with the script in §8.
Changing a value requires re-running that script and pasting the new number here.

`rowsel` is not only a row tint: it also fills the selected nav tab and the pressed state of every
button (`bg_nav_pill_*`, `bg_button_*`). Both draw their ink in `colorPrimary`, so `rowsel` must clear
4.5:1 against `colorPrimary` as well as against the surface. Three values failed that second pair and
were darkened on 2026-11-18: neumo night `#33404E` -> `#28323E` (4.24 -> 5.21), maximal day
`#1F4E7D` -> `#0B2038` (3.55 -> 6.79), brutal night `#FFD400` -> `#2E2E2E` (1.00 -> 9.49). Brutal
night's `rowpr` keeps the gold, because `rowpr` is never a text surface there.

Column meaning: `surface` = `azSurface`; `muted` = `azSurfaceMuted`; `stroke`/`edge` = `azStrokeEdge`
(`stroke` is the frame colour, `edge` the hairline); `rowsel`/`rowpr` = `azRowSelected` /
`azRowPressed`; `text` = `android:textColorPrimary`; `sec` = `android:textColorSecondary` and
`azTextSecondaryGlass`; `prim`/`primd` = `colorPrimary` / `colorPrimaryDark`; `accent` =
`colorAccent`; `onp` = `azTextOnPrimary`; `htop`/`hmid`/`hbot` = `azHeroTop` / `azHeroMid` /
`azHeroBottom`; `onteal` = `azTextOnTeal`; `ok`/`warn` = `azOk` / `azWarn`; `div` = `azDivider`;
`abg`/`aacc`/`aink` = `azAdhanBg` / `azAdhanAccent` / `azAdhanInk`.

### skeuo — Skeuomorphism (brass frames, leather, bevelled buttons)

| token | light | night |
|---|---|---|
| surface | `#FCF4E3` | `#241A11` |
| muted | `#F5E7CB` | `#33261A` |
| stroke | `#7A5A22` | `#8A6A2C` |
| edge | `#8A6A2C` | `#8A6A2C` |
| rowsel | `#F0DDB4` | `#3E2E1C` |
| rowpr | `#EFE0C2` | `#2E2115` |
| text | `#241A0D` | `#F3E4C6` |
| sec | `#5C4A31` | `#C5B08C` |
| prim | `#6B4E1A` | `#D9B45C` |
| primd | `#4A3612` | `#B08F3E` |
| accent | `#C9A227` | `#D9B45C` |
| onp | `#FFF8E7` | `#1A120A` |
| htop | `#3B2A18` | `#1A120A` |
| hmid | `#57402A` | `#2A1D11` |
| hbot | `#FCF4E3` | `#120C07` |
| onteal | `#FBF3E2` | `#F3E4C6` |
| ok | `#1F6B3A` | `#5CC98E` |
| warn | `#8E2318` | `#F2A29B` |
| div | `#3A2A14` | `#3A2A14` |
| abg | `#0B0805` | `#0B0805` |
| aacc | `#D9B45C` | `#D9B45C` |
| aink | `#F3E8D2` | `#F3E8D2` |

### glass — Glassmorphism (the existing palette, unchanged)

Light and night columns are exactly today's `values/colors.xml` and `values-night/colors.xml`
values. Do not change them. Style name is `Theme.Azangoo.Skin.Glass`, parent `Theme.Azangoo` for
light and the night file's own `Theme.Azangoo` for night — i.e. it inherits, and adds nothing.

### neumo — Neumorphism (soft extruded surfaces, dual shadows)

| token | light | night |
|---|---|---|
| surface | `#E9EEF4` | `#232A33` |
| muted | `#DFE5EC` | `#2B333D` |
| stroke | `#FFFFFF` | `#3A444F` |
| edge | `#FFFFFF` | `#3A444F` |
| rowsel | `#D8E1EC` | `#28323E` |
| rowpr | `#E2E8EF` | `#2E3742` |
| text | `#232B36` | `#E3E8EF` |
| sec | `#5A6675` | `#A6B1BF` |
| prim | `#4A5E78` | `#8FA6C4` |
| primd | `#36475C` | `#6B82A0` |
| accent | `#8FA6C4` | `#8FA6C4` |
| onp | `#FFFFFF` | `#0F151C` |
| htop | `#C8D0DC` | `#171C23` |
| hmid | `#DCE2EA` | `#1D232B` |
| hbot | `#E9EEF4` | `#232A33` |
| onteal | `#23303D` | `#E3E8EF` |
| ok | `#2C6B4F` | `#5CC98E` |
| warn | `#9B3A33` | `#F2A29B` |
| div | `#C9D2DC` | `#3A444F` |
| abg | `#0D1116` | `#0D1116` |
| aacc | `#8FA6C4` | `#8FA6C4` |
| aink | `#E8ECF1` | `#E8ECF1` |

### clay — Claymorphism (puffy, very round, warm)

| token | light | night |
|---|---|---|
| surface | `#FFE8D8` | `#33211A` |
| muted | `#FFDCC5` | `#3E2A21` |
| stroke | `#F7B98F` | `#4E352A` |
| edge | `#EFA275` | `#4E352A` |
| rowsel | `#FFD2B5` | `#4A3125` |
| rowpr | `#FFDCC5` | `#3A261D` |
| text | `#3B2116` | `#F6E3D8` |
| sec | `#7C5643` | `#C9A996` |
| prim | `#9C4526` | `#F0A778` |
| primd | `#7A321B` | `#C87F55` |
| accent | `#F0A778` | `#F0A778` |
| onp | `#FFF3E9` | `#241610` |
| htop | `#9A4526` | `#241610` |
| hmid | `#C06235` | `#2E1C14` |
| hbot | `#FFE8D8` | `#33211A` |
| onteal | `#FFF3E9` | `#F6E3D8` |
| ok | `#256B45` | `#5CC98E` |
| warn | `#95261B` | `#F2A29B` |
| div | `#E8C4AC` | `#4E352A` |
| abg | `#160D09` | `#160D09` |
| aacc | `#F0A778` | `#F0A778` |
| aink | `#FFF0E4` | `#FFF0E4` |

### minimal — Minimalism (white, hairlines, large type)

| token | light | night |
|---|---|---|
| surface | `#FFFFFF` | `#15171A` |
| muted | `#F7F7F8` | `#1D2024` |
| stroke | `#E6E6E8` | `#2C3036` |
| edge | `#E6E6E8` | `#2C3036` |
| rowsel | `#F4F4F5` | `#25282D` |
| rowpr | `#FAFAFA` | `#202329` |
| text | `#14161A` | `#F2F3F4` |
| sec | `#6B6F76` | `#9DA1A7` |
| prim | `#14161A` | `#F2F3F4` |
| primd | `#000000` | `#FFFFFF` |
| accent | `#9A9FA6` | `#6D7278` |
| onp | `#FFFFFF` | `#121417` |
| htop | `#F3F3F3` | `#0F1113` |
| hmid | `#F8F8F8` | `#121417` |
| hbot | `#FFFFFF` | `#15171A` |
| onteal | `#14161A` | `#F2F3F4` |
| ok | `#1E6B40` | `#5CC98E` |
| warn | `#8E2318` | `#F2A29B` |
| div | `#E6E6E8` | `#2C3036` |
| abg | `#0C0D0F` | `#0C0D0F` |
| aacc | `#C9CBCF` | `#C9CBCF` |
| aink | `#F4F4F5` | `#F4F4F5` |

### maximal — Maximalism (Persian illumination, lapis + gold)

| token | light | night |
|---|---|---|
| surface | `#16375C` | `#0E2740` |
| muted | `#1D446E` | `#143050` |
| stroke | `#C9A227` | `#C9A227` |
| edge | `#C9A227` | `#C9A227` |
| rowsel | `#0B2038` | `#17395C` |
| rowpr | `#23517F` | `#1A3D62` |
| text | `#F7EBC8` | `#F7EBC8` |
| sec | `#D8C79A` | `#D8C79A` |
| prim | `#C9A227` | `#E3C45C` |
| primd | `#9A7A16` | `#B08F2A` |
| accent | `#C9A227` | `#E3C45C` |
| onp | `#1A1206` | `#14100A` |
| htop | `#0B2038` | `#050F1B` |
| hmid | `#123050` | `#0A1B2C` |
| hbot | `#16375C` | `#0E2740` |
| onteal | `#F7EBC8` | `#F7EBC8` |
| ok | `#8FD6A8` | `#8FD6A8` |
| warn | `#F2A29B` | `#F2A29B` |
| div | `#C9A227` | `#C9A227` |
| abg | `#08182A` | `#08182A` |
| aacc | `#E3C45C` | `#E3C45C` |
| aink | `#F7EBC8` | `#F7EBC8` |

### brutal — Neo-brutalism (thick black lines, hard offset shadows)

| token | light | night |
|---|---|---|
| surface | `#FFFFFF` | `#1A1A1A` |
| muted | `#F2F2F2` | `#232323` |
| stroke | `#111111` | `#FAFAFA` |
| edge | `#111111` | `#FAFAFA` |
| rowsel | `#FFD400` | `#2E2E2E` |
| rowpr | `#E8E8E8` | `#2E2E2E` |
| text | `#111111` | `#FAFAFA` |
| sec | `#333333` | `#B0B0B0` |
| prim | `#111111` | `#FFD400` |
| primd | `#000000` | `#D9B400` |
| accent | `#FFD400` | `#FFD400` |
| onp | `#FFFFFF` | `#111111` |
| htop | `#FFD400` | `#FFD400` |
| hmid | `#FFE066` | `#E6BF00` |
| hbot | `#FFFFFF` | `#1A1A1A` |
| onteal | `#111111` | `#111111` |
| ok | `#0F6B33` | `#5CC98E` |
| warn | `#B3261E` | `#F2A29B` |
| div | `#111111` | `#FAFAFA` |
| abg | `#000000` | `#000000` |
| aacc | `#FFD400` | `#FFD400` |
| aink | `#FFFFFF` | `#FFFFFF` |

### liquid — Liquid Glass (fluid curves, iridescent, holographic)

| token | light | night |
|---|---|---|
| surface | `#2E2150` | `#241A42` |
| muted | `#382A60` | `#2C2050` |
| stroke | `#7FE7F0` | `#7FE7F0` |
| edge | `#7FE7F0` | `#7FE7F0` |
| rowsel | `#3D2C6E` | `#332457` |
| rowpr | `#4A377F` | `#3A2A63` |
| text | `#F2ECFF` | `#F2ECFF` |
| sec | `#C2B4E0` | `#C2B4E0` |
| prim | `#4FD8E8` | `#7FE7F0` |
| primd | `#2FA9B8` | `#4FD8E8` |
| accent | `#B98CFF` | `#B98CFF` |
| onp | `#06121A` | `#06121A` |
| htop | `#1B1035` | `#120A26` |
| hmid | `#2A1B52` | `#1C1140` |
| hbot | `#2E2150` | `#241A42` |
| onteal | `#F2ECFF` | `#F2ECFF` |
| ok | `#8FD6A8` | `#8FD6A8` |
| warn | `#F2A29B` | `#F2A29B` |
| div | `#5B4A8C` | `#5B4A8C` |
| abg | `#0A0618` | `#0A0618` |
| aacc | `#7FE7F0` | `#7FE7F0` |
| aink | `#F2ECFF` | `#F2ECFF` |

Colour resource naming: `skeuo_surface`, `skeuo_surface_night`, … i.e. `<style>_<token>` in
`values/colors.xml` and `<style>_<token>_night` in `values-night/colors.xml`. `glass` reuses the
existing names (`glass_surface`, …) — do not duplicate them.

## 5. Drawable set — one per style per surface

Names are fixed. Every file is a plain XML drawable; no raster assets, no `<bitmap>`, and **no
`RenderEffect` / real blur** (minSdk is 26, blur is API 31+). "Frosted" and "holographic" are
built from layered gradients and alpha, never from a blur call.

Per style `<s>` in {`skeuo`,`glass`,`neumo`,`clay`,`minimal`,`maximal`,`brutal`,`liquid`}:

| File | Surface | Required character |
|---|---|---|
| `bg_card_<s>.xml` | `azCard` | style's card look |
| `bg_row_<s>.xml` | `azRow` | selector: selected / pressed / transparent, like today's `bg_row.xml` |
| `bg_hero_<s>.xml` | `azHeroBackdrop` | the page backdrop; flat field + top band, like today's `bg_hero_glass.xml` |
| `bg_nav_bar_<s>.xml` | `azNavBg` | flat fill + 1dp top hairline |
| `bg_nav_pill_<s>.xml` | `azNavPill` | rounded pill in `azRowSelected` |
| `bg_button_<s>.xml` | `azButton` | selector: pressed / default |
| `bg_button_filled_<s>.xml` | `azButtonFilled` | selector: pressed / default |

`glass` must reuse the existing `bg_card.xml`, `bg_row.xml`, `bg_hero_glass.xml`, `bg_nav_bar.xml`,
`bg_nav_pill.xml` (rename nothing) and add only `bg_button_glass.xml` /
`bg_button_filled_glass.xml` (both plain `colorPrimary` shapes).

Character per style, so the eight actually look different:

- **skeuo** — card: brass frame (2dp `?attr/azStrokeEdge`) over a vertical gradient from
  `?attr/azSurfaceMuted` to `?attr/azSurface`, 12dp radius, plus a 1dp inner top highlight in
  white-at-40%. Hero: dark leather gradient `azHeroTop`→`azHeroMid`→`azHeroBottom`. Button:
  3-stop vertical gradient, 2dp brass rim, 8dp radius, dark bottom edge to read as raised.
- **neumo** — card: solid `?attr/azSurface`, 24dp radius, no visible border, two soft shadow layers
  (light `#FFFFFF` at 70% offset -4dp/-4dp, dark `#C2CCD8` at 60% offset +4dp/+4dp in light; swap
  the two in night). Hero: flat `azSurface` with a soft lighter band at the top. Button: same
  double-shadow treatment, pressed state swaps the offsets.
- **clay** — card: solid `?attr/azSurface`, **28dp** radius, 3dp inner highlight along the top in
  white-at-45%, no dark shadow. Button: 28dp radius (pill), inner top highlight, 2dp darker bottom
  edge.
- **minimal** — card: **white, 90% alpha, 2dp radius, 1dp hairline only, no shadow**. Hero:
  near-flat with a single hairline at the bottom of the band. Button: borderless, transparent
  background, so only the label carries the state.
- **maximal** — card: **lapis field + 2dp gold frame + 10dp radius**, plus a faint girih line
  pattern at 8% white (a repeating set of `<path>` strokes). Hero: lapis gradient plus a gold
  **toranj/medallion** motif drawn as vector paths, centred and clipped, at ~14% alpha. Button:
  gold frame + lapis gradient.
- **brutal** — card: **white fill, 3dp black border, radius 0, hard 6dp black shadow** as a
  separate offset `<item>` in a layer-list. Button: black fill, white label, 3dp black border,
  radius 0, 5dp hard shadow with no blur (flat black rectangle behind, offset).
- **liquid** — card: 30dp radius, diagonal **5-stop iridescent gradient** (teal → cyan → violet →
  magenta → teal) at ~28% alpha over `?attr/azSurface`, 1.5dp bright rim. Hero: 5-stop diagonal
  iridescent gradient plus a soft radial shine near the top. Button: rounded 999dp pill, gradient
  rim + bright top highlight.

If a value above is impossible in a plain drawable (e.g. a gradient cannot be `?attr`-driven in
`<solid>`), use literal colours from §4 and say so in the file's comment — never drop the effect.

## 6. Dimension and type values per style

Applied through the new attributes, in `themes.xml` (light) and `values-night/themes.xml` (night):

| style | azCardElevation | azRowElevation | azTextHeadline | azTextCountdown | azTitleTracking |
|---|---|---|---|---|---|
| skeuo | 4dp | 1dp | 26sp | 44sp | 0 |
| glass | 2dp | 0dp | 26sp | 44sp | 0 |
| neumo | 2dp | 1dp | 26sp | 44sp | 0 |
| clay | 3dp | 1dp | 27sp | 46sp | 0 |
| minimal | 0dp | 0dp | **30sp** | **52sp** | **0.04** |
| maximal | 3dp | 1dp | 27sp | 46sp | 0.02 |
| brutal | 0dp | 0dp | 28sp | 46sp | 0 |
| liquid | 6dp | 2dp | 28sp | 46sp | 0.03 |

`brutal` uses 0 elevation because its depth is the drawn hard shadow, not a real elevation; a real
elevation would soften the shadow and destroy the look.

## 7. File sets — disjoint, one agent per set

| Set | Files | Depends on |
|---|---|---|
| **A. attributes + themes** | `res/values/attrs.xml`, `res/values/themes.xml`, `res/values-night/themes.xml` | contract only |
| **B. colours** | `res/values/colors.xml`, `res/values-night/colors.xml` | contract only |
| **C. drawables** | the 55 files in §5 (47 new + 7 reused glass + 1 existing hero) | contract only |
| **D. layouts** | every file in `res/layout/` that references a replaced attribute (see §7.1) | contract only |
| **E. Kotlin** | `SettingsStore.kt`, `Skins.kt`, `LocalizedActivity.kt`, `AdhanActivity.kt`, `ThemePickerActivity.kt`, `SettingsActivity.kt`, `MainActivity.kt` | contract only |
| **F. strings** | `res/values/strings.xml`, `res/values-fa/strings.xml` | contract only |
| **G. tests + docs** | one new test file, `docs/THEME-CONTRACT.md` | A–F landed |

Do not edit a file outside your set. If a change seems to need it, stop and report.

### 7.1 Layout edits — exact substitutions only

No ids, no sizes, no structure, no text change beyond these:

- `android:background="?attr/azCard"` stays as is (the attribute now points at a per-style
  drawable). Same for `?attr/azRow`.
- Add `android:elevation="?attr/azCardElevation"` to `@+id/card_next`, `@+id/card_calendar`,
  `@+id/group_playing`, `@+id/group_welcome`, `@+id/group_health` in `activity_main.xml`.
- Add `android:elevation="?attr/azRowElevation"` to `item_prayer_time.xml`, `item_city.xml`,
  `item_health.xml`, and every `item_setting_*.xml` root.
- `@dimen/text_headline` → `?attr/azTextHeadline` (2 places: `activity_main.xml` clock,
  `activity_adhan.xml` or wherever the headline is used).
- `@dimen/text_countdown` → `?attr/azTextCountdown` (`activity_main.xml`).
- `android:letterSpacing="?attr/azTitleTracking"` on `@+id/text_clock` in `activity_main.xml`.
- `activity_main.xml`: the bottom nav container keeps `android:background="@drawable/bg_nav_bar"`
  **only if** `MainActivity` is changed to set it explicitly; the clean way is to change it to
  `android:background="?attr/azNavBg"` and let E remove the hard-coded `R.drawable.bg_nav_pill` use.

## 8. Acceptance gates — each proven with output

| # | Gate | Proof |
|---|---|---|
| G1 | every style has all 30 attributes | the new test in set G enumerates attr names per style from `themes.xml` and fails on a missing one |
| G2 | themes exist in both modes | the same test asserts each `Theme.Azangoo.Skin.*` name appears in both files, and each Adhan one in the light file |
| G3 | contrast | re-run §9's script; zero pairs below 4.5 |
| G4 | no stray palette left in layouts | `grep -E "@color/(primary\|kashi_\|celestial_\|text_on_)" res/layout` returns 0 |
| G5 | style applies without cold start | device: pick a style, every screen repaints |
| G6 | choice survives restart | device: force-stop, relaunch, same style |
| G7 | strings in both languages | `StringParityTest` green |
| G8 | Persian integrity | zero Devanagari/CJK/Kana code points in `values-fa/strings.xml` |
| G9 | build | `:app:assembleDebug` SUCCESSFUL and `:app:testDebugUnitTest` green. `assembleRelease` is **not** a gate: it fails `lintVitalAnalyzeRelease` with `ExpiredTargetSdkVersion`, deliberately (targetSdk 29) |
| G10 | drawables resolve | the built APK's `resources.arsc` lists every `bg_*_<style>` name used by a theme |

## 9. Contrast script

Save as `/tmp/contrast.py` and run `python /tmp/contrast.py`; it must print `count: 0`.

```python
def lum(h):
    h = h.lstrip('#')
    if len(h) == 8: h = h[2:]
    r, g, b = [int(h[i:i+2], 16) / 255 for i in (0, 2, 4)]
    f = lambda c: c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4
    return 0.2126 * f(r) + 0.7152 * f(g) + 0.0722 * f(b)

def cr(a, b):
    la, lb = lum(a), lum(b)
    hi, lo = max(la, lb), min(la, lb)
    return (hi + 0.05) / (lo + 0.05)
```

Pairs to check per style and per mode: text/surface, sec/surface, text/muted, text/rowsel,
onp/prim, onteal/htop, text/hbot, aink/abg, aacc/abg, ok/surface, warn/surface.

## 10. Style names in Kotlin and strings

`SettingsStore.SKINS` must equal, in this order:
`["skeuo", "glass", "neumo", "clay", "minimal", "maximal", "brutal", "liquid"]`

String keys, one per style, in both `values/strings.xml` and `values-fa/strings.xml`
(English / Persian — the Persian is fixed, copy it byte for byte from here):

```
style_skeuo       Skeuomorphic        کلاسیک برنجی
style_glass       Glass               شیشهٔ مات
style_neumo       Neumorphic          برجستگی نرم
style_clay        Clay                خمیری
style_minimal     Minimal             خلوت
style_maximal     Persian illumination  تذهیب ایرانی
style_brutal      Neo-brutal          خط ضخیم
style_liquid      Liquid glass        شیشهٔ سیال
section_style     Appearance style    سبک ظاهری
style_picker_hint Changes apply to every screen right away   تغییرها بی‌درنگ روی همهٔ صفحه‌ها اعمال می‌شوند
```

Persian must be written as UTF-8 with the ZWNJ already present in `شیشهٔ` and `بی‌درنگ`. After
writing, verify: `grep -c $'\u200c' values-fa/strings.xml` > 0 and zero code points in
U+0900–U+0DFF, U+3040–U+30FF, U+4E00–U+9FFF, U+AC00–U+D7AF.

## 11. What "frozen" means for the reviewer

- No new dependency, no Material, no blur, no raster asset, no `values-<word>` folder.
- Every existing attribute name, style name, id, dimen name and string key still exists.
- `Theme.Azangoo` (the manifest default) still resolves to the glass palette.
- The three compositions still work unchanged with all eight styles.
