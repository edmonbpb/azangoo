# Azangoo — Soft Glass design system

Scope: surfaces only (cards, rows, sheets, toolbar). No backdrop blur. Works on API 26.

## Direction

The app currently reads as flat paper: an opaque cream page with white cards and a hairline
divider. Soft glass keeps that calm, but gives depth by making every raised surface translucent,
rounding it further, and putting a slow teal-to-gold gradient *behind* it so the glass has
something to sit on. Nothing moves and nothing blurs, so a 1 GB Go handset pays almost nothing
for the effect — the whole cost is one gradient drawable plus alpha on four shapes.

The gradient behind the glass is what makes this read as glass rather than as "cards with
transparency". On a flat solid background, translucent white is indistinguishable from opaque
white.

## Tokens

### Surfaces

| Token | Light | Night | Use |
| --- | --- | --- | --- |
| `glass_surface` | `#B3FFFFFF` (70%) | `#CC1B2624` | cards, sheets |
| `glass_surface_muted` | `#80FFFFFF` (50%) | `#99243230` | secondary rows |
| `glass_stroke` | `#40FFFFFF` | `#33FFFFFF` | 1dp top-edge highlight |
| `glass_stroke_edge` | `#140E6E63` | `#1FFFFFFF` | 1dp outer border |
| `glass_row_selected` | `#CCDCEFEA` | `#CC1E3A36` | active prayer row |
| `glass_row_pressed` | `#33FFFFFF` | `#33FFFFFF` | press state |
| `text_secondary_glass` | `#41535A` | `#9DAFAA` (unchanged) | secondary text on glass |

### Background (behind the glass)

| Token | Value |
| --- | --- |
| `bg_glass_top` | `#0E6E63` |
| `bg_glass_mid` | `#12867A` |
| `bg_glass_bottom` | `#F5F2EA` |
| `bg_glass_night_top` | `#0E1413` |
| `bg_glass_night_mid` | `#12312C` |
| `bg_glass_night_bottom` | `#0A0F0E` |
| `bg_glass_glow` | `#26C8A24A` (radial gold bloom, upper third) |

The light background runs deep teal at the top under the status bar and fades into the existing
cream at the bottom, so the header area carries the colour and the long prayer list stays on a
light, quiet field. Night does the reverse in low value so text contrast is unchanged.

### Shape and elevation

| Token | Old | New | Note |
| --- | --- | --- | --- |
| `card_radius` | 10dp | 20dp | glass wants a generous corner |
| `row_radius` | 6dp | 14dp | |
| `card_padding` | 14dp | 16dp | |
| elevation | none | 2dp | soft, never 6dp+ |

### Type and colour (unchanged)

`primary #0E6E63`, `accent #C8A24A`, `adhan_accent #D9B45C`, `text_primary #15242A`,
`text_secondary #5E6E72`, `ok_green #1B7F4B`, `warn_red #B3261E`.

Glass is a surface treatment, not a re-brand: the palette, the type scale and every string stay
exactly as they are.

## Contrast rules

Translucent white over teal drops text contrast fast, so these are measured, not estimated. The
composites below are the glass fill blended over the background band it sits on.

| Surface | `text_primary #15242A` | current `text_secondary #5E6E72` |
| --- | --- | --- |
| 70% glass over `#0E6E63` (worst case) | 10.13:1 pass | **3.38:1 fails AA** |
| 70% glass over `#12867A` | 10.74:1 pass | **3.58:1 fails AA** |
| 70% glass over `#F5F2EA` | 15.41:1 pass | 5.14:1 pass |
| 50% glass over `#0E6E63` | 7.16:1 pass | 2.39:1 fails |

Two consequences, both binding:

1. **`text_secondary` must darken to `#41535A` for anything sitting on glass above the cream
   band.** Measured: 5.12:1 over `#0E6E63`, 5.42:1 over `#12867A` — AA for body text. The existing
   `#5E6E72` is only 3.38:1 there, which passes as large text but not as the caption-sized labels
   this screen actually uses.
2. **The fill floor is a minimum, not a maximum.** Raising glass opacity *improves* contrast, so
   text-bearing surfaces use 70% (light) / 80% (night) and nothing goes below that. The 50%
   `glass_surface_muted` is for decorative or text-free surfaces only.

Night mode needs no change: `#E8E6DE` measures 12.24:1 and `#9DAFAA` 6.66:1 on the night glass
composite.

**2026-11-19 — what the night check above missed.** The paragraph just above is true about the two
text colours on the glass fill, and that is all it checked. It never looked at `colorPrimary` where
the app uses it as *text*: the big countdown, the active nav label, prayer times, section titles.
At night those were painted `#0E6E63` on near-black glass, measured **2.68 : 1** on the phone
(R58X30GSQJ, Android night mode on), far under the 4.5 floor. The name `primary` was serving two
opposite jobs - a fill under light ink, and ink on a dark surface - so `values-night/colors.xml` now
declares a light night teal (`#4FC3B2`, `#3AAE9E`) and the ink that sits on a teal fill goes dark
(`#0A0F0E`). The palette lines above are unchanged; only the night column gained values.

## What is deliberately excluded

- **Backdrop blur.** `RenderEffect` / `blurRadius` is API 31+; this app has `minSdk 26`. Faking it
  with a downscaled blurred bitmap costs a render pass per frame on the exact hardware the project
  targets.
- **Glass on the Adhan screen.** That screen is a full-bleed dark surface with one gold accent and
  it is shown over a lock screen at 4 AM. It keeps `adhan_bg` flat.
- **Animated or reactive gradients.** Battery, and the ticker overlay redraws every second.
- **Glass on the overlay ticker.** It already uses `overlay_bg` at 85% alpha over arbitrary app
  content; adding a stroke there fights whatever is behind it.

## Screen notes

- **Main.** Header text sits directly on the teal band (no card). The next-prayer card is the
  largest glass surface and gets the gold bloom behind it. Prayer rows stay flat inside one glass
  card — glass rows inside a glass card reads as mud.
- **Settings.** Section headers become unstyled text on the gradient; each setting group becomes
  one glass card with hairline dividers between rows instead of separate cards per row.
- **Health check.** The status line is the one place colour carries meaning; `ok_green` / `warn_red`
  must keep full opacity on glass. Do not tint them with the surface.
- **City picker.** The search field becomes a glass pill; results stay a flat list.

## Stitch handoff

This file is the input for `create_design_system_from_design_md`. Screens to generate once
authenticated, in this order: Main (light), Main (night), Settings (light), Adhan (unchanged, as
the control). Device target 393 x 852 dp, RTL, Persian strings.
