# Where to look first

`docs/` is an archive as much as a manual: contracts, plans and test reports from every phase of the
project sit next to the handful of files that describe the code as it is today. This index says which
is which, so a contract from November is never read as a description of the current build.

Rule of thumb: only the **Living docs** are kept true by hand. A **Contract** is a promise made before
a change and is only as current as the commit it shipped in. Everything under **History** is a record,
not an instruction.

---

## 1. Living docs — describe the shipped build

| File | What it is | Keep updated when |
|---|---|---|
| [`../README.md`](../README.md) | Project overview: network paths, target SDK, accuracy, build, verification | any user-visible feature, dependency, network call or build rule changes |
| [`PRIVACY-POLICY.md`](PRIVACY-POLICY.md) | The public privacy policy, also the source of the Play policy URL | a new data path, recipient or stored value exists |
| [`DATA-SAFETY.md`](DATA-SAFETY.md) | Answers for the Play data-safety form, each with the code that proves it | the same change as the policy, plus any permission change |
| [`STORE-LISTING-2026-12-09.md`](STORE-LISTING-2026-12-09.md) | Persian and English copy for the Bazaar listing (updated 2026-12-13) | a release changes features or screenshots |
| [`TEST-PLAN-USER-JOURNEYS.md`](TEST-PLAN-USER-JOURNEYS.md) | Manual journeys to run on a real device before a release | a journey is added or its expected result changes |
| [`../ASSETS.md`](../ASSETS.md) | Provenance, licence and encoding for every bundled asset | an asset is added, replaced or re-encoded |

The first four rows must agree with each other. `DATA-SAFETY.md` §5 has the grep commands that
prove the network and permission claims; run them before a submission, not after.

## 2. Active contracts — still decide how the build behaves

Read these when changing the area they cover; they are the reason the code looks the way it does.

| Area | Files |
|---|---|
| Platform and release | `TARGET-SDK-34-CONTRACT.md`, `BAZAAR-UPDATER-CONTRACT.md`, `CONTRACT-2026-12-09-bazaar-release.md` |
| Adhan playback | `ADHAN-DURATION-CONTRACT-2026-12-06.md`, `SOUNDS-CONTRACT.md`, `NUMBERED-ADHAN-CONTRACT.md`, `.sound-replacement-contract.md` (at the repository root) |
| Prayer log and reports | `PRAYER-LOG-CONTRACT-2026-12-05.md`, `REPORT-FORM-CONTRACT-2026-12-05.md`, `CONTRACT-2026-12-13-report-without-coordinates.md` |
| Home-screen widgets | `widget-contract.md`, `CONTRACT-2026-12-09-widgets-suite.md`, `CONTRACT-2026-12-10-settings-search-two-sizes.md`, `CONTRACT-widgets12-restore.md` |
| Settings and header | `CONTRACT-2026-12-11-accordion-back-header-preview.md` |
| Theme and type | `THEME-CONTRACT.md`, `FOUR-THEMES-CONTRACT.md`, `SKINS-CONTRACT.md`, `TYPE-AND-TEXT-CONTRACT.md`, `CONTRAST-CONTRACT-2026-11-19.md`, `LARGE-TEXT-CONTRACT.md`, `TOOLBAR-ACCENT-CONTRACT.md`, `HERO-INK-CONTRACT.md`, `GLASS-NIGHT-CONTRACT.md`, `GLASS-NIGHT-BAND-CONTRACT.md` |
| Recent apps and support | `RECENT-APPS-CONTRACT-2026-12-06.md`, `SUPPORT-DONATE-CONTRACT.md` |

Two of these are partly superseded and are kept only as background:

- `CONTRACT-2026-12-10-settings-search-two-sizes.md` §4 asked for exactly two widget layouts. The
  Bento work that followed restored four (`SLIM`, `SQUARE`, `STANDARD`, `FULL`), so the code, not
  that section, is the truth about sizes.
- `SKINS-CONTRACT.md` was written when there were eight appearance skins and two Adhan palettes; the
  current list of Adhan screen styles is the six entries in `ui/AdhanScreenStyle.kt`.

## 3. History — a record of how the build got here

Do not follow these as instructions. They are useful when a current rule looks arbitrary and you
need the reason, or when a regression points back at an earlier fix.

| Group | Files |
|---|---|
| Phase-by-phase build contracts | `PHASE-1-CONTRACT.md` … `PHASE-6B-CONTRACT.md` (including `PHASE-1B`) |
| Qibla work | `qibla-phase1-contract.md`, `qibla-phase2-contract.md`, `qibla-phase3-contract.md`, `qibla-remaining-plan.md`, `qibla-stringfix-contract.md`, `qibla-acceptance-2026-11-23.md` |
| Bug-fix waves and closures | `BUGFIX-WAVE1-CONTRACT.md`, `BUGFIX-WAVE2-CONTRACT.md`, `CLOSE-2026-11-18.md`, `CLOSE-2026-11-18-readability-and-fonts.md` |
| Plans that were executed or dropped | `PLAN-2026-11-17-fixes-and-calendar.md`, `PLAN-2026-12-09-bazaar-release.md`, `PLAN-2026-12-09-widgets-suite.md`, `PLAN-android16-defects.md`, `RELEASE-PLAN-2026-12-03-commercial.md`; at the repository root: `PLAN-mini-player-and-alert.md`, `PLAN-settings-accordion.md`, `contract-mini-player.md` |
| Test reports | `test-report.md`, `test-report-r2.md`, `docs/reports/raw/` (169 captured XML dumps and screenshots from device passes) |
| Research and design notes | `COMPARISON-2026-12-09-bazaar-prayer-apps.md`, `handoff-location-horizon-adhan-sounds-2026-11-25.md`, `superpowers/` (three design write-ups) |
| Licence texts | `fonts-src/` (OFL texts for the five bundled Persian fonts) |

## 4. Naming a new document

- A contract written before a change: `CONTRACT-YYYY-MM-DD-topic.md`.
- A plan: `PLAN-YYYY-MM-DD-topic.md`.
- A closure report: `CLOSE-YYYY-MM-DD-topic.md`.

When a new contract supersedes an old one, add one line to the old file pointing at the new one
instead of rewriting it, and move it into §3 of this index. Only §1 files should ever be edited to
describe the present.
