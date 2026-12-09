# Shared contract — Bazaar release build-out (2026-12-09)

Source of truth for the order of work: `docs/PLAN-2026-12-09-bazaar-release.md` §9.
This file only fixes ownership, exact names and the no-touch list so parallel work cannot collide.

## Non-negotiables

- App name has exactly two forms: `azangoo` (Latin, lowercase) and «اذان‌گو» (Persian, ZWNJ). Nothing else, anywhere user-visible.
- No key/token/secret from Bazaar, no keystore password, ever in a file, commit, doc or log.
- Do NOT run Gradle, do NOT build, do NOT touch a device. The controller owns all builds and device runs, one at a time.
- Every user-visible string goes in BOTH `res/values/strings.xml` and `res/values-fa/strings.xml`, or `StringParityTest` fails. Keys are added/removed in both files in the same change.
- Do not edit files outside your assigned set.

## Ownership (disjoint)

### Controller (me) — strings + docs + build config
- `app/src/main/res/values/strings.xml`, `app/src/main/res/values-fa/strings.xml` (ALL edits, single writer)
- `app/build.gradle.kts` (signing guard, §6)
- `docs/PRIVACY-POLICY.md`, `docs/SUPPORT-DONATE-CONTRACT.md` (dated amendment), `README.md` network line
- `docs/STORE-LISTING-2026-12-09.md` (new)
- §1a app_name, §1b 13 strings

### Agent A — privacy + licenses screens (§2, §3)
Files it owns (creates/edits these and only these):
- NEW `app/src/main/kotlin/com/azangoo/adhan/ui/DocumentActivity.kt`
- NEW `app/src/main/res/layout/activity_document.xml`
- EDIT `app/src/main/kotlin/com/azangoo/adhan/ui/AboutActivity.kt` (two new rows)
- EDIT `app/src/main/res/layout/activity_about.xml` (only if a row needs it; rows are added in code, so likely no edit)
- EDIT `app/src/main/kotlin/com/azangoo/adhan/Intents.kt` (add `privacy()` and `licenses()` builders + a document extra)
- EDIT `app/src/main/AndroidManifest.xml` (register `DocumentActivity`, `android:exported="false"`)
- NEW `app/src/main/assets/privacy/privacy_en.txt`, `privacy_fa.txt`
- NEW `app/src/main/assets/licenses/licenses_en.txt`, `licenses_fa.txt`
- NEW `app/src/main/assets/licenses/OFL-Vazirmatn.txt` … `OFL-shabnam.txt` (copy from `docs/fonts-src/`)

It must NOT edit `strings.xml`. It references these NEW keys (controller adds them):
`about_privacy_row`, `about_licenses_row`, `privacy_title`, `licenses_title`, `document_load_failed`.

DocumentActivity contract:
- One Activity serves both documents. `Intent` carries `Intents.EXTRA_DOCUMENT` = `"privacy"` or `"licenses"`.
- On create: toolbar title = `privacy_title` or `licenses_title`; body = asset `privacy/privacy_<en|fa>.txt` or `licenses/licenses_<en|fa>.txt` (`fa` when current locale language is `fa`, else `en`), read via `assets.open(...).bufferedReader().readText()`.
- Render as plain text in a `ScrollView` + `TextView`, app typeface, `?android:attr/textColorPrimary`, `@dimen/text_body`, `android:lineSpacingMultiplier="1.15"`, padding `@dimen/screen_margin`.
- Missing asset: show `document_load_failed` instead of crashing.
- Follow the existing screen pattern in `activity_about.xml` (toolbar band, `button_back`, `toolbar_title`).

### Agent B — remove the four in-app amount tiers (§4)
Files it owns (edits/deletes these and only these):
- EDIT `app/src/main/kotlin/com/azangoo/adhan/data/DonationConfig.kt` (remove `DONATION_SKUS`)
- DELETE `app/src/main/kotlin/com/azangoo/adhan/data/donation/DonationSku.kt`
- EDIT `app/src/main/kotlin/com/azangoo/adhan/data/donation/DonationManager.kt` (`donate(activity)`, drop the `sku` parameter in the interface and both impls)
- EDIT `app/src/main/kotlin/com/azangoo/adhan/ui/DonateActivity.kt` (remove `renderTiers()`, imports, and `ItemDonationCardBinding`; a single support button fires `DonationManagerFactory.create(this).donate(this)`)
- EDIT `app/src/main/res/layout/activity_donate.xml` (remove `tier_container`; add one full-width button)
- DELETE `app/src/main/res/layout/item_donation_card.xml`

It must NOT edit `strings.xml`. Controller removes the 9 keys: `donate_featured`, `donate_50k_title`, `donate_50k_subtitle`, `donate_100k_title`, `donate_100k_subtitle`, `donate_250k_title`, `donate_250k_subtitle`, `donate_500k_title`, `donate_500k_subtitle`.

The single support button text uses existing `donate_title` (or `donate_row`). Keep `donate_intro`, `donate_bottom_note`, `donate_offline`, `donate_thanks`, `donate_not_connected`. Keep `DonationManagerFactory` and `PaymentChannel` and the "later: Poolakey/Myket" comments. `DirectDonationManager` opens `SUPPORT_URL`; `PlaceholderDonationManager` still shows `donate_not_connected`.

Acceptance: `grep -rn "donate_50k\|donate_100k\|donate_250k\|donate_500k\|DonationCatalog\|DONATION_SKUS\|DonationSku" app/src` returns nothing after both agent + controller.
