# QIBLA — Remaining Plan (single handoff for next agent)

Audience: the next implementer agent continuing `azangoo v2.1` Qibla work.
Read this file + docs/qibla-phase{1,2,3}-contract.md first; this file is the remainder.

## 0. Locked decisions (do not re-derive)

- App target: Android 10 Go (API 29+). minSdk=29, targetSdk=29 (already committed in ef73b0b). Offline first, no Play Services requirement, Go RAM 1-2 GB, small APK.
- Kaaba (WGS84 centre): 21.422487, 39.826206. Great-Circle Initial Bearing ONLY (no Rhumb). File: app/src/main/kotlin/com/azangoo/adhan/core/Coordinates.kt (`Qibla` object).
- City fallback: keep current CSV gazetteer (cities.csv ~34k rows + cities_fa.csv). Do NOT import full GeoNames cities500 / alternateNamesV2.zip into APK (size + Go RAM). Expand cities_fa.csv incrementally only if needed; keep the online CitySearchOnline OUT of the Qibla path (Qibla must be fully offline).
- Sensor priority: TYPE_ROTATION_VECTOR -> TYPE_GEOMAGNETIC_ROTATION_VECTOR -> Accel+Mag. Keep CompassController.kt rotateForScreen() + GeomagneticField declination. Do NOT reintroduce Orientation Sensor (deprecated).
- Guidance thresholds (locked): |delta|<=5 ALIGNED, 5<..<=10 NEAR_SLOW, >10 TURN_LEFT/RIGHT. Helper: core/CompassGuidance.kt (`guidanceFor`, `isNearKaaba(deltaKm<1.0)`). Thresholds are data, not hard-coded UI strings.
- Engine untouched: CompassMath.kt (needleRotation, smooth, shortestDelta, isAligned, sunAzimuth), Qibla.bearing() formula. The engine already reports NO_COMPASS honestly via sun fallback — keep it.
- Team rule (AGENTS.md): every code change via subagent team. ONE shared contract per phase on disk; subagents read it (don't retype). Implementers ONE at a time (no parallel Gradle/index.lock), disjoint file sets, ~3 items per dispatch, one commit per item. Reviewers/auditors may run in parallel but must forbid Gradle. Controller owns: wiring, commits, device runs (Samsung SM-A155F, R58X30GS9QJ, Android 16/API 36 — available via adb), verifying every claim with git diff + ./gradlew. Agent report is intent, not evidence. No device work by implementers. If a dispatch fails (quota/tooling), STOP and report which dispatch failed and why — do not fall back to inline code.

## 1. What is DONE (verify with git log, don't redo)

- Phase 1 (docs/qibla-phase1-contract.md): 7e44f47 Kaaba fix; 6236b47 QiblaTest reference bearings (Tehran 218.4, London 119.0, Jakarta 295.2, New York 58.5, tol +/-0.5); 0591dae CompassGuidance helper.
- Phase 2 (docs/qibla-phase2-contract.md): fd015b6 guidance strings EN/FA (qibla_turn_left/right, qibla_near_slow); d009e3e CompassGuidanceTest; 6b708f1 wiring in QiblaActivity (delta=shortestDelta(heading,target), hysteresis via lastGuidance, ALIGNED keeps old facing logic, no new Views).
- Phase 3 (docs/qibla-phase3-contract.md): ef73b0b minSdk 26->29; 00aed3e CompassGuidance.isNearKaaba(); eb8e5d6 CompassGuidanceNearTest; 493fd50 contract.
- Device: built with :app:assembleDebug, installed on SM-A155F (R58X30GS9QJ). Portrait screencap shows Bearing 151.6° + "Turn a little to the left" (live guidance). Landscape 90° rotates UI, bearing preserved. Tests pass: :app:testDebugUnitTest --tests CompassGuidance* QiblaTest CompassMathTest (BUILD SUCCESSFUL).
- NOT done yet: wiring of isNearKaaba to any UI, Advanced panel, manual coords UI, Simple/Advanced toggle, TalkBack/fonts, 3-Go-device matrix, final APK size report.

## 2. Repo facts the next agent needs

- CWD: C:\Users\edmon\Desktop\azangoo v2.1. git branch master, clean at handoff (verify!).
- Build: ./gradlew :app:testDebugUnitTest (unit) and :app:assembleDebug (APK). Java toolchain is the system default (no toolchain block in build.gradle.kts — if you hit "No compatible toolchain", install Temurin 17/21, don't edit gradle config).
- Physical device for controller tests: adb -s R58X30GS9QJ (Samsung SM-A155F, Android 16). QiblaActivity is NOT exported; launch via MainActivity "قبله" button (monkey -p com.azangoo.adhan -c android.intent.category.LAUNCHER, then tap ~540,2100). Only the controller does device runs.
- QiblaActivity header note: isAligned tolerance 5° (CompassMath.isAligned default). Keep it in sync with ALIGNED <=5 if thresholds change — document, don't fork.
- Strings: app/src/main/res/values/strings.xml (EN) + values-fa/strings.xml (FA, RTL). Names qibla_*. Add both languages for every new string.
- SettingsStore (data/SettingsStore.kt): locationMode GPS/manual/device, hasCoordinates, cityName/countryName/timezoneId, locationFixTime. Manual coords flow must reuse these (don't invent a second store). SharedPrefs backend.
- City search: data/CityRepository.kt (offline CSV) — Qibla city fallback stays offline. CitySearchOnline.kt (Open-Meteo) is for prayer-times picker only; do NOT call it from Qibla.

## 3. Remaining work — Phase 4 (Advanced + Near-Kaaba wiring + mode toggle)

Contract file next agent MUST write first: docs/qibla-phase4-contract.md (controller writes it, 3 items, one commit per item).

### Item 4.1 — Wire isNearKaaba to QiblaActivity (file set: ui/QiblaActivity.kt + the 2 strings.xml ONLY)
- New strings (EN+FA): qibla_near_kaaba "You are within 1 km of the Kaaba — direction guidance is paused." / FA "در کمتر از ۱ کیلومتری کعبه هستی — راهنمای جهت متوقف است."
- In the heading/render path: if CompassGuidance.isNearKaaba(Coordinates.distanceKm(coordinates, KAABA)) then hide arrow/or show that string and skip bearing needle claim; else normal guidance. Use existing distanceKm (already in Coordinates companion). Keep timer-free: compute once per bearing update, not per sensor frame.
- Acceptance: with coordinates stubbed to 0.5 km from Kaaba, hint shows qibla_near_kaaba; at 2 km normal guidance returns. JVM test for the decision function (extract a pure `fun nearKaabaDecision(distanceKm)` in CompassGuidance if needed — but that would touch core/, so put the pure check in core in a separate item if you split; simpler: test via isNearKaaba already covered in Phase 3).
- Verify: git diff --stat only 3 files; ./gradlew :app:testDebugUnitTest passes; controller screenshots on device at real coords (guidance still shows left/right, not near-kaaba).

### Item 4.2 — Advanced info panel (file set: ui/QiblaActivity.kt + res/layout/activity_qibla.xml ONLY)
- Add a collapsible TextView (or small LinearLayout) BELOW text_qibla_sun showing on 2 lines: Declination°, Heading°, Bearing°, Sensor source + accuracy, coords + source + fix age minutes. Reuse existing CompassController data — you need to expose (not duplicate) declination + last accuracy from CompassController (add a small getter field; that's a second production file — to keep file sets disjoint, do this as its own item 4.2a if needed, or note the controller does the wiring and the subagent only touches QiblaActivity+layout and the contract documents the two new getters as controller-owned). NO new deps.
- TalkBack: contentDescription for the dial + guidance hint; keep min touch target sane on Go; no new color-only signal.
- Acceptance: on device Advanced shows plausible declination (Tehran ~4-5°); hides when collapsed; Simple text unchanged.

### Item 4.3 — Simple/Advanced toggle + persistence (file set: data/SettingsStore.kt + ui/QiblaActivity.kt ONLY)
- New pref key e.g. qibla_advanced (Boolean, default false) in SettingsStore (plain SharedPrefs). Toggle in QiblaActivity toolbar area (a small TextView/Button — reuse layout item 4.2 layout if you added it, else adjust in this item only). Persist, apply onResume, never clear bearing/position on toggle.
- Acceptance: restart app → mode retained; bearing identical across toggle (screenshot both).

Phase 4 verification (controller only): assembleDebug + testDebugUnitTest + adb screenshots portrait/landscape Simple & Advanced + ROTATION 90/180/270 check (automated rotation via settings user_rotation already proven; also do 3 physical yaw rotations reading guidance strings from logcat? At minimum, dump heading/guidance via a temporary debug log tag if needed — remove before release).

## 4. Remaining work — Phase 5 (Manual coords + Location fallback honesty)

Contract: docs/qibla-phase5-contract.md (3 items).

- 5.1 Manual coords entry (new file: ui/ManualCoordsActivity.kt + res/layout/activity_manual_coords.xml + AndroidManifest entry + strings EN/FA). Decimal only: two EditTexts (lat, lon), validation lat [-90,90], lon [-180,180], reject empty/out-of-range with plain FA/EN message, save via SettingsStore (mode=manual, lat/lon, cityName="Manual", fixTime=now). Reachable from Qibla when hasCoordinates==false OR from Advanced "Custom coords". No DMS in this phase.
- 5.2 Tests (app/src/test/... ManualCoordsValidatorTest.kt or similar, pure JVM): validator fun (extract to core/ as pure object, e.g. core/CoordsValidator.kt — separate sub-item if you create it, keep disjoint) + boundary cases (±90, ±180, just outside, empty, NaN, comma vs dot locale handling — document chosen behavior).
- 5.3 Location fallback wiring in QiblaActivity.render(): if hasCoordinates==false → qibla_needs_location (already) PLUS a visible button to open ManualCoordsActivity / CityPickerActivity; if MODE_GPS and fix age>NoFix (existing STALE logic) keep showing last bearing with "approximate/stale" hint string (new qibla_approx_location EN/FA). No online calls. Permission-denied and GPS-off already show text — ensure each has a city/manual entry point, not a dead end.

## 5. Remaining work — Phase 6 (Polish, Go-performance, release gates)

Contract: docs/qibla-phase6-contract.md (3 items).

- 6.1 Simple polish + accessibility (ui/QiblaActivity.kt + res/values*/... ONLY): hold-phone-flat hint only immediately after first open; figure-8 calibrate hint only when accuracy LOW (CompassController.onAccuracy already exists — ensure the new guidance text does NOT fight the calibrate toast; priority: low-accuracy > near-kaaba > left/right); ensure guidance text size uses text_body dimen (already) and not tiny caption for the main instruction — bump if needed; add TalkBack labels; check night + light skins.
- 6.2 Go performance/hygiene (main only, no UI): confirm sensors start ONLY in onResume/stop in onPause (already), SENSOR_DELAY_UI (already in CompassController), no continuous GPS (Qibla only calls updatePosition when stale — keep force=false default; verify no infinite loop in logs); record APK size (ls -lh app/build/outputs/apk/debug/app-debug.apk) and report in commit body; ensure ProGuard still assembles (:app:assembleRelease smoke).
- 6.3 Final gates (controller-run, no new prod code via subagent): unit suite green; 3-Go-device matrix (or note which Go devices were unavailable — must name them, e.g. "A155F Android16 used, no Go device available in lab, Go shot pending"); offline airplane GPS test; permission matrix (Precise allowed / Approximate only / Denied / GPS off) — each must land on a non-crash Qibla screen with a city/manual path; reference bearings re-verified; log the APK size + test XML paths in a docs/qibla-acceptance-YYYY-MM-DD.md (accepted as docs-only commit).

## 6. Out of scope (explicitly deferred, do not implement without a new decision)

- GeoNames SQLite / FTS5 / alternateNames bulk import; DMS input; TTS voice guidance; continuous GPS tracking; background location; online Qibla API of any kind; changing existing CompassMath/Qibla formulas or sensor priority order.
- Changing targetSdk from 29 or compileSdk in this remainder (separate migration).
- Anything that requires Play Services on the Qibla path.

## 7. How to resume (checklist for the next agent)

1. git status clean? git log --oneline -12 matches clean Phase 3 head above? If not, stop and report.
2. Write docs/qibla-phase4-contract.md (controller-owned) before any subagent dispatch.
3. Dispatch Item 4.1 via subagent (disjoint, one file set). Verify git diff, run :app:testDebugUnitTest YOURSELF (controller), commit one item. Repeat 4.2, 4.3. Same pattern for Phase 5, 6.
4. After each phase, assembleDebug + adb screenshots (portrait + landscape + 90/180/270 rotation) on R58X30GS9QJ. Drop APK-size note in commit body.
5. Close with acceptance doc + a final report in Persian RTL (<div dir="rtl">) listing commits, test evidence, device evidence, and what Go-device gaps remain. Do NOT claim a device result you did not run.

— End of remaining plan. Start at Phase 4, Item 4.1.
