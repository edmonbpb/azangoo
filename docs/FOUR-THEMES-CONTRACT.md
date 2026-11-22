# Contract — the four lab themes become the app's skins; old skins removed; Qibla theme

Project: `C:\Users\edmon\Desktop\azangoo v2.1`. The owner approved the four theme-lab
directions and asked for them by their lab names, with the current skins removed, and a
designed Qibla page.

**New skin set (the only skins):** `celestial` (شبانه / Night Sky), `kashi` (کاشی / Kashi),
`glass` (شیشهٔ نو / Soft Glass), `ink` (مرکب / Ink). Glass stays the default and inherits the
existing base `Theme.Azangoo` values. The eight current skins (skeuo, neumo, clay, minimal,
maximal, brutal, liquid) are removed: styles, drawables, labels, and stored user values are
rewritten to glass.

Source of truth for every colour: `design/theme-lab.html` token blocks. Do not invent colours.

**All three hard rules from earlier contracts still apply:** no colour literals in layouts
(every colour is a theme attribute); user-facing strings in both `values/` and `values-fa/`;
do not delete or rename existing string *names* or view ids (their *values* may change when the
owner ordered it). Kotlin comments in English. No Gradle, no adb, no git, no device work — the
controller builds, tests, commits and runs the phone.

---

## The palettes (from the lab, light column / night column)

Shared attrs and what they take from the lab tokens:

| attr | lab token |
|---|---|
| `colorPrimary` | `--accent` |
| `colorAccent` | `--gold` |
| `android:textColorPrimary` | `--ink` |
| `android:textColorSecondary` | `--muted` |
| `azSurface` | `--surface` |
| `azStrokeEdge` | `--line` |
| `azRowSelected` | `--sel` |
| `azRowPressed` | `--hover` |
| `azDivider` | `--line` |
| `azTextOnPrimary`, `azTextOnTeal` | `--on-accent` |
| `azTextOnDark` | `--adhan-ink` |
| `azTextSecondaryGlass` | `--muted` |
| `azToolbarBand` | `--hero` top stop (ink: `--surface`, with `azToolbarInk` = `--ink`) |
| `azToolbarInk` | hero-ink (`#F2F3FF` celestial, `#F4EFE2` kashi, `#F2EFE6` glass; ink: `--ink`) |
| `azOk` / `azWarn` | `--ok` / `--bad` |
| `azAdhanBg` / `azAdhanInk` / `azAdhanAccent` | `--adhan-bg` / `--adhan-ink` / `--adhan-accent` |
| `azHeroTop/Mid/Bottom` | `--hero` stops (ink: all three = `--bg`) |
| `azCard` / `azRow` / `azHeroBackdrop` / `azNavBg` / `azNavPill` / `azButton` / `azButtonFilled` | the skin's own drawables below |
| `azCardElevation` | 2dp (ink: 0dp) |

`azSurfaceMuted` (no lab token; derive): light = surface mixed 6% toward black, night = surface
mixed 6% toward white. celestial `#F0F1F5` / `#1A201E`; kashi `#F1EDE2` / `#1B2725`; glass keeps
the existing `glass_surface_muted` values; ink `#EFEFEA` / `#141416`.

Status bar = hero top stop, navigation bar = `--bg` (ink: both `--bg`).

### celestial (شبانه)
night: bg `#070B0A`, surface `#101615`, ink `#EDEFF2`, muted `#93A0A6`, line `#FFFFFF12`,
primary `#8B7CFF`, gold `#F2B544`, on-accent `#0B0716`, sel `#1F8B7CFF` (alpha-first: `#8B7CFF1F`),
hover `#FFFFFF0A`, ok `#4ADE80`, bad `#F87171`,
hero `#22307A → #3A2C86 → #141A3E`,
adhan: bg `#05070C`, ink `#EEF0FA`, accent `#A79BFF`.
light: bg `#F3F4F9`, surface `#FFFFFF`, ink `#111722`, muted `#5C6878`, line `#10182814`,
primary `#4F46E5`, gold `#B45309`, on-accent `#FFFFFF`, sel `#4F46E514`, hover `#10182808`,
ok `#15803D`, bad `#B91C1C`, hero `#3730A3 → #5B4BC4 → #2E2A72`; adhan unchanged (dark).

