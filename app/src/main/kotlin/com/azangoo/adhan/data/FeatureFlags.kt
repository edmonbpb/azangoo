package com.azangoo.adhan.data

/**
 * Compile-time switches for features that ship before they are finished.
 *
 * A flag here is a release switch, not a user preference: nothing is stored, so flipping one and
 * rebuilding is the whole rollout. Debug builds always keep the flagged surface visible through
 * [supportVisible] so an unfinished part stays testable on a device.
 */
object FeatureFlags {

    /** Release heart-switch: set false to hide the whole support/donation surface from release. */
    const val SUPPORT_SECTION_ENABLED: Boolean = true

    /** Debug always shows the section so an unfinished part is testable. */
    fun supportVisible(isDebugBuild: Boolean): Boolean = isDebugBuild || SUPPORT_SECTION_ENABLED
}
