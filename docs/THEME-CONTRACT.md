# Theme contract — four pickable skins

Status: agreed with the user 2026-11-15 ("همه را اضافه کن"). All four skins are implemented and
selectable; `glass` stays the default so an untouched install looks identical.

`design/theme-lab.html` is the visual source of truth. Its token values were measured for WCAG
contrast on 2026-11-15: all 80 pairs (10 pairs x 8 skin/mode combinations) are >= 4.5:1.
Do not "improve" a colour by eye. Change it in `theme-lab.html`, re-measure, then copy here.

---

## 1. Model

Two independent axes, exactly as the lab:

| Axis | Values | Storage |
|---|---|---|
| skin (palette) | `glass`, `kashi`, `celestial`, `ink` | `SettingsStore.skin` (new) |
| mode | follow system / light / dark | `SettingsStore.darkMode` (existing, unchanged) |

Night mode stays AppCompat's job (`setDefaultNightMode` + `values/` vs `values-night/`).
The skin only decides *which* colour each attribute resolves to.

---

## 2. Mechanism — theme attributes, not custom resource folders

**Do not create `values-kashi/` or any invented qualifier folder.** AAPT parses an unknown
`values-<word>` segment as a *language* qualifier; `app/build.gradle.kts` has
`resourceConfigurations += listOf("en","fa")`, which would then silently strip those folders out
of the APK. That failure is invisible in a debug build and only shows as "the skin does nothing"
on a release build.

The app instead uses the standard Android mechanism: **one theme per skin, colours reached
through theme attributes.**

- `res/values/attrs.xml` declares the custom attributes (§3).
- `res/values/themes.xml` + `res/values-night/themes.xml` define the four skin styles with
  identical style *names* and different literal colours.
- `LocalizedActivity.onCreate` calls `setTheme(...)` before `super.onCreate(...)`, so every
  activity inflates against the chosen skin.
- Layouts and drawables reference `?attr/...` instead of `@color/...`, so nothing inflates with a
  hard-coded palette.

This is why the layout conversion is unavoidable and is part of the work (§4).

---

## 3. Attribute set — do not add or rename

### Framework attributes (already in use, keep pointing at them)
`colorPrimary`, `colorPrimaryDark`, `colorAccent`, `android:textColorPrimary`,
`android:textColorSecondary`, `android:statusBarColor`, `android:navigationBarColor`,
`android:windowBackground`.

### Custom attributes (declare in `res/values/attrs.xml`, all `format="color"` unless noted)

| Attribute | Meaning | Layout usage today |
|---|---|---|
| `azSurface` | card / row surface fill | `bg_card`, `bg_row` |
| `azSurfaceMuted` | the 50%-alpha surface | unused by layouts yet, keep for drawables |
| `azStrokeEdge` | card hairline border | `bg_card` |
| `azRowSelected` | selected row fill | `bg_row` |
| `azRowPressed` | pressed row fill | `bg_row` |
| `azTextOnPrimary` | text on a `colorPrimary` fill | toolbar buttons |
| `azTextOnDark` | text on the adhan screen | `activity_adhan.xml` |
| `azTextOnTeal` | the small header lines over the hero band | `activity_main.xml` |
| `azTextSecondaryGlass` | secondary text on a card | 3 places in `activity_main.xml` |
| `azOk` | success green | not in layouts, keep for code use |
| `azWarn` | warning red | `activity_main.xml` health text |
| `azDivider` | hairline divider | not in layouts, keep for code use |
| `azAdhanBg` | adhan page background | `activity_adhan.xml` |
| `azAdhanAccent` | adhan subtitle colour | `activity_adhan.xml` |
| `azAdhanInk` | adhan body text | `activity_adhan.xml` |
| `azCard` | **`format="reference"`** — the card background *drawable* | `activity_main.xml` |
| `azRow` | **`format="reference"`** — the row background *drawable* | item layouts |

