# Contract: two skin colours that ignore night mode (2026-11-19)

Two defects reported by the owner on his own phone, in his words: with the *minimal* ("خلوت")
appearance the calendar card is very white and its day numbers cannot be seen; with the *skeuo*
("کلاسیک برنجی") appearance the previous/next month buttons are a little too bright.

Both are the **same** root cause and this document is the whole specification. Do not widen the
scope: every other appearance measured clean.

## 1. Root cause

A drawable fill written as a literal colour (`#RRGGBB` or `#AARRGGBB`) cannot follow the night
column. When the theme swaps to `values-night/themes.xml`, every `?attr/...` reference changes and
the literal does not. Two drawables are built that way:

| file | literal fill | light | night |
| --- | --- | --- | --- |
| `drawable/bg_card_minimal.xml` | `#E6FFFFFF` (90% white, the card body) | page is white, so the card reads as white — fine | page is `#15171A`, the card stays near-white |
| `drawable/bg_button_skeuo.xml` | `#FFE9C9 → #E8CFA0 → #D4B57E` (the brass face) | brass on cream theme, dark ink — fine | brass stays bright while the ink turns cream |

## 2. Measured evidence (phone: R58X30GS9QJ, Android night mode ON, app dark mode = follow system)

Minimal skin, calendar card `<com.azangoo.adhan:id/card_calendar>`:

- card interior sampled at 4 points: **(232, 232, 233)** — i.e. `#E8E8E8`, the 90% white over the
  dark page, which is #E8E8E8 by compositing
- digit strokes in the first day row: **(157, 161, 167)** maximum darkness — the theme ink
  `#F2F3F4` antialiased against that near-white plate
- contrast between the two: **1.10 : 1** (WCAG AA for body text is 4.5 : 1)

Skeuo skin, `button_prev_month` and `button_next_month`:

- resting face sampled inside the button, above and below the glyph:
  **(250, 227, 192)** at the top, **(215, 185, 131)** at the bottom — the literal cream ramp
- the label ink in night mode is `#F3E4C6` (theme `android:textColorPrimary`)
- contrast: **1.06 : 1** against the lightest stop

Computed for every skin and both modes, the only text-on-face pairs below 4.5 : 1 are these two.
`brutal` and `liquid` were checked and are clean; their shadow layers read as black/fill in a naive
parser but the text sits on `?attr/azSurface` (brutal 16.67 : 1 in night, liquid 14.00 : 1).

## 3. Fix A — the minimal card body (one line)

In `app/src/main/res/drawable/bg_card_minimal.xml` replace

```xml
<solid android:color="#E6FFFFFF" />
```

with

```xml
<solid android:color="?attr/azSurface" />
```

and update the comment above it to say the plate now follows the theme instead of a fixed 90%
white. Keep the hairline (`?attr/azStrokeEdge`) and the 2dp radius exactly as they are.

Why `azSurface` and not a new colour: in light mode `azSurface` is `#FFFFFF`, which composites to
the same near-white the 90% wash produced against the white page (card `#FFFFFF` on page `#FFFFFF`,
visible by its hairline at 1.25 : 1 — measured). In night mode `azSurface` is `#15171A`, so the
digits land at **16.16 : 1** and the hairline at **1.35 : 1**. The card keeps the same
"barely a plate, defined by a hairline" relationship it has in daylight.

## 4. Fix B — the skeuo button face (the whole file, night-qualified)

Add **`app/src/main/res/drawable-night/bg_button_skeuo.xml`**: same structure, same radii, same
layer order as `drawable/bg_button_skeuo.xml`, with a dark brass ramp so cream ink reads on it.
The light file must not be touched.

Resting state:

```xml
<gradient
    android:type="linear"
    android:angle="270"
    android:startColor="#6E5725"
    android:centerColor="#5D491E"
    android:endColor="#4D3B18" />
<corners android:radius="8dp" />
<stroke android:width="2dp" android:color="?attr/colorAccent" />
```

Pressed state:

```xml
<gradient
    android:type="linear"
    android:angle="270"
    android:startColor="#5A4820"
    android:centerColor="#4A3A18"
    android:endColor="#3D2F13" />
<corners android:radius="8dp" />
<stroke android:width="2dp" android:color="?attr/colorAccent" />
```

plus the same 1dp bottom band the day file has, filled `?attr/colorAccent`, inset 8dp at the sides
and 2dp from the bottom, 3dp tall.

Measured against the night ink `#F3E4C6`:

| state | stops | ink contrast |
| --- | --- | --- |
| rest | `#6E5725` `#5D491E` `#4D3B18` | 5.48, 6.86, 8.56 |
| pressed | `#5A4820` `#4A3A18` `#3D2F13` | 7.02, 8.76, 10.36 |

`?attr/colorAccent` is `#D9B45C` in the night skeuo theme; as a non-text rim it reaches 3.48 : 1 on
the lightest stop, above the 3 : 1 floor for graphical boundaries. `?attr/azStrokeEdge` would be
`#8A6A2C`, only 1.37 : 1 — that is why the rim is not reused here.

The file must carry a comment saying: this exists because the day ramp is written in literal cream
and would stay bright while the label turns cream in night mode.

## 5. The guard (a test, not a checklist)

New JVM test `app/src/test/kotlin/com/azangoo/adhan/ui/ContrastGuardTest.kt`, no Android classes,
source-tree parsing like `SkinContractTest`. It must:

1. Read both theme columns (`values/themes.xml`, `values-night/themes.xml`) and collect, for each of
   the eight skin styles, the drawables named by `azCard`, `azButton`, `azButtonFilled`, `azRow`,
   `azNavBg`, `azNavPill`, `azHeroBackdrop` (glass names come from the base `Theme.Azangoo` style
   and are the un-suffixed files).
2. For each such drawable, find its **base face**: the bottom-most full-size fill — the first
   `<solid>`/gradient stop in document order whose `<item>` has neither `android:height`,
   `android:top`, `android:bottom`, nor `gravity` (those mark decorative bands).
3. Assert that the base face is **either** a `?attr/...` reference **or** that a file with the same
   name exists in `drawable-night/`. A literal base face with no night override is exactly the
   defect, because it cannot follow the night column.
4. Fail with a message naming the skin, the drawable and the literal colour, and explaining that a
   literal base face stays bright in night mode while the text turns light, so the text becomes
   unreadable.

Guard the guard: the test must be observed red before the fix lands. Break `bg_card_minimal.xml`
back to the literal on the fixed tree, run the test, see it name `bg_card_minimal.xml`, restore.
Report the exact assertion text.

## 6. Out of scope

- No change to `values/themes.xml` or `values-night/themes.xml`.
- No change to `drawable/bg_button_skeuo.xml` (the light ramp is correct and device-verified).
- No new theme attribute, no Kotlin code change.
- Do not touch the other seven appearances.
- `assembleRelease` is not a gate in this repository; at targetSdk 34 it passes anyway, since the
  old `ExpiredTargetSdkVersion` failure is gone.
