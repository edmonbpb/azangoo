# Location Horizon and Adhan Audio Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Show the current manual or GPS place name in the prayer header and both automatic-location controls, and make every bundled Adhan recording deterministically selectable and playable.

**Architecture:** Reuse the existing `SettingsStore.cityName` and `ScheduleRepository.positionLabel()` as the single location-label source. Keep location acquisition one-shot, move reverse geocoding off the main thread, and retain the last name on failure. Replace the random Sibseiah resolver with 35 explicit audio-only OGG resources and deterministic resource references.

**Tech Stack:** Kotlin, Android Views/ViewBinding, JUnit 4, Gradle 8.7, FFmpeg 9.0.1.

**Spec:** This file is the approved shared contract. The user selected “OGG and track all 35” on 2026-11-24.

## Global Constraints

- `minSdk = 29`, `targetSdk = 29`, `compileSdk = 34`; do not change them.
- No Compose, Material Components, new Gradle dependency, continuous GPS, or background location.
- Manual and GPS labels come from the existing `SettingsStore` fields; do not add a second location-name store.
- Reverse geocoding must not block the main thread. If it returns no name, use the nearest bundled city for both fresh GPS and cached fixes.
- Turning GPS off must preserve the last detected name. Turning GPS on requests one fix and refreshes the visible label.
- Add every user-visible string to both `values/strings.xml` and `values-fa/strings.xml`; preserve RTL and accessibility.
- Sibseiah and numbered recordings have no public redistribution permission. This work is for private/personal use; do not publish or push publicly.
- Agents must not run Gradle, install, or use a device. The controller alone runs tests/builds, one at a time.
- Do not create commits unless the user explicitly asks. The user asked to continue in the current checkout, so work in place on `master`.

---

### Task 1: Write failing contract tests

**Files:**
- Create: `app/src/test/kotlin/com/azangoo/adhan/data/LocationNamePolicyTest.kt`
- Create: `app/src/test/kotlin/com/azangoo/adhan/ui/LocationHeaderTest.kt`
- Create: `app/src/test/kotlin/com/azangoo/adhan/ui/LocationControlsTest.kt`
- Create: `app/src/test/kotlin/com/azangoo/adhan/data/SoundSpecTest.kt`
- Modify: `app/src/test/kotlin/com/azangoo/adhan/ui/BundledSoundTest.kt`

**Interfaces:**
- Produces: `LocationNamePolicy.cityName(locality, subLocality, adminArea, featureName): String`.
- Produces: `SoundSpec.sibOptions: List<SoundSpec>` containing exactly `azan_sib_01` through `azan_sib_35`.
- Produces: `SoundSpec.decode("bundled:azan_sib") == SoundSpec(Kind.BUNDLED, "azan_sib_01")`.

- [ ] **Step 1: Add pure location-name tests**

```kotlin
class LocationNamePolicyTest {
    @Test fun prefersLocality() {
        assertEquals("Tehran", LocationNamePolicy.cityName("Tehran", "District", "Province", "Feature"))
    }
    @Test fun fallsBackInOrder() {
        assertEquals("District", LocationNamePolicy.cityName(" ", "District", "Province", "Feature"))
        assertEquals("Province", LocationNamePolicy.cityName(null, null, "Province", "Feature"))
        assertEquals("Feature", LocationNamePolicy.cityName(null, null, null, "Feature"))
    }
    @Test fun blankReturnsEmpty() {
        assertEquals("", LocationNamePolicy.cityName(" ", null, "", "  "))
    }
}
```

- [ ] **Step 2: Add UI source guards**

`LocationHeaderTest` must read `activity_main.xml`, `MainActivity.kt`, and both string files and assert:

- `activity_main.xml` contains `@+id/text_location`.
- `MainActivity.kt` contains `R.string.prayer_horizon` and `positionLabel(`.
- Both string files contain `name="prayer_horizon"`.

`LocationControlsTest` must assert:

