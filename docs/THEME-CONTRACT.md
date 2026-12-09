# Theme contract — eight styles × three compositions

As of 2026-11-18, appearance has two independent axes: eight styles and three screen compositions. A style changes the visual treatment; a composition changes the main screen arrangement. Neither choice changes the other.

`design/theme-lab.html` was the historical visual source for the earlier glass palette. The current measured colour tables live only in [`SKINS-CONTRACT.md`](SKINS-CONTRACT.md) §4; that file is the source of truth. Keep the contrast rule: every normal-text pair must be >= 4.5:1. Do not "improve" a colour by eye; re-measure any change before copying it to the resource files.

---

## 1. Model

Style and composition are separate axes:

| Axis | Values | Storage |
|---|---|---|
| style | `skeuo`, `glass`, `neumo`, `clay`, `minimal`, `maximal`, `brutal`, `liquid` | `SettingsStore.skin`, key `"skin"` |
| compositions | `arc` / `minimal` / `celestial` | `SettingsStore.layoutStyle`, key `"layout_style"` |
| mode | follow system / light / dark | `SettingsStore.darkMode` (existing, unchanged) |

Night mode stays AppCompat's job (`setDefaultNightMode` + `values/` vs `values-night/`). The selected style supplies values for theme attributes; compositions are managed independently and remain available with every style.

---

## 2. Mechanism — theme attributes, not custom resource folders

**Never create a `values-<word>/` folder for a style.** AAPT parses an unknown `values-<word>` segment as a language qualifier; `app/build.gradle.kts` has `resourceConfigurations += listOf("en", "fa")`, which could silently strip those resources from the APK.

The app uses Android theme attributes instead:

- `res/values/attrs.xml` declares the custom attributes in §3.
- `res/values/themes.xml` defines the eight light styles; `res/values-night/themes.xml` defines the seven non-glass night styles. Glass inherits the base `Theme.Azangoo` in each file.
- `LocalizedActivity.onCreate` applies the selected theme before `super.onCreate(...)`.
- Layouts and drawables use `?attr/...` so the selected style supplies their appearance.

The colours and drawable references are selected at inflate time; the same layouts work across all eight styles and three compositions.

---

## 3. Attribute set — existing names are frozen

### Framework attributes
`colorPrimary`, `colorPrimaryDark`, `colorAccent`, `android:textColorPrimary`, `android:textColorSecondary`, `android:statusBarColor`, `android:navigationBarColor`, `android:windowBackground` remain in use.

### Existing custom attributes — frozen
These twenty names must not be renamed, removed, or repurposed: `azSurface`, `azSurfaceMuted`, `azStrokeEdge`, `azRowSelected`, `azRowPressed`, `azDivider`, `azTextOnPrimary`, `azTextOnDark`, `azTextOnTeal`, `azTextSecondaryGlass`, `azOk`, `azWarn`, `azAdhanBg`, `azAdhanAccent`, `azAdhanInk`, `azHeroTop`, `azHeroMid`, `azHeroBottom`, `azCard`, and `azRow`.

### Ten added custom attributes

| Attribute | Meaning |
|---|---|
| `azHeroBackdrop` | Window/hero background drawable for the style |
| `azNavBg` | Bottom navigation bar background drawable |
| `azNavPill` | Active bottom-navigation item pill drawable |
| `azButton` | Flat/outline button background drawable |
| `azButtonFilled` | Filled button background drawable |
| `azCardElevation` | Card elevation, in dp |
| `azRowElevation` | Prayer-row elevation, in dp |
| `azTextHeadline` | Clock text size (replaces `@dimen/text_headline` where used) |
| `azTextCountdown` | Countdown text size (replaces `@dimen/text_countdown` where used) |
| `azTitleTracking` | Clock-line letter spacing; zero for most styles |

All thirty attributes must resolve in each selected style. `azCard` and `azRow` carry drawable references, not colours, so the card and row surfaces remain reusable resources.

### Style names — pinned to the Kotlin resolver

