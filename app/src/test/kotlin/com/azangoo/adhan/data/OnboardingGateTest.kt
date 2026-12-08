package com.azangoo.adhan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the fresh-install routing and legacy migration rules in [OnboardingGate].
 *
 * The gate is pure and Context-free, so these run on a plain JVM with no Android runtime. The probe
 * (the expensive PackageManager fresh-install check) is injected and never invoked when the gate can
 * decide without it.
 */
class OnboardingGateTest {

    @Test
    fun currentVersionRoutesStraightToMainAndNeverProbes() {
        var probed = false
        val decision = OnboardingGate.decide(OnboardingGate.CURRENT, false) {
            probed = true
            true
        }
        assertEquals(OnboardingGate.Route.MAIN, decision.route)
        assertNull(decision.writeVersion)
        assertNull(decision.writeFreshConfirmed)
        assertTrue("probe must not run for an already-current version", !probed)
    }

    @Test
    fun confirmedFreshRerunsWizardAndNeverProbes() {
        var probed = false
        val decision = OnboardingGate.decide(0, true) {
            probed = true
            true
        }
        assertEquals(OnboardingGate.Route.WIZARD, decision.route)
        assertNull(decision.writeVersion)
        assertNull(decision.writeFreshConfirmed)
        assertTrue("probe must not run once the install is already confirmed fresh", !probed)
    }

    @Test
    fun freshInstallConfirmsFreshAndRoutesWizard_WithoutBumpingVersion() {
        var probeCalls = 0
        val decision = OnboardingGate.decide(0, false) {
            probeCalls++
            true
        }
        assertEquals(OnboardingGate.Route.WIZARD, decision.route)
        assertNull("version stays 0 so a half-finished wizard re-runs", decision.writeVersion)
        assertEquals(true, decision.writeFreshConfirmed)
        assertEquals("the probe is asked exactly once", 1, probeCalls)
    }

    @Test
    fun legacyUpdateWritesCurrentRoutesMainAndNeverWritesOnboardingDone() {
        var probeCalls = 0
        val decision = OnboardingGate.decide(0, false) {
            probeCalls++
            // A legacy update: the package was installed before this build, so not a fresh install.
            false
        }
        assertEquals(OnboardingGate.Route.MAIN, decision.route)
        // The migration must never send a returning user into the wizard.
        assertEquals(OnboardingGate.CURRENT, decision.writeVersion)
        assertNull(decision.writeFreshConfirmed)
        assertEquals(1, probeCalls)
        // The Decision type carries only the onboarding-version and fresh-confirm writes - there is
        // deliberately no field for onboardingDone, so a legacy update cannot touch that flag.
        assertTrue(
            "onboardingDone lives in SettingsStore and is never written by the gate",
            !OnboardingGate.Decision::class.java.declaredFields.any { it.name.contains("onboardingDone", true) }
        )
    }

    // ---- cheap route overload used by SplashActivity ------------------------------------------------

    @Test
    fun routeMapsPersistedFlagsForTheSplash() {
        assertEquals(OnboardingGate.Route.MAIN, OnboardingGate.route(OnboardingGate.CURRENT, false))
        assertEquals(OnboardingGate.Route.MAIN, OnboardingGate.route(OnboardingGate.CURRENT, true))
        assertEquals(OnboardingGate.Route.WIZARD, OnboardingGate.route(0, true))
        assertEquals(OnboardingGate.Route.MAIN, OnboardingGate.route(0, false))
    }

    /**
     * The splash's cheap route must agree with what `decide` already wrote. After a fresh install is
     * confirmed but the wizard is interrupted, the version is still 0 and the flag is true, so a
     * relaunch must land on the wizard - not on the main screen.
     */
    @Test
    fun routeAndDecideAgreeForAnInterruptedFreshWizard() {
        val decision = OnboardingGate.decide(0, false) { true }
        // The persisted state after decide(): version untouched, fresh confirmed.
        val persistedVersion = decision.writeVersion ?: 0
        val persistedFresh = decision.writeFreshConfirmed ?: false
        assertEquals(OnboardingGate.Route.WIZARD, decision.route)
        assertEquals(
            "the splash must route the same way the gate decided",
            OnboardingGate.Route.WIZARD,
            OnboardingGate.route(persistedVersion, persistedFresh)
        )
    }

    /**
     * After a completed wizard the flag is cleared, so the splash relies on the version alone and
     * must go straight to MAIN. This is the state finishWithWelcome() leaves behind.
     */
    @Test
    fun completedInstallRoutesToMainOnEveryLaterLaunch() {
        val version = OnboardingGate.CURRENT
        val freshCleared = false
        assertEquals(OnboardingGate.Route.MAIN, OnboardingGate.route(version, freshCleared))
        assertEquals(OnboardingGate.Route.MAIN, OnboardingGate.decide(version, freshCleared) { true }.route)
    }

    // ---- no-coordinates override ----------------------------------------------------------------

    /**
     * An install with no position cannot compute a single prayer time, so even an already-onboarded
     * (version == [CURRENT]) install must be sent back into the wizard - without any flag writes or
     * a fresh-install probe. The gate short-circuits before any of its other rules run.
     */
    @Test
    fun currentVersionWithoutCoordinatesRoutesToWizard() {
        var probed = false
        val decision = OnboardingGate.decide(
            version = OnboardingGate.CURRENT,
            freshInstallConfirmed = false,
            hasCoordinates = false
        ) {
            probed = true
            true
        }
        assertEquals(OnboardingGate.Route.WIZARD, decision.route)
        assertNull(decision.writeVersion)
        assertNull(decision.writeFreshConfirmed)
        assertTrue("the probe must not run when coordinates are missing", !probed)
    }

    @Test
    fun routeWithoutCoordinatesRoutesToWizard() {
        assertEquals(
            OnboardingGate.Route.WIZARD,
            OnboardingGate.route(OnboardingGate.CURRENT, false, hasCoordinates = false)
        )
        assertEquals(
            OnboardingGate.Route.WIZARD,
            OnboardingGate.route(0, true, hasCoordinates = false)
        )
    }
}