- `item_setting_switch.xml` contains `@+id/setting_value`.
- `SettingsActivity.kt` contains `positionLabel(` and `LocationController.updatePosition(`.
- `activity_city_picker.xml` contains `@+id/text_device_location`.
- `CityPickerActivity.kt` contains `positionLabel(` and `LocationController.updatePosition(`.
- Both string files contain `location_finding`, `location_permission_needed`, and `location_fix_failed`.

- [ ] **Step 3: Add deterministic sound tests**

```kotlin
class SoundSpecTest {
    @Test fun sibCollectionHasThirtyFiveStableChoices() {
        assertEquals(35, SoundSpec.sibOptions.size)
        assertEquals("azan_sib_01", SoundSpec.sibOptions.first().value)
        assertEquals("azan_sib_35", SoundSpec.sibOptions.last().value)
        assertTrue(SoundSpec.bundledOptions.containsAll(SoundSpec.sibOptions))
    }
    @Test fun legacyRandomChoiceMigratesToFirstTrack() {
        assertEquals(SoundSpec(Kind.BUNDLED, "azan_sib_01"), SoundSpec.decode("bundled:azan_sib"))
    }
}
```

- [ ] **Step 4: Extend `BundledSoundTest`**

Add assertions that:

- Every `azan_sib_01.ogg` through `azan_sib_35.ogg` exists.
- Every Sib OGG is offered by `SoundSpec.bundledOptions`.
- No `azan_*.mp3` remains in `res/raw`.
- `SoundResolver` contains direct `R.raw.azan_sib_01` through `R.raw.azan_sib_35` references and no `(1..35).random()` branch.

- [ ] **Step 5: Controller runs the targeted tests and records the expected red result**

Run: `./gradlew :app:testDebugUnitTest --tests "*LocationNamePolicyTest" --tests "*LocationHeaderTest" --tests "*LocationControlsTest" --tests "*SoundSpecTest" --tests "*BundledSoundTest"`

Expected: compilation/test failure because the new policy, views, strings, OGG files, and deterministic Sib API do not exist yet.

---

### Task 2: Harden location naming off the main thread

**Files:**
- Create: `app/src/main/kotlin/com/azangoo/adhan/data/LocationNamePolicy.kt`
- Modify: `app/src/main/kotlin/com/azangoo/adhan/data/LocationController.kt`

**Interfaces:**
- Consumes: `LocationNamePolicy.cityName(...)`.
- Produces: `LocationController.updatePosition(...)` still calls `onResult` on the main thread and preserves the last stored name on failure.

- [ ] **Step 1: Implement the pure policy**

```kotlin
object LocationNamePolicy {
    fun cityName(
        locality: String?,
        subLocality: String?,
        adminArea: String?,
        featureName: String?
    ): String = listOf(locality, subLocality, adminArea, featureName)
        .firstOrNull { !it.isNullOrBlank() }
        ?.trim()
        .orEmpty()
}
```

- [ ] **Step 2: Move geocoding and nearest-city lookup to one executor**

Use a single-thread executor owned by `LocationController`. In `persist()`, resolve names and fallback off-main, then post one main-thread block that writes coordinates, timezone, fix time, city, and country and invokes `onResult`.

- [ ] **Step 3: Use nearest-city fallback for `Source.GPS` and `Source.CACHED`**

If the geocoded name is blank and source is GPS or CACHED, call `CityRepository.get(context).nearest(coordinates).firstOrNull()`. If that is also blank, retain the previous `cityName` and `countryName`.

- [ ] **Step 4: Route address fields through `LocationNamePolicy`**

Replace the inline `listOfNotNull(...).firstOrNull(...)` in `reverseGeocode()` with `LocationNamePolicy.cityName(...)`.

- [ ] **Step 5: Controller runs `LocationNamePolicyTest` and the existing location/core tests**

Expected: all pass; no Android API call occurs on the main thread.

---

### Task 3: Add the prayer-horizon header

**Files:**
- Modify: `app/src/main/res/layout/activity_main.xml`
- Modify: `app/src/main/kotlin/com/azangoo/adhan/ui/MainActivity.kt`