`azCard` / `azRow` hold drawables rather than colours because `ink` changes the card *shape*
(no radius, no fill, one top rule), not just its colour.

### Style names — pinned, because the Kotlin side names them

Must exist with these exact names in **both** `values/themes.xml` and `values-night/themes.xml`:

```
Theme.Azangoo                       (parent Theme.AppCompat.DayNight.NoActionBar)  — glass
Theme.Azangoo.Skin                  (empty intermediate; AAPT needs the root to exist)
Theme.Azangoo.Skin.Glass            (parent Theme.Azangoo)
Theme.Azangoo.Skin.Kashi            (parent Theme.Azangoo)
Theme.Azangoo.Skin.Celestial        (parent Theme.Azangoo)
Theme.Azangoo.Skin.Ink              (parent Theme.Azangoo)
```

And these four, defined **once only** in `values/themes.xml` (the adhan palette is the same in
light and dark for every skin, so no night variant — check `theme-lab.html` `--adhan-*`):

```
Theme.Azangoo.Adhan.Skin            (empty intermediate)
Theme.Azangoo.Adhan.Skin.Glass      (parent Theme.Azangoo.Adhan)
Theme.Azangoo.Adhan.Skin.Kashi      (parent Theme.Azangoo.Adhan)
Theme.Azangoo.Adhan.Skin.Celestial  (parent Theme.Azangoo.Adhan)
Theme.Azangoo.Adhan.Skin.Ink        (parent Theme.Azangoo.Adhan)
```

`Theme.Azangoo.Adhan` itself stays as it is (it is the manifest default and must keep working).

### Hero window background

Each skin theme sets `android:windowBackground` to its own drawable, so the hero band, its
gradient and (for kashi) its girih texture come from the theme and no activity code is involved:

| skin | drawable |
|---|---|
| glass | `@drawable/bg_hero_glass` |
| kashi | `@drawable/bg_hero_kashi` |
| celestial | `@drawable/bg_hero_celestial` |
| ink | `@drawable/bg_hero_ink` |

All four keep the existing two-layer shape: a flat base at the bottom stop, plus a 300dp
top-pinned band carrying the three-stop gradient. `bg_hero_ink` is flat (`@color/bg` reference is
fine, or a literal) with no band, because ink's hero is a rule on the card, not a painted band.

`bg_hero_kashi` adds a third `<item>` over the band: the eight-point girih tile from
`theme-lab.html` (`--hero-tex`), tiled with `android:tileMode="repeat"` at 20% (light) / 16%
(dark) alpha, stroke colour = that skin's gold. Draw it as a `vector` at 56x56 viewport with the
same two path comments as the lab, then reference it from a `<bitmap>` layer — the exact path
data is in `design/theme-lab.html` lines 258 and 275.

---

## 4. File sets — three agents, disjoint

### Agent A — resources only (no Kotlin, no `res/layout`)
1. Create `res/values/attrs.xml` with every attribute in §3.
2. Rewrite `res/values/themes.xml` and create `res/values-night/themes.xml` with all style names
   in §3 and the literal colours from `theme-lab.html` (`body[data-theme=X]` = dark,
   `body[data-mode=light][data-theme=X]` = light).
3. Create the drawables: `bg_hero_glass.xml`, `bg_hero_kashi.xml`, `bg_hero_celestial.xml`,
   `bg_hero_ink.xml`, `bg_card_ink.xml`, `bg_row_ink.xml`; convert the existing `bg_card.xml` and
   `bg_row.xml` to `?attr/...` references.

Mapping that is not obvious — `colorPrimary` is the **accent**, `colorAccent` is the **gold**:
`primary`→`colorPrimary`, `primary_dark`→`colorPrimaryDark`, `accent`→`colorAccent`,
`text_primary`→`android:textColorPrimary`, `text_secondary`→`android:textColorSecondary`.

### Agent B — layouts only (all 15 files in `res/layout`)
1. Replace `@color/primary` → `?attr/colorPrimary`; `@color/text_secondary` →
   `?android:attr/textColorSecondary`.
