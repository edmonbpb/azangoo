package com.azangoo.adhan.ui

import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import com.azangoo.adhan.BuildConfig
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.alarm.AdhanService
import com.azangoo.adhan.data.FeatureFlags
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.data.SupportPromptDecision
import com.azangoo.adhan.data.SupportPromptPolicy
import com.azangoo.adhan.data.SupportPromptState
import com.azangoo.adhan.util.Connectivity

/**
 * Drives the two-step support card on the times tab: asks whether the app is working, then only
 * after a yes asks for money.
 *
 * The controller owns no layout of its own; [host] is the `<include>` root from activity_main and
 * everything below is found inside it. All listeners are attached once in the constructor, because
 * [refresh] runs on every resume and on every return to the times tab - re-attaching there would
 * stack a new closure on each pass and fire a handler several times per tap.
 *
 * Nothing here decides *whether* to ask: that order lives in [SupportPromptPolicy]. This class only
 * turns the answer into visibility and records the user's choice.
 */
class SupportPromptController(
    private val activity: AppCompatActivity,
    private val host: ViewGroup
) {

    private val settings = SettingsStore.get(activity)

    private val stage1 = host.findViewById<View>(R.id.support_stage1)
    private val stage2 = host.findViewById<View>(R.id.support_stage2)
    private val buttonYes = host.findViewById<Button>(R.id.button_support_yes)
    private val buttonNo = host.findViewById<Button>(R.id.button_support_no)
    private val buttonDonate = host.findViewById<Button>(R.id.button_support_donate)
    private val buttonLater = host.findViewById<Button>(R.id.button_support_later)
    private val buttonNever = host.findViewById<Button>(R.id.button_support_never)

    init {
        buttonYes.setOnClickListener {
            settings.supportStage1 = SupportPromptPolicy.STAGE_SATISFIED
            refresh()
        }
        buttonNo.setOnClickListener {
            // Stage one is recorded as a problem before the report screen opens, and the same write
            // also silences the card, so returning from the report does not ask again.
            settings.supportStage1 = SupportPromptPolicy.STAGE_ISSUE
            settings.supportSnoozedUntil = System.currentTimeMillis() + SNOOZE_MILLIS
            refresh()
            activity.startActivity(Intents.report(activity))
        }
        buttonDonate.setOnClickListener {
            // "Donated" is deliberately not set here: only a real purchase may silence the prompt,
            // and the donation screen is a placeholder in this phase.
            activity.startActivity(Intents.donate(activity))
        }
        buttonLater.setOnClickListener {
            settings.supportSnoozedUntil = System.currentTimeMillis() + SNOOZE_MILLIS
            refresh()
        }
        buttonNever.setOnClickListener {
            settings.supportDismissedForever = true
            refresh()
        }
    }

    /** Re-reads the stored answers and shows the stage the policy allows, or hides the card. */
    fun refresh() {
        if (!FeatureFlags.supportVisible(BuildConfig.DEBUG)) {
            host.visibility = View.GONE
            return
        }
        val now = System.currentTimeMillis()
        val state = SupportPromptState(
            installAt = settings.supportInstallAt,
            openCount = settings.supportOpenCount,
            stage1 = settings.supportStage1,
            donated = settings.supportDonated,
            dismissedForever = settings.supportDismissedForever,
            snoozedUntil = settings.supportSnoozedUntil,
            lastShownAt = settings.supportLastShownAt
        )
        val debugPreview = BuildConfig.DEBUG && settings.supportDebugPreview
        val decision = SupportPromptPolicy.decide(
            state = state,
            now = now,
            online = Connectivity.isOnline(activity),
            adhanPlaying = AdhanService.Playing.active,
            debugPreview = debugPreview
        )
        when (decision) {
            SupportPromptDecision.HIDDEN -> host.visibility = View.GONE
            SupportPromptDecision.SHOW_STAGE1 -> show(now, stageTwo = false)
            SupportPromptDecision.SHOW_STAGE2 -> show(now, stageTwo = true)
        }
    }

    /** Puts one stage on screen and stamps the moment; the other stage is hidden, never both. */
    private fun show(now: Long, stageTwo: Boolean) {
        stage1.visibility = if (stageTwo) View.GONE else View.VISIBLE
        stage2.visibility = if (stageTwo) View.VISIBLE else View.GONE
        host.visibility = View.VISIBLE
        settings.supportLastShownAt = now
    }

    private companion object {
        /** One snooze step, taken from the policy so the two cannot drift apart. */
        const val SNOOZE_MILLIS = SupportPromptPolicy.SNOOZE_DAYS * 86_400_000L
    }
}