**Interfaces:**
- Consumes: `ScheduleRepository.positionLabel(context)`.
- Produces: visible text `getString(R.string.prayer_horizon, schedule.positionLabel(this))`.

- [ ] **Step 1: Add `text_location` above the clock inside `header_band`**

Use `match_parent` width, `wrap_content` height, `?attr/azToolbarInk`, `@dimen/text_body`, and `android:importantForAccessibility="yes"`.

- [ ] **Step 2: Bind it in `renderHeader()`**

```kotlin
binding.textLocation.text = getString(
    R.string.prayer_horizon,
    schedule.positionLabel(this)
)
```

- [ ] **Step 3: Rely on existing refresh points**

`renderAll(force = true)` already runs in `onResume()` and after a successful location callback; do not add another polling loop.

- [ ] **Step 4: Controller runs `LocationHeaderTest` and `LargeTextLayoutTest`**

Expected: both pass.

---

### Task 4: Show the place beside both automatic-location controls

**Files:**
- Modify: `app/src/main/res/layout/item_setting_switch.xml`
- Modify: `app/src/main/kotlin/com/azangoo/adhan/ui/SettingsActivity.kt`
- Modify: `app/src/main/res/layout/activity_city_picker.xml`
- Modify: `app/src/main/kotlin/com/azangoo/adhan/ui/CityPickerActivity.kt`

**Interfaces:**
- Consumes: `LocationController.hasPermission`, `LocationController.updatePosition`, `ScheduleRepository.positionLabel`.
- Produces: `switchRow(..., value: String? = null, onChange)` and a visible `text_device_location` in the city picker.

- [ ] **Step 1: Extend the settings switch row with an optional value**

Add `setting_value` to `item_setting_switch.xml`, secondary text color, caption size, `visibility="gone"`, and end ellipsis. Extend `switchRow` to bind it only when `value != null`.

- [ ] **Step 2: Make the Settings GPS switch request one fix**

Pass `ScheduleRepository.get(this).positionLabel(this)` as the row value. On enable: set GPS mode, mark onboarding, rearm, request permission if missing, then call `LocationController.updatePosition(force = false)`. On disable: set manual mode, rearm, preserve `cityName`, and repaint. Use `location_finding` while waiting and `location_fix_failed` on null; permission denial uses `location_permission_needed` and restores manual mode.

- [ ] **Step 3: Add the city-picker place label**

Add `text_device_location` below `button_use_device`. On tap: set GPS mode, rearm, request permission/fix, disable duplicate taps while waiting, and update the label from `positionLabel()`. Do not finish immediately; keep the picker open so the detected name is visible. Back returns normally. Manual city selection still finishes as before.

- [ ] **Step 4: Use the same permission array as `MainActivity`**

Request `ACCESS_FINE_LOCATION` and `ACCESS_COARSE_LOCATION`; accept either grant. Do not add background location.

- [ ] **Step 5: Controller runs `LocationControlsTest`, `StringParityTest`, and `LargeTextLayoutTest`**

Expected: all pass.

---

### Task 5: Make every bundled sound deterministic and playable

**Files:**
- Modify: `app/src/main/kotlin/com/azangoo/adhan/data/SoundSpec.kt`
- Modify: `app/src/main/kotlin/com/azangoo/adhan/audio/AdhanPlayer.kt`
- Modify: `app/src/main/kotlin/com/azangoo/adhan/ui/SettingsActivity.kt`

**Interfaces:**
- Produces: `SoundSpec.sibOptions`, `SoundSpec.sibIndex(value): Int?`, and deterministic `SoundResolver.bundledResId`.
- Produces: `AdhanPlayer.preview(spec, seconds, volumeOverride): Boolean`.

- [ ] **Step 1: Replace the random Sib entry with 35 explicit choices**

```kotlin
val sibOptions: List<SoundSpec> =
    (1..35).map { SoundSpec(Kind.BUNDLED, "azan_sib_%02d".format(it)) }

fun sibIndex(value: String): Int? =
    Regex("azan_sib_(\\d{2})").matchEntire(value)
        ?.groupValues?.get(1)?.toIntOrNull()
        ?.takeIf { it in 1..35 }
```

