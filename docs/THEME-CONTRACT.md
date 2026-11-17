# Theme contract — one palette, three layouts

As of 2026-11-17, the app has one palette (`glass`); the three compositions live in `Layouts`.
The three non-glass palettes were removed, while the contrast-measurement rules below remain.

`design/theme-lab.html` is the historical visual source. Its token values were measured for WCAG
contrast on 2026-11-15 across the then-existing palettes. Keep the contrast rule: every normal-text
pair must be >= 4.5:1. Do not "improve" a colour by eye; re-measure any change before copying here.

---

## 1. Model

Palette and layout composition are separate axes:

| Axis | Values | Storage |
|---|---|---|
| palette | `glass` | fixed |
| compositions | arc / minimal / celestial | `Layouts` |
| mode | follow system / light / dark | `SettingsStore.darkMode` (existing, unchanged) |

Night mode stays AppCompat's job (`setDefaultNightMode` + `values/` vs `values-night/`).
The glass palette supplies the colour each theme attribute resolves to; compositions are managed
separately in `Layouts`.

---

## 2. Mechanism — theme attributes, not custom resource folders

**Do not create `values-kashi/` or any invented qualifier folder.** AAPT parses an unknown
`values-<word>` segment as a *language* qualifier; `app/build.gradle.kts` has
`resourceConfigurations += listOf("en","fa")`, which would then silently strip those folders out
of the APK. That failure is invisible in a debug build and only shows as "the colours never
change" on a release build.

The app instead uses the standard Android mechanism: **one theme for the glass palette, colours
reached through theme attributes.**

- `res/values/attrs.xml` declares the custom attributes (§3).
- `res/values/themes.xml` + `res/values-night/themes.xml` define the glass styles with identical
  style *names* and the appropriate literal colours.
- `LocalizedActivity.onCreate` calls `setTheme(...)` before `super.onCreate(...)`, so every
  activity inflates against the glass theme.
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

`azCard` / `azRow` hold drawables rather than colours so the card and row surfaces can be defined
as reusable resources.

### Style names — pinned, because the Kotlin side names them

Must exist with these exact names in **both** `values/themes.xml` and `values-night/themes.xml`:

```
Theme.Azangoo                       (parent Theme.AppCompat.DayNight.NoActionBar)  — glass
Theme.Azangoo.Skin                  (empty intermediate; AAPT needs the root to exist)
Theme.Azangoo.Skin.Glass            (parent Theme.Azangoo)
```

These adhan styles are defined **once only** in `values/themes.xml` (the adhan palette is the
same in light and dark, so no night variant — check `theme-lab.html` `--adhan-*`):

```
Theme.Azangoo.Adhan.Skin            (empty intermediate)
Theme.Azangoo.Adhan.Skin.Glass      (parent Theme.Azangoo.Adhan)
```

`Theme.Azangoo.Adhan` itself stays as it is (it is the manifest default and must keep working).

### Hero window background

The glass theme sets `android:windowBackground` to `@drawable/bg_hero_glass`, so the hero band
and its gradient come from the theme and no activity code is involved.

---

## 4. File sets — three agents, disjoint

### Agent A — resources only (no Kotlin, no `res/layout`)
1. Create `res/values/attrs.xml` with every attribute in §3.
2. `res/values/themes.xml` and `res/values-night/themes.xml` define the glass style names in §3
   with the literal colours from `theme-lab.html` (`body[data-theme=glass]` = dark,
   `body[data-mode=light][data-theme=glass]` = light).
3. Keep the glass hero drawable `bg_hero_glass.xml`; convert the existing `bg_card.xml` and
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
   the single palette, `glass`, so a corrupt value falls back to glass).
2. `ui/Skins.kt` maps the single palette to the glass and adhan glass theme resources.
   `LocalizedActivity` and `AdhanActivity` use those theme resources; there is no skin picker.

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
| G2 | glass style in both modes | `aapt2 dump resources` on the built APK lists `Theme.Azangoo.Skin.Glass` and `Theme.Azangoo.Adhan.Skin.Glass` with the expected colours; the `values-night` variant is present |
| G3 | contrast | the glass light and dark palettes re-measured on the shipped literals, every normal-text pair >= 4.5 |
| G4 | no raw colour left in layouts | `grep -E "@color/(primary\|text_on_\|text_secondary_glass\|warn_red\|adhan_)" res/layout` returns 0 |
| G5 | layout choice applies without cold start | device: tap a composition, screen repaints, no relaunch |
| G6 | choice survives restart | device: force-stop, relaunch, same composition |
| G7 | `fa` strings present | `aapt2 dump resources` shows `(fa)` for all new names |
| G8 | Persian integrity | ZWNJ count > 0 in `values-fa/strings.xml`; zero foreign-script code points |
| G9 | build | `:app:assembleDebug` SUCCESSFUL and `:app:testDebugUnitTest` green. `assembleRelease` is **not** a gate for this app: it fails `lintVitalAnalyzeRelease` with `ExpiredTargetSdkVersion`, which is deliberate (targetSdk 29) |
