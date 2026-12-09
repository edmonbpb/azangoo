package com.azangoo.adhan.ui

import android.os.Bundle
import android.view.View
import com.azangoo.adhan.R
import com.azangoo.adhan.databinding.ActivityDonateBinding
import com.azangoo.adhan.util.Connectivity

/**
 * The support screen: two voluntary amount buttons plus a line that explains what to do when a
 * donation is not possible.
 *
 * The two amount buttons are UI-only placeholders: nothing behind them takes a payment yet, so a
 * tap only explains that in the status line. No price list is sent anywhere and no success is
 * claimed here; a real channel replaces these listeners when one exists.
 */
class DonateActivity : LocalizedActivity() {

    private lateinit var binding: ActivityDonateBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDonateBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.buttonBack.setOnClickListener { finish() }

        val amountHint = View.OnClickListener { showStatus(R.string.donate_amount_hint) }
        binding.buttonAmount50.setOnClickListener(amountHint)
        binding.buttonAmount100.setOnClickListener(amountHint)

        // Read once, on entry: a connection that comes back while the screen is open is not worth a
        // second probe here, and the tap itself is the moment that can honestly fail.
        if (!Connectivity.isOnline(this)) {
            showStatus(R.string.donate_offline)
        }
        // TODO(later phase): re-check Connectivity when a purchase starts, and refresh the status
        // after a real purchase callback lands so donate_thanks replaces the waiting message.
    }

    /**
     * The thanks path. Called by the real purchase callback once a store SDK reports success; until
     * then nothing calls it, which is why the message is a status line and not a new screen.
     */
    fun showThanks() {
        showStatus(R.string.donate_thanks)
    }

    private fun showStatus(textRes: Int) {
        binding.textStatus.setText(textRes)
        binding.textStatus.visibility = View.VISIBLE
    }
}
