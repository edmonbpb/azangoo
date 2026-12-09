package com.azangoo.adhan.data

/**
 * Where a donation is bought. The label is the stable token that reaches a support report, so it
 * stays English and independent of the UI language.
 */
enum class PaymentChannel(val label: String) {
    BAZAAR("bazaar"),
    MYKET("myket"),
    DIRECT("direct")
}

/** The one channel this build was compiled for. */
object BuildChannel {

    /** Single fixed channel for now; when flavors arrive, map BuildConfig.FLAVOR here. */
    val current: PaymentChannel = PaymentChannel.DIRECT
}
