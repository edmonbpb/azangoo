# Support & Donation — shared implementation contract

Phase: UI + local logic only. No real links, no market keys, no ad/analytics SDK.
Everything that is empty must be filled by the owner later; every such value carries `TODO`.

## Hard rules for this phase

- UI is XML + ViewBinding, not Compose. Themes come from `?attr/az*` attributes, never hard-coded colours.
- Every user-visible string lives in `res/values/strings.xml` AND `res/values-fa/strings.xml`
  (the `StringParityTest` fails otherwise). The controller already added all needed keys — use them.
- A missing link/key must never crash. The placeholder shows `donate_not_connected`.
- No feature flag defaults to hiding anything in debug. Debug always keeps the section visible.
- Do NOT run Gradle, do not build, do not touch a device. The controller owns build and device runs.
- Files not listed for your task are owned by someone else. Do not edit them.

## Package / file map (disjoint ownership)

| Area | Files | Owner |
|---|---|---|
| Config, flags, channel, policy, donation domain, store fields, App open-count, connectivity, manifest | see Task 1 | A1 |
| Donation screen (Activity, layouts, drawables), `Intents.donate` | see Task 2 | A2 |
| Settings rows + report text | see Task 3 | A3 |
| Main screen host + support card | see Task 4 | A4 |
| Strings (both locales) | `res/values/strings.xml`, `res/values-fa/strings.xml` | controller (done) |

## Frozen API (must match exactly)

### `data/DonationConfig.kt` (A1)
```kotlin
object DonationConfig {
    const val SUPPORT_URL: String = ""      // TODO: fill before release
    const val SUPPORT_ITAA_ID: String = ""   // TODO: fill before release, e.g. "@azangoo"
    const val SUPPORT_BALE_ID: String = ""   // TODO: fill before release, e.g. "@azangoo"
    val DONATION_SKUS: List<String> = listOf("donate_50k", "donate_100k", "donate_250k", "donate_500k")
    fun donationsReady(): Boolean = SUPPORT_URL.isNotBlank()
    fun supportContactReady(): Boolean = SUPPORT_ITAA_ID.isNotBlank() || SUPPORT_BALE_ID.isNotBlank()
}
// TODO (later phase, do not design now): Bazaar/Myket RSA keys are read from local.properties.
```

### `data/FeatureFlags.kt` (A1)
```kotlin
object FeatureFlags {
    /** Release heart-switch: set false to hide the whole support/donation surface from release. */
    const val SUPPORT_SECTION_ENABLED: Boolean = true

    /** Debug always shows the section so an unfinished part is testable. */
    fun supportVisible(isDebugBuild: Boolean): Boolean = isDebugBuild || SUPPORT_SECTION_ENABLED
}
```

### `data/PaymentChannel.kt` (A1)
```kotlin
enum class PaymentChannel(val label: String) { BAZAAR("bazaar"), MYKET("myket"), DIRECT("direct") }

object BuildChannel {
    /** Single fixed channel for now; when flavors arrive, map BuildConfig.FLAVOR here. */
    val current: PaymentChannel = PaymentChannel.DIRECT
}
```

### `data/donation/DonationSku.kt` (A1)
```kotlin
data class DonationSku(
    val id: String,          // "donate_100k"
    val priceToman: Int,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val featured: Boolean
)

object DonationCatalog {
    /** Built from DonationConfig.DONATION_SKUS; order and ids must stay identical. */
    val tiers: List<DonationSku> // 4 entries, 100k is featured
}
```

### `data/donation/DonationManager.kt` (A1)
```kotlin
interface DonationManager {
    val channel: PaymentChannel
    fun isConfigured(): Boolean
    /** Placeholder: show donate_not_connected. Later: Poolakey / Myket / open SUPPORT_URL. */
    fun donate(activity: Activity, sku: DonationSku)
}

object DonationManagerFactory {
    fun create(context: Context): DonationManager
}
```
`PlaceholderDonationManager` in the same package: `isConfigured()` = false, `donate()` = Toast `R.string.donate_not_connected`.
Factory returns `PlaceholderDonationManager(PaymentChannel?)` now, with a TODO comment naming where Poolakey/Myket code goes.

