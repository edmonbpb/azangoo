# Contract: every skin gives its own toolbar band colour

This corrects a regression introduced by `GLASS-NIGHT-BAND-CONTRACT.md`. Read section 1 only; you do
not need the earlier contracts.

## 1. The regression, measured on the phone

`azToolbarBand` and `azToolbarInk` were declared on the **base** styles (`Theme.Azangoo` in both
columns) and the five toolbar layouts now read them. The base carries one value, so every skin that
does not override them inherits that one value:

- day: band `#0E6E63`, ink `#FFFFFF`
- night: band `#15574E`, ink `#F2EFE6`

Measured on R58X30GS9QJ in the **skeuo** skin at night: the settings toolbar band sampled
`(21, 87, 78)` = `#15574E` with glyphs `(242, 239, 230)` = `#F2EFE6`. Readable (7.29 : 1) but wrong -
the skeuo band was brass `#D9B45C` before this work and is now a dark green strip. Every one of the
seven non-glass skins lost its accent colour in the band, in both modes:

| skin | band before (its own `colorPrimary`) | band now | ink now |
| --- | --- | --- | --- |
| skeuo | day `#6B4E1A`, night `#D9B45C` | `#0E6E63` / `#15574E` | `#FFFFFF` / `#F2EFE6` |
| neumo | `#4A5E78` / `#8FA6C4` | same as above | same |
| clay | `#9C4526` / `#F0A778` | same | same |
| minimal | `#14161A` / `#F2F3F4` | same | same |
| maximal | `#C9A227` / `#E3C45C` | same | same |
| brutal | `#111111` / `#FFD400` | same | same |
| liquid | `#4FD8E8` / `#7FE7F0` | same | same |
| glass | `#0E6E63` / `#4FC3B2` | `#0E6E63` / `#15574E` | correct for day, and the night band is the intended darker teal |

Only glass was meant to change, and only at night.

## 2. The fix

Restore each skin's own accent in the band by declaring the two attributes **inside every skin
style**, in both theme columns. The value is that skin's own `colorPrimary` / `azTextOnPrimary`, so
the band goes back to exactly what it was before this work - except glass at night.

Write these items into each `Theme.Azangoo.Skin.<Name>` style:

`values/themes.xml` (day), in every one of the eight skin styles, the same pattern as the sibling
items already there (single line, several items per line is the file's existing style):

```xml
<item name="azToolbarBand">?attr/colorPrimary</item><item name="azToolbarInk">?attr/azTextOnPrimary</item>
```

`values-night/themes.xml` (night): the same two items in **skeuo, neumo, clay, minimal, maximal,
brutal and liquid**. In the **glass** style instead:

```xml
<item name="azToolbarBand">@color/primary_band</item><item name="azToolbarInk">@color/text_on_teal</item>
```

Using `?attr/colorPrimary` inside a style is legal and is what keeps each skin's band in step with
its own accent automatically. For glass in the night column that would resolve to the light
`#4FC3B2`, which is exactly the glare this whole exercise is removing, so glass night names the dark
value directly.

Leave the base `Theme.Azangoo` items in place; they become the fallback for any style that omits the
pair, and removing them would break an unprefixed inflate.

## 3. Expected values and measured contrast after the fix

Day (all eight skins) and night (seven non-glass skins) return to their pre-work values. Contrast for
each, computed from the resolved literals:

| skin | day band / ink | day contrast | night band / ink | night contrast |
| --- | --- | --- | --- | --- |
| glass | `#0E6E63` / `#FFFFFF` | 6.12 | **`#15574E` / `#F2EFE6`** | **7.29** |
| skeuo | `#6B4E1A` / `#FFF8E7` | 7.27 | `#D9B45C` / `#1A120A` | 9.37 |
| neumo | `#4A5E78` / `#FFFFFF` | 6.64 | `#8FA6C4` / `#0F151C` | 7.36 |
| clay | `#9C4526` / `#FFF3E9` | 5.85 | `#F0A778` / `#241610` | 8.77 |
| minimal | `#14161A` / `#FFFFFF` | 18.11 | `#F2F3F4` / `#121417` | 16.61 |
| maximal | `#C9A227` / `#1A1206` | 7.66 | `#E3C45C` / `#14100A` | 11.11 |
| brutal | `#111111` / `#FFFFFF` | 18.88 | `#FFD400` / `#111111` | 13.19 |
| liquid | `#4FD8E8` / `#06121A` | 11.11 | `#7FE7F0` / `#06121A` | 13.15 |

Every pair clears 4.5 : 1. The glass night band's luminance is 0.075, below the 0.153 ceiling that
keeps it from glaring on a near-black page, and darker than the 0.121 the old day-teal band had.

## 4. The guard

New test in `ContrastGuardTest`, `everySkinGivesTheBandItsOwnAccent`:

1. For each of the eight skins, in both columns, resolve `azToolbarBand` **from that skin's own style
   merged over its base**, and `azToolbarInk` the same way.
2. Assert the resolved band equals the skin's own resolved `colorPrimary`, **except** for glass in
   the night column where it must equal the night `primary_band` value and must NOT equal the night
   `colorPrimary`. That exception is the point of the whole design and the test must name it.
3. Assert `contrast(azToolbarInk, azToolbarBand) >= 4.5` for all sixteen pairs.
4. Assert `luminance(azToolbarBand) <= 0.153` for the glass night pair only, with the reason in the
   message (cream ink needs the band that dark, and a lighter band glares).

Guard the guard: delete the two items from the skeuo style in `values/themes.xml` only, run, paste
the exact red text, restore. It must name skeuo and say the band no longer matches the skin's accent.

## 5. Out of scope

- Do **not** change `colorPrimary` or `azTextOnPrimary` anywhere.
- Do not change `values/colors.xml` or the night `primary_band` value.
- Do not touch the layouts; they already read the two attributes.
- Do not run `assembleRelease` (targetSdk 29 by design).