Include `sibOptions` in `bundledOptions`. Keep legacy decode compatibility by mapping `bundled:azan_sib` to `azan_sib_01`.

- [ ] **Step 2: Resolve Sib resources through direct `R.raw` references**

Add a private list of `R.raw.azan_sib_01` … `R.raw.azan_sib_35` in `SoundResolver`; use `sibIndex` to select it. Remove `getIdentifier`, random selection, and the `azan_sib_01` fallback branch.

- [ ] **Step 3: Label Sib choices by stable number**

In `SettingsActivity.soundName`, detect `spec.value.startsWith("azan_sib_")` and return `getString(R.string.sound_azan_sib_number, TimeFormat.number(index, App.locale()))`. Remove the old random-collection label branch.

- [ ] **Step 4: Make preview success visible and volume-aware**

Change `AdhanPlayer.preview` to return `Boolean`, keep using `buildPlayer(spec)`, apply `volumeOverride` when supplied, and return false on any build/prepare/start failure. In Settings, pass `settings.volume`; on false show `sound_play_failed`. The selected recording remains identical between preview and alarm because both use `SoundResolver.bundledResId`.

- [ ] **Step 5: Controller runs `SoundSpecTest` and `BundledSoundTest`**

Expected: all pass after assets exist.

---

### Task 6: Generate and verify the 35 audio-only OGG assets

> **Deviation, applied 2026-11-30.** Shipped as **34** tracks, not 35:
> `audio-sources/sibseiah/azan_sib_05.mp3` is byte-identical (SHA-256) to `azan_sib_04.mp3`, so the
> duplicate was dropped and sources 06..35 became resources 05..34 — a contiguous list keeps
> `sibResources[index - 1]` valid. The `-q:a 4` line below produced 44 978 050 B; it was replaced by
> the house two-pass loudnorm + `-b:a 24k` pipeline (25 392 647 B). See `ASSETS.md` §1.7.

**Files:**
- Create: `app/src/main/res/raw/azan_sib_01.ogg` … `azan_sib_35.ogg`
- Move: `app/src/main/res/raw/azan_sib_01.mp3` … `azan_sib_35.mp3` to a non-packaged local source directory.
- Modify: `.gitignore`

**Interfaces:**
- Consumes: the 35 local Sib MP3 files.
- Produces: 35 OGG files containing exactly one audio stream and no video stream.

- [ ] **Step 1: Convert with FFmpeg 9.0.1**

For each source file run the equivalent of:

```bash
ffmpeg -i INPUT.mp3 -map 0:a:0 -vn -c:a libvorbis -q:a 4 -ar 22050 -ac 1 OUTPUT.ogg
```

- [ ] **Step 2: Move source MP3s out of `res/raw`**

Do not delete them. Keep them in a local ignored source folder so duplicate resource names cannot enter the APK.

- [ ] **Step 3: Verify every output with `ffprobe`**

Assert 35 files, one audio stream, zero video streams, duration 209–358 seconds, and record total byte size.

- [ ] **Step 4: Controller runs the full unit suite and debug build**

Run sequentially:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

Expected: all tests pass and the APK contains all 35 OGG resources.

---

## Verification

- Unit tests cover name priority, stable Sib IDs, legacy migration, resource completeness, bilingual strings, and UI source contracts.
- Controller inspects the final diff, verifies no `azan_*.mp3` remains in `res/raw`, and checks the APK resource inventory.
- Controller runs a release shrink smoke only if it can be done without treating `ExpiredTargetSdkVersion` as a new failure; record the known target-SDK lint separately.
- No device result may be claimed in this session because the user did not name a phone for device testing.

## Rollback

- Revert the Kotlin/XML/string changes to restore the previous UI and random resolver.
- Restore the MP3 source files to `res/raw` and remove the OGG files to restore the previous packaged audio set.
