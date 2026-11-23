# Contract — قطب‌نما wording fix (single item)

## Goal
Persian `qibla_no_compass` must say the phone has no **compass** (قطب‌نما), not "قبله‌نما".
English already says "has no compass" — no EN change. No code logic change.

## Item (only item, one commit)
- File set: `app/src/main/res/values-fa/strings.xml` ONLY (one line).
- Change:
  - OLD: `<string name="qibla_no_compass">این گوشی قبله‌نما ندارد؛ عدد بالا نسبت به شمال واقعی است.</string>`
  - NEW: `<string name="qibla_no_compass">این گوشی قطب‌نما ندارد؛ عدد بالا نسبت به شمال واقعی است.</string>`
- Do NOT touch: values/strings.xml, QiblaActivity.kt, any other string (qibla_live / qibla_low_accuracy keep قبله‌نما as product wording), any other file.
- Do NOT run Gradle (controller does). Do NOT touch device.

## Acceptance (controller verifies)
- `git diff --stat` shows only values-fa/strings.xml.
- `./gradlew :app:testDebugUnitTest` passes (StringParityTest untouched, same keys).
- Rebuild + reinstall on Samsung SM-A013G (RZ8R11M6JAH) → Qibla screenshot shows «این گوشی قطب‌نما ندارد…».

## Context
- Device A01 Core (SM-A013G, Android 10/API 29, 1 GB, no magnetometer) proved the NO_COMPASS branch live: Tehran 218.4°, London 119.0°, declination Tehran 5.2° / London 0.8°.
- String usages: QiblaActivity.kt (calibrate text + sunHint fallback). Wording fix only; usages unchanged.
