# Qibla Phase 1 — Shared Contract (Android 10 Go, API 29+)

Source of truth for all subagents. Do NOT re-derive the requirement. Read this file first.

## Locked decisions
- Kaaba: 21.422487, 39.826206 (WGS84 centre). Great-Circle bearing only.
- Keep existing CompassMath.kt, CompassController.kt, Qibla.bearing formula unchanged.
- minSdk=29, targetSdk=29 (Android 10 Go). No behaviour change in this phase beyond items below.
- Offline first. No new network, no Play Services requirement.
- No Gradle runs by subagents (controller owns Gradle daemon — two agents fighting index.lock is forbidden).

## Item 1 — Fix Kaaba constants (file set: core/Coordinates.kt ONLY)
- Change KAABA_LATITUDE to 21.422487 and KAABA_LONGITUDE to 39.826206.
- Do NOT touch bearing formula, CompassMath, CompassController, or any UI.
- Verify with git diff --stat that only that file changed.

## Item 2 — Reference bearing tests (file set: test/ ONLY)
- Add/update JVM tests for Qibla.bearing with reference cities:
  Tehran (35.6892,51.3890) ~219 deg, London (51.5074,-0.1278) ~119 deg,
  Jakarta (-6.2000,106.8167) ~295 deg, New York (40.7128,-74.0060) ~58 deg.
- Tolerance ±0.5 deg. Tests must be pure JVM (no Android, no sensor, no device).
- Do NOT change production code in this item.

## Item 3 — Simple guidance helper (file set: core/CompassGuidance.kt NEW FILE ONLY, no UI wiring)
- New pure object CompassGuidance: fun guidanceFor(deltaDeg: Double): Guidance
  where delta = shortestDelta(deviceHeading, qiblaBearing) in -180..180.
  Guidance enum: TURN_LEFT, TURN_RIGHT, NEAR, ALIGNED.
  Thresholds: abs>30 -> TURN_*, 10..30 -> TURN_* (same enum, UI shortens text),
  5..10 -> NEAR_SLOW, <=5 -> ALIGNED. Keep it side-effect free and JVM-testable.
- Do NOT wire it into QiblaActivity yet (controller wires it later).
- Do NOT edit CompassMath.kt or Coordinates.kt in this item (disjoint file sets).

## Rules for every implementer
- Touch ONLY your file set. List your exact changed files in the report.
- An agent report is intent, not evidence — the controller verifies with git diff and tests.
- If a file in your file set is missing or conflicts, STOP and report which dispatch failed and why. Do not fall back to coding outside your set.
