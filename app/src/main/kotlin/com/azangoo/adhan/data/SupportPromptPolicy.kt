package com.azangoo.adhan.data

/**
 * Everything the support prompt is allowed to know, lifted out of [SettingsStore] so the decision
 * below can be tested with plain values and no Android runtime.
 */
data class SupportPromptState(
    val installAt: Long,
    val openCount: Int,
    val stage1: String,        // "none" | "satisfied" | "issue"
    val donated: Boolean,
    val dismissedForever: Boolean,
    val snoozedUntil: Long,
    val lastShownAt: Long
)

/** What the main screen should draw this time. */
enum class SupportPromptDecision { HIDDEN, SHOW_STAGE1, SHOW_STAGE2 }

/**
 * Decides whether the support card is allowed on screen, in one fixed order so the answer is the
 * same on every launch.
 *
 * The order matters more than any single rule: an in-app debug preview overrides everything, so an
 * unfinished card stays reviewable on a device; a dead connection or a ringing adhan outranks every
 * preference, because nothing may cover the call to prayer; an explicit "donated" or "never show"
 * outranks the snooze, which outranks the staged answer, which finally outranks plain eligibility
 * (two weeks and eight opens of real use before the app asks for money).
 */
object SupportPromptPolicy {
    const val MIN_DAYS = 14
    const val MIN_OPENS = 8
    const val SNOOZE_DAYS = 60
    const val STAGE_NONE = "none"
    const val STAGE_SATISFIED = "satisfied"
    const val STAGE_ISSUE = "issue"

    /** One day in epoch millis; the age of the install is measured in whole days of this length. */
    private const val DAY_MILLIS = 86_400_000L

    fun decide(
        state: SupportPromptState,
        now: Long,
        online: Boolean,
        adhanPlaying: Boolean,
        debugPreview: Boolean
    ): SupportPromptDecision {
        if (debugPreview) {
            return if (state.stage1 == STAGE_SATISFIED) SupportPromptDecision.SHOW_STAGE2
            else SupportPromptDecision.SHOW_STAGE1
        }
        if (!online || adhanPlaying) return SupportPromptDecision.HIDDEN
        if (state.dismissedForever || state.donated) return SupportPromptDecision.HIDDEN
        if (now < state.snoozedUntil) return SupportPromptDecision.HIDDEN
        if (state.stage1 == STAGE_ISSUE) return SupportPromptDecision.HIDDEN
        if (state.stage1 == STAGE_SATISFIED) return SupportPromptDecision.SHOW_STAGE2
        val days = (now - state.installAt) / DAY_MILLIS
        val eligible = days >= MIN_DAYS && state.openCount >= MIN_OPENS && state.installAt > 0
        return if (eligible) SupportPromptDecision.SHOW_STAGE1 else SupportPromptDecision.HIDDEN
    }
}
