package com.azangoo.adhan.core

/**
 * Simple compass guidance helper.
 *
 * Pure JVM: side-effect free and JVM-testable, no Android dependencies.
 *
 * @param deltaDeg the shortest signed delta from the device heading to the
 * qibla bearing, i.e. `shortestDelta(deviceHeading, qiblaBearing)` in
 * -180..180.
 * @return the [Guidance] for [deltaDeg].
 */
object CompassGuidance {

    /** Guidance hint derived from the signed delta to the qibla bearing. */
    enum class Guidance {
        /** Turn left (delta &lt; 0 and abs(delta) &gt; 10). */
        TURN_LEFT,

        /** Turn right (delta &gt; 0 and abs(delta) &gt; 10). */
        TURN_RIGHT,

        /** Near the qibla bearing, slow down (abs(delta) in 5..10). */
        NEAR_SLOW,

        /** Aligned with the qibla bearing (abs(delta) &lt;= 5). */
        ALIGNED
    }

    /**
     * @param deltaDeg the shortest signed delta from the device heading to
     * the qibla bearing, i.e. `shortestDelta(deviceHeading, qiblaBearing)`
     * in -180..180.
     * @return [Guidance.ALIGNED] if abs(delta) &lt;= 5,
     * [Guidance.NEAR_SLOW] if abs(delta) in 5..10,
     * otherwise [Guidance.TURN_LEFT] if delta &lt; 0 else
     * [Guidance.TURN_RIGHT] (abs(delta) &gt; 10).
     */
    fun guidanceFor(deltaDeg: Double): Guidance {
        return when {
            kotlin.math.abs(deltaDeg) <= 5.0 -> Guidance.ALIGNED
            kotlin.math.abs(deltaDeg) <= 10.0 -> Guidance.NEAR_SLOW
            deltaDeg < 0.0 -> Guidance.TURN_LEFT
            else -> Guidance.TURN_RIGHT
        }
    }

    /**
     * True when within 1 km of the Kaaba, where the bearing to it is
     * meaningless and compass guidance should not be shown.
     *
     * @param distanceKm distance to the Kaaba in kilometers.
     * @return true if [distanceKm] < 1.0, false otherwise.
     */
    fun isNearKaaba(distanceKm: Double): Boolean = distanceKm < 1.0
}

/**
 * Top-level alias so callers may also refer to [CompassGuidance.Guidance]
 * as top-level `Guidance` in the same package.
 */
typealias Guidance = CompassGuidance.Guidance