### `data/SupportPromptPolicy.kt` (A1) — pure, no Android imports except none
```kotlin
data class SupportPromptState(
    val installAt: Long,
    val openCount: Int,
    val stage1: String,        // "none" | "satisfied" | "issue"
    val donated: Boolean,
    val dismissedForever: Boolean,
    val snoozedUntil: Long,
    val lastShownAt: Long
)

enum class SupportPromptDecision { HIDDEN, SHOW_STAGE1, SHOW_STAGE2 }

object SupportPromptPolicy {
    const val MIN_DAYS = 14
    const val MIN_OPENS = 8
    const val SNOOZE_DAYS = 60
    const val STAGE_NONE = "none"
    const val STAGE_SATISFIED = "satisfied"
    const val STAGE_ISSUE = "issue"

    fun decide(state: SupportPromptState, now: Long, online: Boolean, adhanPlaying: Boolean,
               debugPreview: Boolean): SupportPromptDecision
}
```
Decision order: `debugPreview` → stage by `stage1` (satisfied→STAGE2 else STAGE1); then `!online || adhanPlaying` → HIDDEN;
`dismissedForever || donated` → HIDDEN; `now < snoozedUntil` → HIDDEN; `stage1==issue` → HIDDEN;
`stage1==satisfied` → SHOW_STAGE2; else full eligibility (`days>=14 && openCount>=8 && installAt>0`) → SHOW_STAGE1 else HIDDEN.
`days` = `(now - installAt) / 86_400_000L`.

### `SettingsStore` additions (A1, keep style of the file)
```kotlin
var supportInstallAt: Long          // 0 until first launch stamps PackageManager.firstInstallTime
var supportOpenCount: Int           // incremented once per process start in App.onCreate
var supportStage1: String           // SupportPromptPolicy.STAGE_*
var supportDonated: Boolean
var supportDismissedForever: Boolean
var supportSnoozedUntil: Long
var supportLastShownAt: Long
var supportDebugPreview: Boolean    // debug-only preview toggle, default false
```
Keys prefixed `support_`. Do not reorder existing members.

### `App.kt` (A1)
In `onCreate`, after `SettingsStore.get(this)`: if `supportInstallAt == 0L` set it from
`packageManager.getPackageInfo(packageName,0).firstInstallTime` (fallback `System.currentTimeMillis()`),
then `supportOpenCount += 1`. Wrap in `runCatching`.

### `util/Connectivity.kt` (A1)
```kotlin
object Connectivity { fun isOnline(context: Context): Boolean }
```
Uses `ConnectivityManager.activeNetwork` + `NetworkCapabilities.hasCapability(NET_CAPABILITY_INTERNET)`.
Never throws; false on failure. Add `<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE"/>`
to the manifest, and declare `<activity android:name=".ui.DonateActivity" ... exported="false"
android:label="@string/donate_title" android:parentActivityName=".ui.MainActivity"/>` with the same
`configChanges` string the other screens use.

### `Intents.donate` (A2, in `Intents.kt`)
```kotlin
fun donate(context: Context): Intent = Intent(context, DonateActivity::class.java)
```

### `ui/DonateActivity.kt` (A2)
`class DonateActivity : LocalizedActivity()`. Inflates `activity_donate.xml`, back button finishes.
Renders 4 tier cards by inflating `item_donation_card.xml` per `DonationCatalog.tiers` into a container.
Featured card shows a "پیشنهادی" badge (`donate_featured`). Tapping a card calls
`DonationManagerFactory.create(this).donate(this, sku)`.
Top shows `donate_intro`, bottom shows `donate_bottom_note` (all from strings).
When `!Connectivity.isOnline(this)` show `donate_offline` in a status TextView; when
`DonationConfig.donationsReady()` is true and a donate succeeds later, the thanks path shows
`donate_thanks`. For now expose a public `showThanks()` that sets the status text; no real purchase.

### `ui/SupportPromptController.kt` (A4)
```kotlin
class SupportPromptController(private val activity: AppCompatActivity, private val host: ViewGroup) {
    fun refresh()   // reads SettingsStore + policy, inflates include_support_prompt or hides host
}
```
Stage 1 buttons: yes → `supportStage1 = STAGE_SATISFIED; supportLastShownAt = now; refresh()`;
no → `supportStage1 = STAGE_ISSUE; supportSnoozedUntil = now + 60d; activity.startActivity(Intents.report(activity))`.
Stage 2: "حمایت می‌کنم" → `activity.startActivity(Intents.donate(activity))`;
"فعلاً نه" → `supportSnoozedUntil = now + 60d; refresh()`; "دیگر نشان نده" → `supportDismissedForever = true; refresh()`.
On showing, set `supportLastShownAt = now`.