2. Replace `@color/text_on_primary` → `?attr/azTextOnPrimary`; `@color/text_on_dark` →
   `?attr/azTextOnDark`; `@color/text_on_teal` → `?attr/azTextOnTeal`;
   `@color/text_secondary_glass` → `?attr/azTextSecondaryGlass`; `@color/warn_red` →
   `?attr/azWarn`; `@color/adhan_bg` → `?attr/azAdhanBg`; `@color/adhan_accent` →
   `?attr/azAdhanAccent`.
3. Replace `@drawable/bg_card` → `?attr/azCard` and `@drawable/bg_row` → `?attr/azRow`.
   Change nothing else — no ids, no sizes, no structure, no text.

### Agent C — Kotlin + strings
1. `SettingsStore.kt`: add `var skin: String` (key `"skin"`, default `"glass"`, validated against
   the four names so a corrupt value falls back to glass).
2. New `ui/Skins.kt`: `fun themeRes(skin: String): Int` and `fun adhanThemeRes(skin: String): Int`
   returning the style resources above.

   Then, in `LocalizedActivity`, add an **open** `protected open fun themeRes(): Int` returning
   `Skins.themeRes(SettingsStore.get(this).skin)` and an
   `override fun onCreate(savedInstanceState: Bundle?)` that calls `setTheme(themeRes())`
   **before** `super.onCreate(savedInstanceState)`. `AdhanActivity` overrides only that one
   method (and keeps calling `super.onCreate`) to return `Skins.adhanThemeRes(...)`, so the adhan
   page is the only screen that swaps to the adhan palette. Nothing else in those two classes
   changes.

   Fix `SettingsActivity.pickTheme()`: it writes `settings.darkMode` then calls `recreate()`
   without ever calling the theme applier, so the choice only lands on the next cold start
   (`App.kt:79` keeps `applyThemeMode()` private and it runs only from `onCreate`). Make it
   `internal`, call it from the picker before `recreate()`, and add a skin picker row above it
   that writes `settings.skin` and then recreates.
3. Add six strings to **both** `values/strings.xml` and `values-fa/strings.xml`:
   `pref_skin`, `skin_glass`, `skin_kashi`, `skin_celestial`, `skin_ink`, `skin_applied_hint`.

---

## 5. Language and RTL rules

- Every new string goes into both `values/strings.xml` and `values-fa/strings.xml`. A missing
  `fa` entry falls back to English silently.
- Persian written into a resource file must be byte-verified after the write: count ZWNJ
  (U+200C) and assert zero code points from Devanagari, CJK, Kana, Hangul. `Write`/`Edit` report
  success while corrupting RTL, so the count is the evidence.
- Latin identifiers inside Persian prose stay as literal runs; never attach a Persian suffix
  directly to a Latin word.

---

## 6. Acceptance gates

Each proven with output, not asserted:

| # | Gate | Proof |
|---|---|---|
| G1 | attrs exist | `grep -c` the 17 attribute names in `attrs.xml` = 17 |
| G2 | four styles x two modes | `aapt2 dump resources` on the built APK lists each skin style with the expected colours; `values-night` variants present |
| G3 | contrast | the 10x8 matrix re-run on the shipped literals, every normal-text pair >= 4.5 |
| G4 | no raw colour left in layouts | `grep -E "@color/(primary\|text_on_\|text_secondary_glass\|warn_red\|adhan_)" res/layout` returns 0 |
| G5 | picker works without cold start | device: tap skin, screen repaints, no relaunch |
| G6 | choice survives restart | device: force-stop, relaunch, same skin |
| G7 | `fa` strings present | `aapt2 dump resources` shows `(fa)` for all six new names |
| G8 | Persian integrity | ZWNJ count > 0 in `values-fa/strings.xml`; zero foreign-script code points |
| G9 | build | `:app:assembleDebug` and `:app:assembleRelease` both SUCCESSFUL |
