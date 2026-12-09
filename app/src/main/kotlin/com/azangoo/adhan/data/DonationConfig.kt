package com.azangoo.adhan.data

/**
 * Every value the support/donation surface needs but cannot supply itself yet.
 *
 * Nothing here is read at start-up, so a blank value costs nothing: the UI asks [donationsReady]
 * or [supportContactReady] before it offers the path and shows `donate_not_connected` when the
 * answer is no. An empty field must never crash a screen.
 */
object DonationConfig {

    // Blank since 2.1.3: the external support link was removed and the donate screen now offers two
    // placeholder amounts instead.
    const val SUPPORT_URL: String = ""
    const val SUPPORT_ITAA_ID: String = "@Dev_support"
    const val SUPPORT_BALE_ID: String = "dev_app_support"

    /** True once [SUPPORT_URL] has been filled, i.e. a donate tap can open something. */
    fun donationsReady(): Boolean = SUPPORT_URL.isNotBlank()

    /** True once either support handle has been filled, i.e. a message can be addressed. */
    fun supportContactReady(): Boolean = SUPPORT_ITAA_ID.isNotBlank() || SUPPORT_BALE_ID.isNotBlank()

    fun itaaProfileUrl(): String? = handleUrl(SUPPORT_ITAA_ID, "https://eitaa.com/")

    fun baleProfileUrl(): String? = handleUrl(SUPPORT_BALE_ID, "https://ble.ir/")

    /** Whichever messenger is configured, Eitaa first so the two never race on one tap. */
    fun supportProfileUrl(): String? = itaaProfileUrl() ?: baleProfileUrl()

    /**
     * The leading "@" is a display convention, not part of the URL, so it is stripped rather than
     * percent-encoded; a blank handle means no address at all.
     */
    private fun handleUrl(handle: String, base: String): String? =
        handle.trim().trimStart('@').takeIf { it.isNotEmpty() }?.let { base + it }
}
// TODO (later phase, do not design now): Bazaar/Myket RSA keys are read from local.properties.
