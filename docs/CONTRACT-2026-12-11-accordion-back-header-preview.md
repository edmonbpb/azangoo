# Contract — settings accordion/back behavior + real header-box preview

Date: 2026-12-11. App: `com.azangoo.adhan` (Azangoo). Kotlin views + viewBinding, minSdk 29, targetSdk 29.
Do not modernize the stack, do not add Material Components, do not run Gradle or touch a device.

## Shared decisions

- Accordion state lives in `SettingsPanelController.expanded` (LinkedHashSet of category ids, insertion order = opening order). It is saved in instance state; `build()` must not clear it.
- Search-forced-open categories must never be written into `expanded`.
- Chevron: a single down-pointing icon (`R.drawable.ic_chevron_down`), `GONE` while the body is closed, visible while open. It is its own click target (min 40dp box) that collapses the category. Header row tap keeps toggling too.

## Work item 1 — collapsed state during search (SettingsPanelController.kt)

- New per-search set: `private val collapsedWhileSearching = LinkedHashSet<String>()`.
- `onHeaderClick` no longer returns early when a query is active. With a query: toggle the category id in `collapsedWhileSearching`, repaint that header only (body GONE/VISIBLE, chevron matching), and never write `expanded`.
- `applyFilter()`:
  - blank query: body visible iff id in `expanded`; chevron matching; also clear `collapsedWhileSearching`.
  - active query: category body visible iff header visible and id not in `collapsedWhileSearching`; chevron visible with the body.
- `clearSearch()` must drain `collapsedWhileSearching`.
- New public API for back handling:
  `fun closeTopOpenCategory(): Boolean` — when a query is active return false; otherwise remove and close the most recently opened id in `expanded`; repaint that header; return true if something was closed.
- Remove `OPEN_ROTATION`/`CLOSED_ROTATION` if nothing uses them any more.

## Work item 2 — chevron layout (item_section.xml) and icon

- `section_chevron`: 40dp square, `padding="10dp"`, `src="@drawable/ic_chevron_down"`, `visibility="gone"`, `clickable`/`focusable` not set in XML (controller sets the listener), `background="?attr/selectableItemBackgroundBorderless"`, contentDescription stays set by the controller.
- New `res/drawable/ic_chevron_down.xml`: 24dp vector, path `M7.41,8.59L12,13.17l4.59,-4.58L18,10l-6,6 -6,-6z`, fill `#FF000000` (tinted in layout, unchanged tint attribute).
- New strings in BOTH `values/strings.xml` and `values-fa/strings.xml`: `settings_collapse_section` (en "Collapse section", fa "بستن این بخش").

## Work item 3 — back closes the open category (MainActivity.kt, SettingsActivity.kt)

- `MainActivity.backToTimes.handleOnBackPressed()`: when the settings tab is active and `settingsPanel?.closeTopOpenCategory() == true`, return without leaving the tab. Otherwise keep `selectTab(TAB_TIMES)`.
- `SettingsActivity`: register an `OnBackPressedCallback(true)`; on back, if `controller.closeTopOpenCategory()` return, else fall through to `finish()`. The toolbar `button_back` runs the same "close first, then finish" logic.

## Work item 4 — real header-box preview (extraction, no duplicated markup)

- Move the six header compositions out of `activity_main.xml` lines of the `header_band` FrameLayout into `res/layout/include_header_band.xml` unchanged: root `FrameLayout` id `header_band` with `bg_header_scrim`; children `header_center`, `header_spread`, `header_chips`, `header_columns`, `header_trio`, `header_glass` with their current ids and contents (all six start `gone` except none forced visible).
- `activity_main.xml` replaces that FrameLayout with `<include android:id="@+id/header_band" layout="@layout/include_header_band" android:layout_width="match_parent" android:layout_height="wrap_content" />`.
- View binding therefore nests: `binding.headerBand` is `IncludeHeaderBandBinding`; child access is `binding.headerBand.textClockCenter` etc., and the root view is `binding.headerBand.root`. Update every MainActivity reference, including `headerTexts()` (42 ids) and `applyHeaderStyle()` (6), and `binding.headerBand.setBackgroundResource(...)` → `binding.headerBand.root.setBackgroundResource(...)`.
- New shared helper `ui/HeaderTextBuilder.kt`:
  ```kotlin
  data class HeaderLines(
      val clock: String, val jalali: String, val hijri: String, val showHijri: Boolean,
      val gregorian: String, val occasion: String?, val location: String, val method: String
  )
  object HeaderTextBuilder {
      fun lines(activity: AppCompatActivity): HeaderLines
      fun fill(binding: IncludeHeaderBandBinding, lines: HeaderLines) // all six copies, hijri/occasion visibility included
      fun show(binding: IncludeHeaderBandBinding, headerStyle: String) // exactly one of the six visible
  }
  ```
  `lines()` reproduces today's `renderHeader` computations exactly (Jalali line, measured Hijri with offset fallback, occasion decade-day/next-event text, `prayer_horizon` location, calculation method). `MainActivity.renderHeader` delegates to `lines()` + `fill()` and must keep the existing countdown clock tick working.
- `ThemePickerActivity` header rows: tapping ANY of the six rows (including the currently selected one) opens the preview. Preview host inflates `include_header_band`, calls `HeaderTextBuilder.fill` and `HeaderTextBuilder.show` with the pending header, and the Apply button stores `settings.headerStyle` as today. Remove the old `preview_header_card.xml` stand-in only if nothing else uses it.
- Keep the preview title line and the smooth scroll into view.

## Tests (one small source/layout guard each)

- `SettingsAccordionSourceTest`: `item_section.xml` chevron is gone-by-default and uses `ic_chevron_down`; controller declares `collapsedWhileSearching` and `closeTopOpenCategory` and gives the chevron its own `setOnClickListener`.
- `HeaderPreviewContractTest`: `activity_main.xml` contains exactly one `include` of `include_header_band` and no direct `header_center` view; the include declares the six header ids; `ThemePickerActivity` inflates `R.layout.include_header_band` and calls `HeaderTextBuilder`.

## Forbidden

- No Gradle, no adb, no device, no commits.
- No changes to widget code, skins, strings other than `settings_collapse_section`, or unrelated layouts.