### `ui/SupportReport.kt` (A3)
```kotlin
object SupportReport {
    /** Pure, testable. Labels are English constants, NOT resources (technical block for support). */
    fun format(device: String, androidVersion: String, appVersion: String, channel: String,
               permissions: List<Pair<String, Boolean>>): String
    fun build(context: Context): String   // real probe; permission rows from Diagnostics-style checks
}
```
`build` must include: phone model, Android version, app version, channel label,
and adhan-relevant permission states (notification, exact alarm, battery, fullscreen, overlay).

### Settings rows (A3, in `SettingsPanelController.build()`)
New section `section_support`, inserted before `section_about`:
- `valueRow(donate_row)` → `Intents.donate(activity)`.
- `valueRow(report_row)` → build `SupportReport.build(activity)`, put on clipboard
  (`ClipboardManager`), Toast `support_report_copied`. If `DonationConfig.supportContactReady()`
  later, open the Eitaa/Bale link instead — TODO comment only.
- Debug only (`if (BuildConfig.DEBUG)`): `switchRow(debug_support_preview_row, settings.supportDebugPreview) { settings.supportDebugPreview = it }`
  plus `textRow(debug_support_preview_hint)`.
All three rows must also be gated by `FeatureFlags.supportVisible(BuildConfig.DEBUG)`.

### Main screen (A4)
- In `activity_main.xml`, append before the closing `</LinearLayout></ScrollView>` of the times tab
  (the inner content LinearLayout that starts around line 775 and the ScrollView closing at ~969):
  `<include android:id="@+id/support_prompt_host" layout="@layout/include_support_prompt" .../>`.
- In `MainActivity`: create `SupportPromptController(this, binding.supportPromptHost)` after
  `setContentView`; call `refresh()` in `onResume()` and when the Times tab is selected.
- `include_support_prompt.xml`: root `LinearLayout` id-less, `visibility="gone"`, themed card
  (`?attr/azCard`, `@dimen/card_padding`, `?attr/azCardElevation`), containing two stacked groups:
  stage1 (question + two buttons) and stage2 (title + body + three buttons). Controller toggles them.

## Build impact (owner note)
No product flavors this phase — one fixed channel. When flavors arrive, `assembleDebug` becomes
`assembleBazaarDebug` etc.; that change is deferred by the owner's decision.

---

## Amendment — 2026-12-09: the four in-app amount tiers were removed

The owner decided that the support page kept inside the app should no longer offer four fixed
amounts (50k / 100k / 250k / 500k toman). The support page it opens already presents its own
payment options, so a price list in the app was a second, drifting copy of the same thing.

Superseded by this amendment (everything else in the frozen API above still holds):

- `DonationConfig.DONATION_SKUS` — removed.
- `data/donation/DonationSku.kt` (the whole file, `DonationSku` + `DonationCatalog`) — removed.
- `DonationManager.donate(activity, sku)` → `donate(activity)` in the interface and both
  implementations. The call site passes no amount.
- `DonateActivity.renderTiers()` and `res/layout/item_donation_card.xml` — removed;
  `activity_donate.xml` now has a single `button_support` that opens the channel's own page.
- The nine strings `donate_featured` and `donate_{50,100,250,500}k_{title,subtitle}` — removed
  from both `values/strings.xml` and `values-fa/strings.xml`.

Unchanged and still required: `DonationConfig.SUPPORT_URL` and the two support handles,
`DonationManagerFactory`, `PaymentChannel`, and the "later: Poolakey / Myket" seam. On the
direct channel the single button opens `SUPPORT_URL`; on a store channel it still shows
`donate_not_connected` until a real billing SDK replaces the placeholder.

## Amendment — 2026-12-09 (later): the support link moved to Donito

The owner replaced the Hamibash link. The single support button now opens
`https://donito.me/azangoo_support`, and the old `hamibash.com/donate_azangoo` link is gone.
The constant was renamed `HAMIBASH_URL` → `SUPPORT_URL` so the name no longer hard-codes a
provider; the value is the Donito page. Nothing else in the seam changed.
