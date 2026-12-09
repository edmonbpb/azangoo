package com.azangoo.adhan.ui

import android.os.Bundle
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.databinding.ActivityDocumentBinding

/**
 * One Activity for the two long-text screens: the privacy policy and the sources and licences.
 *
 * The text lives in `assets/` rather than in `strings.xml` for three reasons: a policy is a wall of
 * paragraphs, not a label; the translation is a document that a non-developer can edit; and placing
 * it in assets keeps it out of the resource table the rest of the UI is checked against.
 *
 * Nothing here is allowed to fail loudly. A missing or unreadable asset shows one honest sentence
 * ([R.string.document_load_failed]) instead of finishing the Activity, because a policy screen that
 * closes itself looks like a crash.
 */
class DocumentActivity : LocalizedActivity() {

    private lateinit var binding: ActivityDocumentBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDocumentBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.buttonBack.setOnClickListener { finish() }

        val document = Document.of(intent.getStringExtra(Intents.EXTRA_DOCUMENT))
        binding.toolbarTitle.setText(document.titleRes)

        // The chosen family rides a theme style, which a plain TextView would already inherit; the
        // explicit set is what keeps the body identical to the rest of the app when a skin theme
        // overrides the text appearance.
        Fonts.typeface(this, SettingsStore.get(this).fontFamily)?.let {
            binding.textBody.typeface = it
        }

        binding.textBody.text = load(document)
    }

    /**
     * The asset text, or the fallback sentence. The reader is closed by `use`, and the whole read is
     * inside `runCatching` so a missing or truncated asset becomes one sentence instead of a crash.
     */
    private fun load(document: Document): String =
        runCatching {
            assets.open(document.assetPath(language())).bufferedReader().use { it.readText() }
        }.getOrElse { getString(R.string.document_load_failed) }

    /**
     * The app's own language, not the device's: [LocalizedActivity] has already folded the manual
     * choice into the configuration, so reading it here gives the language the user is looking at.
     */
    private fun language(): String =
        if (resources.configuration.locales[0].language == "fa") "fa" else "en"

    /** The two documents, each owning its title and the folder its two translations sit in. */
    private enum class Document(val kind: String, val titleRes: Int) {

        PRIVACY(Intents.DOCUMENT_PRIVACY, R.string.privacy_title),
        LICENSES(Intents.DOCUMENT_LICENSES, R.string.licenses_title);

        fun assetPath(language: String): String = "$kind/${kind}_$language.txt"

        companion object {
            /** Unknown or absent extra lands on the privacy policy: the safer of the two to show. */
            fun of(kind: String?): Document =
                values().firstOrNull { it.kind == kind } ?: PRIVACY
        }
    }
}
