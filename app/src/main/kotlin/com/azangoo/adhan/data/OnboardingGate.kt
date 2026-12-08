package com.azangoo.adhan.data

/**
 * Decides, with no Android runtime, whether a fresh install should run the welcome wizard and
 * where a returning/upgrading install should land.
 *
 * The gate is deliberately Context-free and pure so it can be tested on a plain JVM. The expensive,
 * Android-only part - whether this build's package file was written in the same run as its
 * installation - is passed in as [probeFreshInstall] and only ever called when the gate actually
 * needs it.
 *
 * The version stored is bumped only when the wizard has been fully completed, never before, so a
 * user who closes the app halfway through is treated as a fresh install again on the next launch:
 * the wizard starts from the top, which is the accepted, simple behaviour.
 */
object OnboardingGate {

    const val CURRENT = 1

    enum class Route { WIZARD, MAIN }

    /**
     * What to change on disk, plus the route to take. A null write field means "leave it as it was".
     */
    data class Decision(
        val writeVersion: Int?,
        val writeFreshConfirmed: Boolean?,
        val route: Route
    )

    /**
     * The migration rules, in this exact order:
     *
     *  1. [hasCoordinates] false -> the app has no position yet, so it cannot compute a single prayer
     *     time; send the user into the wizard without touching any flag or probing the package manager.
     *  2. [version] already at or past [CURRENT] -> already onboarded, go straight to MAIN, touch
     *     nothing (this is the hot path and it never even probes the package manager).
     *  3. [freshInstallConfirmed] already true -> the user already ran (or died inside) the wizard
     *     once this install; send them back to WIZARD without re-probing the package manager.
     *  4. [probeFreshInstall]() true -> genuinely fresh, confirm it on disk and go WIZARD; the
     *     version is left at 0 so a half-finished wizard re-runs next launch.
     *  5. probe false -> a legacy update: bump to [CURRENT] (never the wizard again) and go MAIN.
     *     `onboardingDone` is deliberately left untouched here, matching the pre-existing meaning of
     *     that flag.
     */
    fun decide(
        version: Int,
        freshInstallConfirmed: Boolean,
        hasCoordinates: Boolean = true,
        probeFreshInstall: () -> Boolean
    ): Decision = when {
        !hasCoordinates -> Decision(null, null, Route.WIZARD)
        version >= CURRENT -> Decision(null, null, Route.MAIN)
        freshInstallConfirmed -> Decision(null, null, Route.WIZARD)
        probeFreshInstall() -> Decision(null, true, Route.WIZARD)
        else -> Decision(CURRENT, null, Route.MAIN)
    }

    /**
     * Cheap route for [com.azangoo.adhan.ui.SplashActivity] after [decide] has already run in
     * `Application.onCreate`: the same "version below current and this install is confirmed fresh"
     * test as [decide], plus the no-coordinates override, so the two can never disagree. No
     * package-manager probe here; a legacy upgrade was already bumped to [CURRENT] by [decide], so
     * it lands on MAIN.
     */
    fun route(version: Int, freshInstallConfirmed: Boolean, hasCoordinates: Boolean = true): Route = when {
        !hasCoordinates -> Route.WIZARD
        version < CURRENT && freshInstallConfirmed -> Route.WIZARD
        else -> Route.MAIN
    }
}
