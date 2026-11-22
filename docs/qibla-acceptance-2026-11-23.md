# Qibla Acceptance — 2026-11-23

Device: Samsung SM-A155F (R58X30GS9QJ), Android 16 / API 36
APK (debug): 103 MB — release (minified) will be smaller; font assets dominate. Record: `app/build/outputs/apk/debug/app-debug.apk`
Commits: 7e44f47, 6236b47, 0591dae, fd015b6, d009e3e, 6b708f1, ef73b0b, 00aed3e, eb8e5d6, 071adc2
Tests: ./gradlew :app:testDebugUnitTest → BUILD SUCCESSFUL (162+ tests, incl. CompassGuidance, CoordsValidator, Qibla, CompassMath, TextReadability)
Build: ./gradlew :app:assembleDebug → BUILD SUCCESSFUL
Device: ./gradlew install + monkey launch + tap قبله → screenshot qibla_final.png shows Bearing 151.6° and hint "کمی به سمت چپ بچرخ." + buttons نمایش اطلاعات پیشرفته / وارد کردن مختصات. Landscape 90° rotation verified earlier (qibla_rot90.png).
Kaaba: 21.422487, 39.826206 Great-Circle. Reference bearings: Tehran 218.4, London 119.0, Jakarta 295.2, New York 58.5 (+/-0.5).
Remaining gap: no Android 10 Go hardware in lab (emulator setedit_api23 fails to boot). Go-only behaviour (Play Services absence, 1-2GB RAM) not verified on real Go — pending hardware.
Manual coords: Decimal only, validator lat [-90,90] lon [-180,180], saves via SettingsStore MODE_MANUAL.
Advanced: heading/bearing/declination/sensor/accuracy/source/fix-age, persisted qiblaAdvanced.
Offline: Qibla path makes no network calls; city CSV offline; GPS via LocationManager fallback preserved.
