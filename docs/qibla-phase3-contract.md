# Qibla Phase 3 — Shared Contract (Android 10 Go, API 29+)

Source of truth. Read this file first. Do not re-derive.

## Locked
- Kaaba 21.422487, 39.826206; Great-Circle; Offline; No Play Services.
- No Gradle by subagents (controller owns daemon + device A155F).

## Item 7 — minSdk 29 (file set: app/build.gradle.kts ONLY)
- Change minSdk 26 -> 29. Update adjacent comment to "Android 10 Go (API 29+)".
- Do NOT touch targetSdk=29, compileSdk, dependencies, or any Kotlin.
- Report git diff --stat for that file only.

## Item 8 — Near-Kaaba guard, pure helper (file set: core/CompassGuidance.kt ONLY)
- Add `fun isNearKaaba(distanceKm: Double): Boolean = distanceKm < 1.0` with KDoc explaining bearing meaningless within 1 km.
- Do NOT change existing guidanceFor logic, enum, or any other file.
- Do NOT wire into Activity in this item.

## Item 9 — Tests for near-Kaaba guard (file set: test/ ONLY, new file CompassGuidanceNearTest.kt)
- Pure JVM, JUnit4. Assert 0.0=true, 0.99=true, 1.0=false, 5.0=false, NaN? If NaN, define as false and document.
- Do NOT edit production code.

## Rules (every implementer)
- ONE item per dispatch, touch ONLY your file set. One commit per item by controller.
- Evidence = git diff + controller Gradle run. Agent report alone is not evidence.
- If file set conflicts or contract missing, STOP and report which dispatch failed and why.
