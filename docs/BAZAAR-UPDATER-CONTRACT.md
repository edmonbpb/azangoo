# BazaarUpdater integration — frozen contract

Source: https://developers.cafebazaar.ir/fa/guidelines/feature/bazaarupdater-sdk
Artifact verified on JitPack: `com.github.cafebazaar:bazaarUpdater:1.2.0` (aar, minSdk 19, no proguard rules shipped,
only `<queries><package android:name="com.farsitel.bazaar"/></queries>` in its manifest).

Verified public API of 1.2.0 (javap on classes.jar — trust this over the doc snippets):

```kotlin
object BazaarUpdater {
    fun getNewVersionState(context: Context, callback: OnNewVersionStateResult)
    fun updateApplication(context: Context)
    fun installDownloadedUpdate(context: Context)
    fun installDownloadedUpdate(context: Context, callback: OnInstallDownloadedUpdateResult)
}
enum class NewVersionState { UNKNOWN, NO_NEW_VERSION, NEW_VERSION_AVAILABLE, NEW_VERSION_DOWNLOADED }
abstract class NewVersionStateResult { val state: NewVersionState; val error: Throwable? }
abstract class InstallDownloadedUpdateResult { val isSuccess: Boolean; val error: Throwable? }
```

The doc's `doOnSuccess` / `doOnError` do NOT exist in 1.2.0. Use `isSuccess` / `error`.

`OnNewVersionStateResult` and `OnInstallDownloadedUpdateResult` are plain interfaces: pass an explicit
`object : ... { override fun onResult(...) }`, never a trailing lambda (SAM conversion is not guaranteed).

## Frozen Kotlin API (agent A2 owns the file; A3 codes against it)

File: `app/src/main/kotlin/com/azangoo/adhan/data/updater/AppUpdateChecker.kt`

```kotlin
package com.azangoo.adhan.data.updater

enum class AppUpdate { NONE, AVAILABLE, DOWNLOADED, UNAVAILABLE }

object AppUpdateChecker {
    /** True only when the Bazaar app is installed; the SDK cannot work without it. */
    fun isSupported(context: Context): Boolean

    /** Calls back on the main thread exactly once. */
    fun check(context: Context, onResult: (AppUpdate) -> Unit)

    /** Starts download+install; false when the call itself could not be made. */
    fun startUpdate(context: Context): Boolean

    /** Continues an already-downloaded install; calls back on the main thread. */
    fun installDownloaded(context: Context, onResult: (Boolean) -> Unit)
}
```

Rules for A2:
- Package name of Bazaar: `com.farsitel.bazaar`.
- Every SDK call inside `runCatching`; nothing may throw or crash the app.
- On an SDK error, `UNKNOWN`, or Bazaar missing → `UNAVAILABLE`.
- Post results with `Handler(Looper.getMainLooper())` so callers never need `runOnUiThread`.
- No Android framework types beyond `Context`, `PackageManager`, `Handler`, `Looper`.

## UI wiring (agent A3)

Settings screen, new section placed immediately before the About section, drawn only when
`AppUpdateChecker.isSupported(activity)`.

Row `update_row` → `AppUpdateChecker.check`, then:
- `NONE` → toast `update_none`
- `UNAVAILABLE` → toast `update_unavailable`
- `AVAILABLE` → dialog title `update_available_title`, message `update_available_body`,
  positive `update_now` → `startUpdate`, negative `cancel`; a false return toasts `update_failed`
- `DOWNLOADED` → dialog title `update_downloaded_title`, message `update_downloaded_body`,
  positive `update_install` → `installDownloaded`; a false callback toasts `update_failed`, negative `cancel`

Guard dialogs with `activity.isFinishing || activity.isDestroyed`, keep one in-flight check at a time,
use `androidx.appcompat.app.AlertDialog.Builder(activity)` like the rest of that file.

New string keys, identical names in `values/strings.xml` and `values-fa/strings.xml`, same order:

`section_update`, `update_row`, `update_none`, `update_unavailable`,
`update_available_title`, `update_available_body`,
`update_downloaded_title`, `update_downloaded_body`,
`update_now`, `update_install`, `update_failed`

## Build plumbing (agent A1)

- `settings.gradle.kts`: add `maven { url = uri("https://jitpack.io"); content { includeGroup("com.github.cafebazaar") } }`
  inside `dependencyResolutionManagement.repositories` (the project uses FAIL_ON_PROJECT_REPOS).
- `app/build.gradle.kts`: `implementation("com.github.cafebazaar:bazaarUpdater:1.2.0")`.
- `app/proguard-rules.pro`: `-keep class com.farsitel.bazaar.updater.** { *; }`.

## Out of scope this round

Auto-update (`BazaarAutoUpdater`), any manifest permission, any change to `BuildChannel` or the donation code,
automatic checks on app start, flavors.
