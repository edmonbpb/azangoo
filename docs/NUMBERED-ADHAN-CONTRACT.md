**Superseded 2026-12-03.** The recordings this document discusses were supplied by the app
owner, who states that he holds the rights to them and intends commercial distribution. The
licensing concerns raised below therefore do not apply, and the numbered/Sibseiah sets are no
longer shipped. See `ASSETS.md` §1.6.

# Numbered adhan list — contract

Task: the twelve adhan files the user dropped in the repository root are to become numbered
options in the per-prayer sound picker.

## 0. Licence — read this before touching anything

These twelve files are byte-identical to downloads from sibesiah.com (verified by SHA-256 against
the copies kept on the Desktop). That site's terms page states that all content is its property
and that any use without written permission will be pursued. The user was told this once and
chose to include them anyway. **They therefore must never be presented as freely licensed, and
`ASSETS.md` must say plainly where they came from and that the user carries the responsibility for
publishing them.** Do not add a licence claim, a CC label or a "public domain" line to them.

## 1. The audio, already prepared

Twelve files sit in `C:\Users\edmon\AppData\Local\Temp\az12\` as `azan_01.ogg` … `azan_12.ogg`.
They are mono 22.05 kHz Vorbis, loudness-normalised to -18 LUFS, each cut on a detected pause
between 80 and 104 s and faded out over 1.6 s. Total 2 509 690 B ≈ 2.39 MiB. Do not re-encode or
rename them; copy them as they are into `app\src\main\res\raw\`.

Numbering, in the order the user's files appear in the page he copied them from:

| # | res name | who |
|---|---|---|
| 1 | `azan_01` | قاسم رضیعی |
| 2 | `azan_02` | حسن رضائیان |
| 3 | `azan_03` | حسین صبحدل |
| 4 | `azan_04` | حسین کرمی |
| 5 | `azan_05` | حسینعلی شریف |
| 6 | `azan_06` | راغب مصطفی غلوش |
| 7 | `azan_07` | سعید طوسی |
| 8 | `azan_08` | مرتضی سادات فاطمی |
| 9 | `azan_09` | کریم منصوری |
| 10 | `azan_10` | محمد آقاتی |
| 11 | `azan_11` | محمد طوخی |
| 12 | `azan_12` | محمدحسین ابوزید |

## 2. Code shape

Same data-driven shape the four earlier muezzins already use — do not invent a new path:

1. `app/src/main/kotlin/com/azangoo/adhan/data/SoundSpec.kt`
   - twelve constants `BUNDLED_AZAN_01` … `BUNDLED_AZAN_12`, each `SoundSpec(Kind.BUNDLED, "azan_01")` …
   - append them to `bundledOptions` in numeric order, **after** `BUNDLED_AZAN_HARAK` and
     **before** `BUNDLED_CHIME`; `SILENT` stays last.
   - twelve rows in the `bundledResId` table.
   - update the KDoc above `bundledOptions` so the stated count is true.
2. `app/src/main/kotlin/com/azangoo/adhan/ui/SettingsActivity.kt` — twelve branches in
   `soundName`, `BUNDLED_AZAN_01 -> R.string.sound_azan_01`, … in numeric order, before the
   chime branch. `else` stays last.
3. `app/src/main/res/values/strings.xml` and `values-fa/strings.xml` — twelve keys per file,
   `sound_azan_01` … `sound_azan_12`, placed right after `sound_azan_harak`.

Label text, because the user asked for numbering to be visible:

- English, exactly: `Adhan 1 — Ghasem Razi'i`, `Adhan 2 — Hasan Rezaian`, `Adhan 3 — Hossein
  Sobhdel`, `Adhan 4 — Hossein Karami`, `Adhan 5 — Hossein-Ali Sharif`, `Adhan 6 — Ragheb
  Mostafa Gholush`, `Adhan 7 — Saeed Tousi`, `Adhan 8 — Morteza Sadat Fatemi`, `Adhan 9 — Karim
  Mansouri`, `Adhan 10 — Mohammad Aghati`, `Adhan 11 — Mohammad Toukhi`, `Adhan 12 — Mohammad
  Hossein Abu-Zeid`.
- Persian, exactly (Persian digits, RTL; keep the ZWNJ only where it already appears in the name):
  `۱. اذان قاسم رضیعی`, `۲. اذان حسن رضائیان`, `۳. اذان حسین صبحدل`, `۴. اذان حسین کرمی`,
  `۵. اذان حسینعلی شریف`, `۶. اذان راغب مصطفی غلوش`, `۷. اذان سعید طوسی`,
  `۸. اذان مرتضی سادات فاطمی`, `۹. اذان کریم منصوری`, `۱۰. اذان محمد آقاتی`,
  `۱۱. اذان محمد طوخی`, `۱۲. اذان محمدحسین ابوزید`.

## 3. Things that must not change

- `adhan.ogg`, `chime.ogg`, `beep.ogg` and the four earlier `azan_qatar/fouad/suraihi/harak`
  entries stay exactly as they are.
- The default sound stays `BUNDLED_ADHAN`. `decode`, `encode`, the `AdhanPlayer` fallback and the
  notification channel wiring are untouched.
- No new permission, no runtime download.

## 4. The guard

`BundledSoundTest` already fails when an `azan_*.ogg` in `res/raw` is not offered, when an offered
asset has no `bundledResId` row, or when a `sound_azan_*` key is missing from either language.
Adding twelve entries must leave that test green — and it must go red if one of the twelve rows is
left out. Prove the red once.