The eight main style names are required in both `values/themes.xml` and `values-night/themes.xml` (glass may inherit the base style's values):

```
Theme.Azangoo.Skin.Skeuo
Theme.Azangoo.Skin.Glass
Theme.Azangoo.Skin.Neumo
Theme.Azangoo.Skin.Clay
Theme.Azangoo.Skin.Minimal
Theme.Azangoo.Skin.Maximal
Theme.Azangoo.Skin.Brutal
Theme.Azangoo.Skin.Liquid
```

The eight Adhan style names are defined once in `values/themes.xml`; the Adhan page uses its own dim palette in either mode:

```
Theme.Azangoo.Adhan.Skin.Skeuo
Theme.Azangoo.Adhan.Skin.Glass
Theme.Azangoo.Adhan.Skin.Neumo
Theme.Azangoo.Adhan.Skin.Clay
Theme.Azangoo.Adhan.Skin.Minimal
Theme.Azangoo.Adhan.Skin.Maximal
Theme.Azangoo.Adhan.Skin.Brutal
Theme.Azangoo.Adhan.Skin.Liquid
```

`Theme.Azangoo` remains the manifest default and retains the glass appearance. `Theme.Azangoo.Adhan` remains the Adhan base.

### Hero window background
Each main style's `android:windowBackground` points to its hero backdrop. This keeps the backdrop choice in the theme and out of activity code.

---

## 4. File sets — independent resource and code work

Keep changes within the assigned file set; cross-set wiring or missing resources must be reported to the owner rather than patched in another set.

- **Attributes and themes:** `res/values/attrs.xml`, `res/values/themes.xml`, `res/values-night/themes.xml`.
- **Colours:** `res/values/colors.xml`, `res/values-night/colors.xml`; measured values are specified only in `SKINS-CONTRACT.md` §4.
- **Drawables:** per-style backgrounds and the documented reused glass resources in `SKINS-CONTRACT.md` §5.
- **Layouts:** replace hard-coded palette references with theme attributes; preserve ids, dimensions, and structure except for explicitly specified attribute-driven sizing/elevation.
- **Kotlin and strings:** style resolver/picker, settings persistence, and translations for both supported languages.
- **Tests and this contract:** file-level checks prove the acceptance gates without Android runtime dependencies.

The historical mapping is still useful when reading older changes: `primary` maps to `colorPrimary`, `primary_dark` to `colorPrimaryDark`, `accent` to `colorAccent`, `text_primary` to `android:textColorPrimary`, and `text_secondary` to `android:textColorSecondary`.

---

## 5. Language and RTL rules

- Every new string goes into both `values/strings.xml` and `values-fa/strings.xml`. A missing `fa` entry falls back to English silently.
- Persian written into a resource file must be byte-verified after the write: count ZWNJ (U+200C) and assert zero code points from Devanagari, CJK, Kana, and Hangul. File-edit success alone does not prove RTL text remained intact.
- Latin identifiers inside Persian prose stay as literal runs; never attach a Persian suffix directly to a Latin word.

---

## 6. Acceptance gates

The eight-style requirements and the measured colour values are specified in [`SKINS-CONTRACT.md`](SKINS-CONTRACT.md). Each gate must be proven with output, not merely asserted:

| # | Gate | Proof |
|---|---|---|
| G1 | Every style declares all 30 custom attributes | `SkinContractTest.everyStyleDeclaresEveryAttribute` checks light themes, including glass's base-style inheritance |
| G2 | Main style themes exist in both modes | `SkinContractTest.nightFileDeclaresTheSameSevenStyles` checks all seven non-glass night styles and an optional glass style; `everyStyleNameIsPickableAndThemesExist` checks the exact picker order and light theme names |
| G3 | Contrast | Re-run the measured checks described by `SKINS-CONTRACT.md` §9; no required pair is below 4.5:1 |
| G4 | No stray palette remains in layouts | `grep -E "@color/(primary\\|kashi_\\|celestial_\\|text_on_)" res/layout` returns 0 |
| G5 | Style applies without a cold start | Device: choose a style and confirm every screen repaints |
| G6 | Choice survives restart | Device: force-stop, relaunch, and confirm the same style remains selected |
| G7 | Style labels and picker text exist in both languages | `SkinContractTest.everyStyleHasATranslatedLabelInBothLanguages` |
| G8 | Persian integrity | Zero Devanagari/CJK/Kana code points in `values-fa/strings.xml` |
| G9 | Build and unit tests | `:app:assembleDebug` succeeds and `:app:testDebugUnitTest` is green. `assembleRelease` also passes now: at `targetSdk 34` the old `ExpiredTargetSdkVersion` failure is gone and `lint.xml` no longer suppresses anything. |
| G10 | Drawable resources resolve for every style | `SkinContractTest.everyStyleHasItsDrawables`; verify the packaged resources as part of the build check |

`design/theme-lab.html` is retained as historical context for the earlier glass design; it is not the source for the current eight measured palettes.
