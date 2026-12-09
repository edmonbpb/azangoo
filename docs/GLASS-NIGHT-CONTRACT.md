# Contract: the glass skin has no night teal, and the ticker icon is invisible

Second entry in the 2026-11-19 contrast work. The first one is
`CONTRAST-CONTRACT-2026-11-19.md` (minimal card and skeuo button). Read this one on its own.

## 1. What the owner asked for

After the first two fixes he asked to check the glass ("شیشهٔ مات") skin at night with the same
care. `design/glass-design.md` claimed night mode needed no change. That claim was about the light
text on the glass fill and it was true. It did not look at `colorPrimary`, which in seven places is
used **as ink**, not as a fill.

## 2. Measured on the phone (R58X30GS9QJ, Android night mode on, app dark mode = follow system)

Glass skin, `values-night` active. Screenshot read pixel by pixel:

| element | measured colour | surface it sits on | contrast |
| --- | --- | --- | --- |
| `text_countdown` (the big countdown) | `(14, 110, 99)` | card plate `(24, 33, 32)` | **2.68 : 1** |
| active bottom-nav label `اوقات نماز` | `(14, 110, 99)` | nav bar `(24, 33, 32)` | **2.68 : 1** |
| the three inactive nav labels | `(19, 75, 69)` | nav bar | **1.66 : 1** |
| for reference, day numbers | `(232, 230, 222)` | card plate | 13.16 : 1 (fine) |
| for reference, clock / city / occasion | `(242, 239, 230)` | hero band | 14.30 : 1 (fine) |

The measured `(14, 110, 99)` is `#0E6E63` exactly, i.e. the day `colorPrimary`. `values-night`
never overrides `primary`, so at night the same dark teal is painted on near-black glass.

## 3. Root cause

`values/themes.xml` and `values-night/themes.xml` both write `<item name="colorPrimary">@color/primary</item>`,
and `values-night/colors.xml` declares no `primary`. The one colour name therefore serves two
semantic roles that need opposite brightness:

