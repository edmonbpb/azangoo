# Qibla Phase 2 — Shared Contract (Android 10 Go, API 29+)

Source of truth for wiring CompassGuidance to QiblaActivity. Read this file first; do not re-derive.

## Locked
- Kaaba 21.422487, 39.826206; Great-Circle only.
- minSdk=29, targetSdk=29. Offline first. No new network. No Play Services.
- No Gradle by subagents (controller owns daemon).

## Item 4 — Guidance strings (file set: app/src/main/res/values/strings.xml + values-fa/strings.xml ONLY)
Add exactly these keys (UTF-8, same style as existing qibla_*):
- qibla_turn_left: EN "Turn a little to the left." / FA "کمی به سمت چپ بچرخ."
- qibla_turn_right: EN "Turn a little to the right." / FA "کمی به سمت راست بچرخ."
- qibla_near_slow: EN "Almost there — turn very slowly." / FA "نزدیک شدی! خیلی آرام بچرخ."
Do NOT change existing strings, layouts, or Kotlin.

## Item 5 — Guidance unit tests (file set: app/src/test/ ONLY, new file CompassGuidanceTest.kt)
- Pure JVM, no Android. Cover boundaries: 5.0 -> ALIGNED, 5.1/10.0/10.1 -> NEAR_SLOW vs TURN,
  -6 -> NEAR_SLOW, -12 -> TURN_LEFT, +12 -> TURN_RIGHT, 180 -> TURN_RIGHT, -180 -> TURN_LEFT, 0 -> ALIGNED.
- Use JUnit4 style like CompassMathTest. Do NOT edit production code.

## Item 6 — Wire into QiblaActivity (file set: app/src/main/kotlin/com/azangoo/adhan/ui/QiblaActivity.kt ONLY)
- Import com.azangoo.adhan.core.CompassGuidance.
- In onHeading, compute delta = CompassMath.shortestDelta(heading.toDouble(), target) then guidance = CompassGuidance.guidanceFor(delta).
- Map: TURN_LEFT -> R.string.qibla_turn_left, TURN_RIGHT -> qibla_turn_right, NEAR_SLOW -> qibla_near_slow, ALIGNED -> keep existing facing logic (setAligned + textQiblaFacing VISIBLE).
- Hysteresis: only change binding.textQiblaHint text when guidance != lastGuidance (add private var lastGuidance field). Reset in render() when bearing==null.
- Keep existing sun fallback, calibrate, bearing logic untouched. Do NOT change layout, CompassGuidance.kt, Coordinates.kt.
- For 90/180/270 rotation: heading already comes from rotateForScreen in CompassController, so no new math here — just ensure wiring works under landscape (controller owns device test).
- Do NOT add new Views; reuse textQiblaHint.

## Rules
- Touch ONLY your file set. One commit per item. Report git diff --stat for your files.
- Evidence required: controller verifies with git diff + ./gradlew :app:testDebugUnitTest.
  Agent report alone is not evidence.
- If strings missing (item 4 not done), STOP — do not hardcode text.
