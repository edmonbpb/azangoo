# Contract — hero band text uses azToolbarInk so it stays readable in every skin and mode

Project: `C:\Users\edmon\Desktop\azangoo v2.1`.

**Bug.** The six header-band text views in `app/src/main/res/layout/activity_main.xml` use
`?attr/azTextOnTeal` (which maps to each skin's `*_on_accent`). That colour is designed for text
on a filled primary surface, not for the hero. Evidence from the phone (Samsung SM-A155F, fresh
build of HEAD `a98b2f1`, one skin per prefs file, process force-stopped between switches):

- ink day (`#FAFAF7` hero): hero text is white (`ink_on_accent` day = `#FFFFFF`) — white on paper,
  unreadable.
- ink night (`#0B0B0C` hero): hero text is near-black (`ink_on_accent` night = `#04101F`) —
  dark on black, unreadable.
- celestial / kashi / glass night: hero text is the dark on-accent colour on a dark hero gradient
  (e.g. `#0B0716` on `#22307A`) — low contrast.

**Target.** `azToolbarInk` already equals each skin's hero ink (`celestial_hero_ink`,
`kashi_hero_ink`, `glass_hero_ink`, `ink_ink`): light on the dark-gradient heroes in both modes,
and `ink_ink` flips dark in day / light in night on the flat ink hero. All other top-bar screens
(city picker, settings, qibla, …) already use `?attr/azToolbarBand` + `?attr/azToolbarInk` for the
same purpose.

**Change (the only change allowed).** In `app/src/main/res/layout/activity_main.xml`, change
`android:textColor="?attr/azTextOnTeal"` to `android:textColor="?attr/azToolbarInk"` on the SIX
text views inside `header_band` only: `text_clock`, `text_hijri`, `text_gregorian`, `text_jalali`,
`text_occasion`, `text_method`. Leave `bg_header_scrim.xml`, every other view in the file, and
`MonthGridView`'s use of `azTextOnTeal` (digit on a `colorPrimary` circle — that one is correct)
untouched. Do not touch theme, colour or drawable files.

**Hard rules.** No colour literals in layouts; no new strings; do not delete or rename existing
string names or view ids; Kotlin/XML comments in English. No Gradle, no adb, no git, no device
work — the controller builds, tests, commits, and runs the phone.

**Done when.** The diff is exactly six one-word attribute changes in `activity_main.xml` and the
report lists only that file.