### kashi (کاشی)
night: bg `#0C1514`, surface `#14201E`, ink `#EDE7DA`, muted `#9DB3AC`, line `#FFFFFF12`,
primary `#4F86F7`, gold `#E8A33D`, on-accent `#04101F`, sel `#4F86F71F`, hover `#FFFFFF0A`,
ok `#5CC98E`, bad `#F2A29B`, hero `#0B5D5A → #124E6B → #0A2E3F`,
adhan: bg `#04100F`, ink `#F4EFE2`, accent `#E8A33D`.
light: bg `#F6F1E7`, surface `#FFFDF8`, ink `#17211F`, muted `#5C6B66`, line `#17211F14`,
primary `#1D4ED8`, gold `#92400E`, on-accent `#FFFFFF`, sel `#1D4ED812`, hover `#17211F08`,
ok `#15803D`, bad `#B91C1C`, hero `#0B5D5A → #155E75 → #0A3A4A`; adhan unchanged.

### glass (شیشهٔ نو)
light (this is today's base already): bg `#F5F2EA`, surface `#FFFFFF`, ink `#15242A`,
muted `#41535A`, line `#15242A14`, primary `#0E6E63`, gold `#8A6410`, on-accent `#FFFFFF`,
sel `#0E6E6312`, hero `#0E6E63 → #0B5F55 → #084A43`.
night: bg `#0E1413`, surface `#1B2624`, ink `#E8E6DE`, muted `#9DAFAA`, line `#FFFFFF14`,
primary `#5CC98E`, gold `#D9B45C`, on-accent `#04140B`, sel `#5CC98E1C`, hover `#FFFFFF0A`,
ok `#5CC98E`, bad `#F2A29B`, hero `#12312C → #1B4A42 → #0E1F1C`.
adhan both modes: bg `#05100F`, ink `#F2EFE6`, accent `#D9B45C`.

### ink (مرکب)
night: bg `#0B0B0C`, surface `#0B0B0C`, ink `#F2F2EF`, muted `#8E8E88`, line `#FFFFFF1A`,
primary `#60A5FA`, gold `#E8B54A`, on-accent `#04101F`, sel `#60A5FA14`, hover `#FFFFFF08`,
ok `#4ADE80`, bad `#F87171`; hero = bg (flat).
light: bg `#FAFAF7`, surface `#FAFAF7`, ink `#101012`, muted `#63635E`, line `#1010121F`,
primary `#1D4ED8`, gold `#7C5200`, on-accent `#FFFFFF`, sel `#1D4ED80F`, hover `#10101208`,
ok `#15803D`, bad `#B91C1C`; hero = bg (flat).
adhan both modes: bg `#08080A`, ink `#F2F2EF`, accent `#60A5FA`.

## Qibla page design (new, owner-ordered)

Five new attrs in `res/values/attrs.xml`, referenced by `CompassDialView`; every skin style sets
them (light and night columns), so the dial is themed per skin:

| attr | what it paints |
|---|---|
| `azQiblaPlate` | the inner disc behind the rose |
| `azQiblaDial` | ring, ticks, tail and the four cardinal letters |
| `azQiblaNeedle` | the Qibla needle |
| `azQiblaAligned` | the aligned halo circle |

Values (light / night), alpha-first hex:

- glass: plate `#26FFFFFF` / `#1FFFFFFF`; dial `#40152429` / `#40FFFFFF`; needle `#C8A24A` / `#D9B45C`; aligned `#330E6E63` / `#335CC98E`
- celestial: plate `#80FFFFFF` / `#14FFFFFF`; dial `#33111722` / `#33EDEFF2`; needle `#F2B544` / `#F2B544`; aligned `#4D4F46E5` / `#558B7CFF`
- kashi: plate `#80FFFFFF` / `#14FFFFFF`; dial `#3317211F` / `#33EDE7DA`; needle `#E8A33D` / `#E8A33D`; aligned `#4D1D4ED8` / `#4D4F86F7`
- ink: plate `#0A101012` / `#08FFFFFF`; dial `#33101012` / `#33F2F2EF`; needle `#1D4ED8` / `#60A5FA`; aligned `#141D4ED8` / `#1460A5FA`

Tail colour = dial. Base `Theme.Azangoo` (light) carries glass's set as defaults.

---

## Dispatch 1 — Agent R1 (colours + drawables)

Owns: `res/values/colors.xml`, `res/values-night/colors.xml` (create if absent), and
`res/drawable/`.

1. Append the four palettes as `@color/<skin>_<token>` names (e.g. `celestial_surface`,
   `kashi_hero_mid`, `ink_primary`, `celestial_adhan_accent`), light values in
   `values/colors.xml`, night values in `values-night/colors.xml` under the same names. Names
   follow the existing file's snake_case.
2. Create the seven drawables per skin, mirroring the existing `bg_card.xml` / `bg_row.xml` /
   `bg_button.xml` / `bg_button_filled.xml` / `bg_hero_glass.xml` / `bg_nav_bar.xml` /
   `bg_nav_pill.xml` structures, suffixed `_celestial`, `_kashi`, `_glass`, `_ink`:
   - every face colour inside them is `?attr/...` or `@color/<skin>_...` — never a literal hex
     (this is what `ContrastGuardTest` enforces);
   - card corner radius: celestial 22dp, kashi 18dp, glass 20dp, ink: fill `?attr/azSurface`
     (invisible on its own paper — the design's "no cards") plus a 1dp top band of
     `?attr/azStrokeEdge`; row radius 14dp (ink: 0dp, square);
   - `bg_button_filled_<skin>` face = `?attr/colorPrimary`;
   - ink `bg_hero_ink.xml` = flat `@color/ink_bg` gradient (top=mid=bottom).
3. Delete the retired skins' drawables: every `bg_card_*`, `bg_row_*`, `bg_button_*`,
   `bg_button_filled_*`, `bg_hero_*`, `bg_nav_bar_*`, `bg_nav_pill_*` suffixed
   `skeuo|neumo|clay|minimal|maximal|brutal|liquid`, and `res/drawable-night/bg_button_skeuo.xml`.
   Keep the un-suffixed (glass) files. Do not delete anything else.

## Dispatch 2 — Agent R2 (themes + strings)

Owns: `res/values/themes.xml`, `res/values-night/themes.xml`, `res/values/attrs.xml`,
`res/values/strings.xml`, `res/values-fa/strings.xml`.

1. `attrs.xml`: add `azQiblaPlate`, `azQiblaDial`, `azQiblaNeedle`, `azQiblaAligned` (format
   color|reference, like the neighbouring az attrs). Add `azQiblaTail` is NOT needed — the tail
   reuses `azQiblaDial`.
2. Base `Theme.Azangoo` (light) + its night column: add the four qibla attrs with glass's values;
   the base style's existing colour values stay as they are.
3. Replace the eight `Theme.Azangoo.Skin.*` styles and eight `Theme.Azangoo.Adhan.Skin.*` styles
   (both files) with four + four:
   - `Theme.Azangoo.Skin.Glass` keeps today's overrides only where the night glass must diverge
     (copy today's Glass style unchanged, both columns);
   - `Theme.Azangoo.Skin.Celestial`, `.Kashi`, `.Ink` set every attr from the palette tables
     above (Adhan styles set only `azAdhanBg/Ink/Accent` + status colours from the adhan bg);
   - values that differ between light and night go in the night file's style of the same name;
   - Adhan styles: `Theme.Azangoo.Adhan.Skin.Celestial` etc. under the existing
     `Theme.Azangoo.Adhan.Skin` parent.
4. Delete nothing else in the theme files (Font.*, Translucent, Animation stay).
5. Strings, both files: add `style_nightsky` = "Night Sky" / «شبانه», `style_kashi` = "Kashi" /
   «کاشی», `style_ink` = "Ink" / «مرکب»; and change the two existing `style_glass` values to
   "Soft Glass" / «شیشهٔ نو» (owner ordered the lab names; the string name stays). Persian text:
   write it, then verify the file still contains U+200C where needed and no foreign-script code
   points; report the counts.

## Dispatch 3 — Agent K1 (Kotlin data + picker)

Owns: `ui/Skins.kt`, `data/SettingsStore.kt`, `ui/ThemePickerActivity.kt`.

1. `Skins.theme` / `Skins.adhanTheme`: four branches — "celestial" → `Skin_Celestial` (Adhan:
   `Adhan_Skin_Celestial`), "kashi", "ink", and glass as the else branch.
2. `SettingsStore.SKINS = listOf("celestial", "kashi", "glass", "ink")`;
   `RETIRED_SKINS = setOf("skeuo", "neumo", "clay", "minimal", "maximal", "brutal", "liquid")`
   (kashi/celestial/ink leave the retired set — they are valid again). Keep the fallback-to-glass
   getter as is. Update the KDoc that names "eight palettes".
3. `ThemePickerActivity.styleLabelRes`: "celestial" → `style_nightsky`, "kashi" → `style_kashi`,
   "ink" → `style_ink`, else `style_glass`. The swatch painting already resolves the live theme;
   no change needed there.

## Dispatch 4 — Agent K2 (Qibla view)

Owns: `ui/CompassDialView.kt`.

In `ensurePaintColors`, resolve the new attrs (each with the old value as fallback so the base
theme always works): `azQiblaDial` → ring/ticks/cardinals/tail (fallback: today's
`azStrokeEdge`-derived ring), `azQiblaNeedle` → needle + centre dot (fallback: today's
`colorAccent` gold), `azQiblaAligned` → the aligned halo (fallback: the needle colour).
Add the plate: before drawing the ring, if `azQiblaPlate` resolves to a colour with alpha > 0,
draw a filled circle of radius - 6dp with it. Keep every angle/geometry byte-identical.
Update the class KDoc with one sentence: the dial is themed per skin through the azQibla* attrs.

## Dispatch 5 — Agent T1 (tests)

Owns: `app/src/test/kotlin/com/azangoo/adhan/ui/SkinContractTest.kt`,
`app/src/test/kotlin/com/azangoo/adhan/ui/ContrastGuardTest.kt`.

Read both files completely first. Update every skin enumeration to the four new skins
(`Celestial`, `Kashi`, `Glass`, `Ink` — glass from the base un-suffixed drawables), remove the
retired names, and adjust any count-based assertions (e.g. "eight skin styles" → four). The
guards' semantics do not change: every skin style must exist in both columns and declare the same
attr set; every drawable base face must be `?attr/...` or have a `drawable-night` override.
Nothing else in the tests changes.

---

## Acceptance gates (controller runs, in order)

| # | gate | proof |
|---|---|---|
| G1 | compiles | `:app:assembleDebug` SUCCESSFUL |
| G2 | no raw colours in layouts | unchanged (grep stays clean) |
| G3 | string parity | new style_* names in both locales |
| G4 | Persian integrity | ZWNJ > 0, no foreign-script code points in values-fa |
| G5 | unit tests | `:app:testDebugUnitTest` all green |
| G6 | device | install on the connected SM-A155F; screenshot all four skins + the Qibla page |
