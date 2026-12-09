package com.azangoo.adhan.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The support ask is the one screen that shows the user a request for money, so the rules that
 * decide when it may appear have to be exact: too eager and it nags before the app has earned
 * trust, too shy and it never appears. These tests pin the order of [SupportPromptPolicy.decide].
 */
class SupportPromptPolicyTest {

    private val day = 86_400_000L
    private val now = 1_000L * day // arbitrary epoch, far above the thresholds

    private fun state(
        installAt: Long = now - 20 * day,
        openCount: Int = 20,
        stage1: String = SupportPromptPolicy.STAGE_NONE,
        donated: Boolean = false,
        dismissedForever: Boolean = false,
        snoozedUntil: Long = 0L,
        lastShownAt: Long = 0L
    ) = SupportPromptState(installAt, openCount, stage1, donated, dismissedForever, snoozedUntil, lastShownAt)

    @Test
    fun freshInstall_isHidden() {
        val decision = SupportPromptPolicy.decide(
            state(installAt = now - 2 * day, openCount = 3), now, online = true,
            adhanPlaying = false, debugPreview = false
        )
        assertEquals(SupportPromptDecision.HIDDEN, decision)
    }

    @Test
    fun enoughAgeButTooFewOpens_isHidden() {
        val decision = SupportPromptPolicy.decide(
            state(installAt = now - 30 * day, openCount = SupportPromptPolicy.MIN_OPENS - 1), now,
            online = true, adhanPlaying = false, debugPreview = false
        )
        assertEquals(SupportPromptDecision.HIDDEN, decision)
    }

    @Test
    fun eligibleInstall_showsStageOne() {
        val decision = SupportPromptPolicy.decide(
            state(installAt = now - 14 * day, openCount = 8), now,
            online = true, adhanPlaying = false, debugPreview = false
        )
        assertEquals(SupportPromptDecision.SHOW_STAGE1, decision)
    }

    @Test
    fun offlineOrAdhanPlaying_isHidden() {
        val eligible = state()
        assertEquals(
            SupportPromptDecision.HIDDEN,
            SupportPromptPolicy.decide(eligible, now, online = false, adhanPlaying = false, debugPreview = false)
        )
        assertEquals(
            SupportPromptDecision.HIDDEN,
            SupportPromptPolicy.decide(eligible, now, online = true, adhanPlaying = true, debugPreview = false)
        )
    }

    @Test
    fun satisfied_showsStageTwo_regardlessOfAge() {
        val decision = SupportPromptPolicy.decide(
            state(installAt = now - 1 * day, openCount = 0, stage1 = SupportPromptPolicy.STAGE_SATISFIED), now,
            online = true, adhanPlaying = false, debugPreview = false
        )
        assertEquals(SupportPromptDecision.SHOW_STAGE2, decision)
    }

    @Test
    fun issueAnswer_isHidden() {
        val decision = SupportPromptPolicy.decide(
            state(stage1 = SupportPromptPolicy.STAGE_ISSUE), now,
            online = true, adhanPlaying = false, debugPreview = false
        )
        assertEquals(SupportPromptDecision.HIDDEN, decision)
    }

    @Test
    fun donatedOrDismissedForever_isHidden() {
        assertEquals(
            SupportPromptDecision.HIDDEN,
            SupportPromptPolicy.decide(state(donated = true), now, true, false, false)
        )
        assertEquals(
            SupportPromptDecision.HIDDEN,
            SupportPromptPolicy.decide(state(dismissedForever = true), now, true, false, false)
        )
    }

    @Test
    fun snoozedUntilFuture_isHidden_untilItPasses() {
        assertEquals(
            SupportPromptDecision.HIDDEN,
            SupportPromptPolicy.decide(state(snoozedUntil = now + day), now, true, false, false)
        )
        assertEquals(
            SupportPromptDecision.SHOW_STAGE1,
            SupportPromptPolicy.decide(state(snoozedUntil = now - day), now, true, false, false)
        )
    }

    @Test
    fun debugPreview_showsStageOne_evenWhenIneligible() {
        val decision = SupportPromptPolicy.decide(
            state(installAt = 0L, openCount = 0), now, online = false, adhanPlaying = true, debugPreview = true
        )
        assertEquals(SupportPromptDecision.SHOW_STAGE1, decision)
    }

    @Test
    fun debugPreview_respectsSatisfiedStage() {
        val decision = SupportPromptPolicy.decide(
            state(stage1 = SupportPromptPolicy.STAGE_SATISFIED), now,
            online = false, adhanPlaying = true, debugPreview = true
        )
        assertEquals(SupportPromptDecision.SHOW_STAGE2, decision)
    }

    @Test
    fun featureFlag_hidesInReleaseButStaysVisibleInDebug() {
        // The current constant is true; the function is what the screens call, so assert its shape.
        assertEquals(true, FeatureFlags.supportVisible(true))
        assertEquals(FeatureFlags.SUPPORT_SECTION_ENABLED, FeatureFlags.supportVisible(false))
    }
}
