# Large-text contract — what breaks when the user picks step 3

Measured 2026-11-18 on the Samsung A15 (1080×2340, density 450 → 832×384 dp) with the bundled
Gandom font at text-size step 3 (`Fonts.scale(3) = 1.45`). Line heights were computed from each
font's real `hhea` ascent+descent, not from an approximation.

Step 3 multiplies every `sp` by 1.45. Three places in the layouts were sized against the step-0
line height and are now too small.

## 1. Section headers clip their own text (certain, on every screen, every style)

`app/src/main/res/layout/item_section.xml` put an 18sp title inside a **fixed 38dp** box.

How the numbers were obtained, in order, so the second one can be trusted over the first:

1. From each font's `hhea` ascent+descent I predicted a line of 30.5dp (system) to 42.1dp
   (Gandom) at step 3. That is an estimate: Android normalises the font metrics itself.
2. After the fix, `uiautomator` measured the real rendered node on the A15: `section_title`
   occupies **112px tall**, i.e. **39.8dp** at density 2.8125. The old fixed box was
   **38dp = 107px**. So Android allocated 5px more line than the box allowed: the bottom 5px of
   every section heading were cut, on every screen and every style.

Because the line is taller than the container, `gravity="center_vertical"` cannot help — Android
clips the line box, and the first loss is the descender of `ج ی ق ی`.

**Fix:** `wrap_content` height with `android:minHeight="@dimen/section_height"`, exactly the
pattern `item_city.xml` already uses for rows. Do not raise `section_height` — that would change
every screen at step 0 too.

## 2. Toolbar bands are fixed at 48dp

Five screens pin the top band to `@dimen/button_height` (48dp) while the band contains a
`@dimen/text_title` (18sp) label and a `text_body` (15sp) button. At step 3 with Gandom the title
line is 42.1dp, so the title clears the 48dp band by 5.9dp and the button by less.

Measured afterwards on the A15: the band stayed 135px (48dp) and the title sat inside it with
11px above and 12px below. So this one was **not** clipping on that phone — the change is
preventive, not a repair: 5.9dp is inside the range where a taller font or a system font-scale
the user has already dialled up would tip it over. Do not describe this as a fixed bug.

| file | element |
|---|---|
| `activity_city_picker.xml` | top band LinearLayout |
| `activity_permission_health.xml` | top band LinearLayout |
| `activity_qibla.xml` | top band LinearLayout |
| `activity_settings.xml` | top band LinearLayout |
| `activity_theme_picker.xml` | top band LinearLayout |

**Fix:** `layout_height="wrap_content"` plus `android:minHeight="@dimen/button_height"` on those
five bands. The bar keeps its 48dp look at step 0 and grows instead of clipping.

## 3. The qibla screen cannot be scrolled and overflows on 16:9 screens

`activity_qibla.xml` is a plain `LinearLayout` root with no scroll container. Worst case (compass
present, sun hint + calibration hint + bottom hint all visible) needs:

| device | dp H | needs at step 3 | room | verdict |
|---|---|---|---|---|
| Samsung A15 (19.5:9) | 832 | 665dp | 808dp | fits, 143dp spare |
| 1080p 5.5" (16:9) | 768 | 668dp | 744dp | fits, 76dp spare |
| compact 4.7" (16:9) | 655 | 661dp | 631dp | **overflow 31dp** |
| 720p 5.5" (16:9) | 640 | 666dp | 616dp | **overflow 50dp** |

On a short screen the last hint is cut off with no way to reach it. It does **not** reproduce on
the A15, and the emulator I created to test it died before the screen was opened, so the table
above is arithmetic on the real strings with the real font, not a sighting.

**Fix:** wrap everything below the toolbar in a `ScrollView` with
`android:fillViewport="true"`. `CompassDialView` has no `onTouchEvent`, so it cannot steal the
drag. Verified on the A15 at step 3 with Gandom: the screen now reports a `ScrollView` node from
y=215 to y=2205 containing the dial and all three paragraphs, and a vertical swipe moves the
content instead of doing nothing.

## Rules for whoever edits this

- The compass stays 240dp square: it is a dial, and scaling it with the text would lie about the
  bearing.
- Do not lower `text_title` or `text_body` to make things fit; the user asked for larger text.
- Any fixed `dp` height that wraps text is the defect pattern. Fixed heights for icons, dials and
  progress bars are fine.
- The guard test must go red if a future layout puts text back into a fixed-height box.
