package com.azangoo.adhan.data.donation

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.azangoo.adhan.R
import com.azangoo.adhan.data.BuildChannel
import com.azangoo.adhan.data.DonationConfig
import com.azangoo.adhan.data.PaymentChannel
import com.azangoo.adhan.util.Connectivity

/**
 * The one seam between a donation tap and whatever actually takes the money.
 *
 * This phase ships [PlaceholderDonationManager] only, so a tap explains that the channel is not
 * connected yet instead of failing silently. Adding a store later means one more implementation
 * and one more branch in [DonationManagerFactory], not a change at the call site.
 */
interface DonationManager {

    val channel: PaymentChannel

    /** True once this channel can actually complete a payment on this build. */
    fun isConfigured(): Boolean

    /**
     * The one support tap. Placeholder: show donate_not_connected. Later: Poolakey / Myket billing.
     * No support page is opened from here any more: [DonationConfig.SUPPORT_URL] is blank, so the
     * direct channel answers with donate_not_connected as well.
     */
    fun donate(activity: Activity)
}

/**
 * The manager for a build whose channel is wired to nothing yet. The tap is not swallowed: it says
 * so, which is the difference between "not ready" and "broken" for the user.
 */
class PlaceholderDonationManager(override val channel: PaymentChannel) : DonationManager {

    // Always false: this manager cannot take money even when a link is filled, so nothing may
    // mistake a tap here for a completed payment. The real manager answers for itself later.
    override fun isConfigured(): Boolean = false

    override fun donate(activity: Activity) {
        Toast.makeText(activity, R.string.donate_not_connected, Toast.LENGTH_SHORT).show()
    }
}

/**
 * The direct channel: when a support URL exists, a tap opens it in whatever browser the phone has.
 *
 * [DonationConfig.SUPPORT_URL] is blank since 2.1.3, so in this build the channel reports
 * `donate_not_connected` and opens nothing; the blank guard below is what makes that true, and it
 * is the branch that actually runs. There is no purchase callback on the way back either way, so
 * this manager never claims a payment happened and never sets the donated flag; [isConfigured] only
 * says the link exists. The offline check stays for the day a link is filled again.
 */
class DirectDonationManager(override val channel: PaymentChannel) : DonationManager {

    override fun isConfigured(): Boolean = DonationConfig.donationsReady()

    override fun donate(activity: Activity) {
        val url = DonationConfig.SUPPORT_URL
        if (url.isBlank()) {
            Toast.makeText(activity, R.string.donate_not_connected, Toast.LENGTH_SHORT).show()
            return
        }
        // Opening a browser onto a dead connection lands on an error page; say it here instead.
        if (!Connectivity.isOnline(activity)) {
            Toast.makeText(activity, R.string.donate_offline, Toast.LENGTH_SHORT).show()
            return
        }
        val opened = runCatching {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.isSuccess
        if (!opened) {
            Toast.makeText(activity, R.string.donate_not_connected, Toast.LENGTH_SHORT).show()
        }
    }
}

/** Picks the manager that matches the channel this build was compiled for. */
object DonationManagerFactory {

    // context is part of the frozen seam: the real managers will need it for billing setup.
    @Suppress("UNUSED_PARAMETER")
    fun create(context: Context): DonationManager {
        // TODO: bazaar -> Poolakey, myket -> Myket billing. Both fall back to the placeholder until
        // TODO: their SDKs and RSA keys exist; direct opens the support link instead.
        return when (BuildChannel.current) {
            PaymentChannel.DIRECT -> DirectDonationManager(BuildChannel.current)
            PaymentChannel.BAZAAR, PaymentChannel.MYKET -> PlaceholderDonationManager(BuildChannel.current)
        }
    }
}