- **fill** under light ink (toolbar bands, filled button, today's circle) — dark teal is right in
  daylight;
- **ink** on a dark surface (countdown, nav labels, prayer times, section titles, arc gauge) — dark
  teal is invisible at night.

`colorPrimary` is spent in all of these places:

| where | role |
| --- | --- |
| `activity_main.xml` countdown, four nav labels, four nav icon tints | ink |
| `item_prayer_time.xml` prayer time label, selected-row dot | ink |
| `item_section.xml` section title | ink |
| `item_health.xml` health row title | ink |
| `ArcGaugeView` arc stroke | ink-like stroke |
| `MonthGridView` today's filled circle, holiday ring, selected ring | fill / stroke |
| the five toolbar bands (`activity_city_picker`, `activity_permission_health`, `activity_qibla`, `activity_settings`, `activity_theme_picker`) | fill, with `azTextOnPrimary` ink on top |
| `bg_button_filled_glass.xml` resting and pressed fill | fill, with `azTextOnPrimary` ink |
| `ThemePickerActivity` swatch, `Notifier` notification colour | decorative |

So the fix must give night a brighter teal **and** flip the ink that sits on a teal fill, in the
same change. Either half alone breaks the other.

## 4. Fix A — a night teal and its ink (three colour values, night column only)

In `app/src/main/res/values-night/colors.xml` add these three declarations, with a comment saying
why each exists (night uses the teal as ink on dark glass, so it must be light; the ink on a teal
fill must then be dark):

```xml
<color name="primary">#4FC3B2</color>
<color name="primary_dark">#3AAE9E</color>
<color name="text_on_primary">#0A0F0E</color>
```

Measured consequences (all >= 4.5 : 1 where text is involved):

| pair | contrast |
| --- | --- |
| countdown `#4FC3B2` on card plate `#182120` | 7.66 |
| nav label `#4FC3B2` on nav bar `#1B2624` | 7.66 |
| section title / prayer time on the page field `#0A0F0E` | 8.99 |
| today's circle ink `#0A0F0E` on teal fill | 8.99 |
| toolbar band ink `#0A0F0E` on teal band | 8.99 |
| filled button ink on teal | 8.99 |
| pressed filled button ink on `#3AAE9E` | 7.11 |

Only the glass skin changes: every other skin writes `colorPrimary` as a literal in its own style,
so the shared colour name reaches glass alone. Verified from the two theme files, not assumed.

The inactive nav labels are drawn at `alpha = 0.55` by `MainActivity`. At `#4FC3B2` that lands at
3.18 : 1. That is deliberate de-emphasis and is the same shape as daylight, where the same alpha
gives 2.43 : 1. Do not "fix" it by raising the alpha.

## 5. Fix B — the ticker icon's tint (one attribute, all skins)

`app/src/main/res/layout/overlay_ticker.xml` tints its 16dp icon with `?attr/azTextOnPrimary`. That
attribute means "ink on a primary fill", but the ticker draws on `@color/overlay_bg` (`#D905100F`,
near-black) in every skin. Measured today against that background:

| skin | `azTextOnPrimary` | contrast on the ticker |
| --- | --- | --- |
| glass | `#FFFFFF` / after Fix A `#0A0F0E` | 19.31 / **1.02** |
| skeuo | `#FFF8E7` / night `#1A120A` | 18.24 / **1.04** |
| neumo | `#FFFFFF` / night `#0F151C` | 19.31 / **1.05** |
| clay | `#FFF3E9` / night `#241610` | 17.70 / **1.10** |
| minimal | `#FFFFFF` / night `#121417` | 19.31 / **1.05** |
| maximal | `#1A1206` / night `#14100A` | **1.04** / **1.02** |
| brutal | `#FFFFFF` / night `#111111` | 19.31 / **1.02** |
| liquid | `#06121A` / night `#06121A` | **1.02** / **1.02** |

So the icon is already invisible in night mode in six skins, and in maximal and liquid in daylight
too. Fix A would make glass night a seventh. Change the tint to `?attr/azAdhanInk`, which is the
attribute every skin declares for ink on a dark surface and measures 16.25–17.57 : 1 against the
ticker background in all sixteen skin/mode pairs.

The `overlay_text` beside the icon already uses `?attr/azTextOnDark` and needs no change.

## 6. The guard

Extend `app/src/test/kotlin/com/azangoo/adhan/ui/ContrastGuardTest.kt` with one more test,
`primaryAsInkAndPrimaryAsFillAreBothReadable`. It must, for every one of the eight skins in BOTH
theme columns:

1. Resolve `colorPrimary`, `azTextOnPrimary` and `azHeroBottom` through the same attribute-then-colour
   resolution the other guarantees use (a `?attr/` reference resolves to the skin's own item; an
   `@color/name` resolves through `values-night/colors.xml` first when reading the night column, else
   `values/colors.xml`).
2. Compute WCAG contrast in the test: relative luminance with the sRGB transfer function, then
   `(hi + 0.05) / (lo + 0.05)`.
3. Assert `contrast(azTextOnPrimary, colorPrimary) >= 4.5` — the ink that sits on a teal fill.
4. Assert `contrast(colorPrimary, azHeroBottom) >= 4.5` — the same colour read as ink on the page.

Item 4 is what fails today and goes green after Fix A: measured before, glass night is 3.15 : 1;
after, 8.99 : 1. Every other skin/mode pair already passes (lowest today: maximal light 5.00).

Guard the guard: on the committed tree revert the three night colours, run only this test, paste
the exact assertion text, restore. Then delete the `?attr/azAdhanInk` tint back to
`?attr/azTextOnPrimary` and add nothing else — that does NOT fail this test, because the test reads
theme attributes, not layouts. Say so plainly in your report rather than implying the test covers
the ticker. The ticker is verified by measurement only.

## 7. Out of scope

- Do not change `values/colors.xml` (daylight is correct, measured).
- Do not change any skin's own `colorPrimary` literal.
- Do not touch `design/glass-design.md`'s palette section; add a dated note at the end of its
  Contrast rules section instead, saying the night check covered ink only and missed `colorPrimary`
  as text, with the measured 2.68 : 1.
- Do not change the nav-label alpha.
- `assembleRelease` was not a gate here while the app targeted 29; at targetSdk 34 the
  `ExpiredTargetSdkVersion` failure is gone, so it now passes on its own.
