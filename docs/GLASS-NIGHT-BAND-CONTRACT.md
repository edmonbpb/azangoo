# Contract: the night toolbar band gets its own teal

Continuation of `GLASS-NIGHT-CONTRACT.md`. Read that one for the background. This file is the whole
spec for this step.

## 1. What happened

Night glass was given `colorPrimary = #4FC3B2` so the teal could be **ink** on near-black glass. That
fixed the countdown (2.68 : 1 -> 7.66 : 1, measured on the phone R58X30GS9QJ in dark mode) and the
nav labels.

It also made the five toolbar bands **bright**: each band is a `LinearLayout` with
`android:background="?attr/colorPrimary"` and its children use `?attr/azTextOnPrimary`. Measured on
the settings screen after that change: band `(79, 195, 178)`, title glyphs `(10, 15, 14)` - 8.99 : 1,
readable, but the band's relative luminance jumped from 0.121 to 0.439, i.e. 3.6x brighter, and on a
dark screen it reads as a glowing strip.

The owner was offered three options and chose "darken the bright green". That exact instruction
cannot be followed; section 2 is why. Implement section 3, which achieves his intent without paying
for it elsewhere.

## 2. Why one colour cannot do both (measured, not argued)

For a teal to be readable **as ink** at 4.5 : 1, its relative luminance must be at least:

| surface | minimum teal luminance |
| --- | --- |
| nav pill (active label) `#1D3632` | 0.316 |
| card plate `#182120` | 0.237 |
| page field `#0A0F0E` | 0.195 |

For the same teal to be a **band fill** under cream ink `#F2EFE6` (luminance 0.863) it must be at
most **0.153**. The windows do not overlap. Daylight already separates the roles - a dark band, light
ink - so night must separate them too.

## 3. The change

**Keep `colorPrimary = #4FC3B2` at night.** It is correct as ink for the countdown, the nav labels,
the prayer time, the section titles, the health rows, the arc gauge and today's circle. Thirty-odd
references across layouts and Kotlin must not churn; that is the whole point of this design.

Only the **band** gets a separate pair, because only the band is a fill under light ink.

### 3a. Attributes (`app/src/main/res/values/attrs.xml`)

Add two colour attributes next to the existing ones, with a comment saying: the toolbar band is a
fill under light ink, which is a different job from the accent used as ink on the page; night needs
them to move in opposite directions.

```xml
<attr name="azToolbarBand" format="color" />
<attr name="azToolbarInk" format="color" />
```

### 3b. Colour (`app/src/main/res/values-night/colors.xml`)

Add one declaration beside the night teal block:

```xml
<color name="primary_band">#15574E</color>
```

comment: the band is a fill under light ink, so at night it keeps a dark teal instead of borrowing
the light teal that the countdown and labels need as ink.

Keep `primary`, `primary_dark`, `text_on_primary` exactly as they are now (`#4FC3B2`, `#3AAE9E`,
`#0A0F0E`).

### 3c. Theme items

| file | style | items |
| --- | --- | --- |
| `values/themes.xml` | base `Theme.Azangoo` | `azToolbarBand` = `@color/primary`; `azToolbarInk` = `@color/text_on_primary` |
| `values-night/themes.xml` | base `Theme.Azangoo` | `azToolbarBand` = `@color/primary_band`; `azToolbarInk` = `@color/text_on_teal` |

Daylight resolves to exactly the values used today, so nothing changes in the light column for any
skin. Do not add these to individual skins; the base is enough because no skin overrides them, and
`SkinContractTest` requires every style to declare `REQUIRED_ATTRIBUTES` - so if that test lists the
attributes, add the two names there too and let each skin inherit via the base, exactly as the
existing attributes work.

### 3d. The five layouts

In each of these, the toolbar band's `LinearLayout` changes `android:background="?attr/colorPrimary"`
to `android:background="?attr/azToolbarBand"`, and every `?attr/azTextOnPrimary` **inside that band**
(normally the back Button's textColor and the toolbar title's textColor) changes to
`?attr/azToolbarInk`:

- `layout/activity_city_picker.xml`
- `layout/activity_permission_health.xml`
- `layout/activity_qibla.xml`
- `layout/activity_settings.xml`
- `layout/activity_theme_picker.xml`

Change nothing outside the band in those files. `activity_main.xml` has no such band - leave it
alone. Do not touch `overlay_ticker.xml`.

## 4. Measured expectations

| pair | before this step | after |
| --- | --- | --- |
| band `#15574E` + ink `#F2EFE6` | band `#4FC3B2` + dark ink, 8.99 but glaring (lum 0.439) | **7.29 : 1**, band luminance **0.075** - darker than the old day-teal band's 0.121 |
| countdown `#4FC3B2` on card `#182120` | 7.66 | 7.66 unchanged |
| nav label on nav bar | 7.66 | 7.66 unchanged |
| section title / prayer time on page | 8.99 | 8.99 unchanged |
| today's circle: dark ink on `#4FC3B2` | 8.99 | 8.99 unchanged |
| day column, every skin | unchanged | unchanged |

## 5. The guard

Extend `ContrastGuardTest` with a third test, `nightToolbarBandIsDarkAndItsInkIsLight`:

1. Parse `values-night/themes.xml`, base `Theme.Azangoo` items, and resolve `azToolbarBand` and
   `azToolbarInk` through the night colour file.
2. Assert `contrast(azToolbarInk, azToolbarBand) >= 4.5`.
3. Assert `luminance(azToolbarBand) <= 0.153`, and say in the message that this is the ceiling under
   which cream ink can reach 4.5 : 1 **and** under which the band cannot glare on a near-black page.
4. Assert `azToolbarBand != colorPrimary` in the night column, so nobody can collapse the two roles
   back into one colour and quietly restore the glare.
5. Assert the day column also clears 4.5 (it measures 6.12).

Guard the guard: revert only the night `azToolbarBand` item to `@color/primary`, run, paste the exact
red text, restore. Report which assertion fired.

## 6. Out of scope

- Do not change `colorPrimary` or `azTextOnPrimary` at night.
- Do not touch `values/colors.xml`, `MonthGridView`, `ArcGaugeView`, `ThemePickerActivity`,
  `Notifier`, or the nav-label alpha.
- `assembleRelease` now succeeds at targetSdk 34; it is no longer a deliberate failure.
