package com.azangoo.adhan.core

/**
 * The geometry of a compass needle that must stay put in the world while the phone turns under it.
 *
 * A phone-held compass has two angles that move in opposite directions. The device heading grows
 * clockwise as the phone turns right. The Qibla bearing is fixed to the ground. So the needle - the
 * thing drawn on screen pointing at the Kaaba - has to turn by the *difference*, in the opposite
 * direction: turn the phone right by 10 degrees and the needle must move left by 10 degrees on the
 * glass, or it would appear to swing 20 degrees through the world.
 *
 * Kept here, with no Android types, so the wrap-around cases can be pinned by a plain JVM test:
 * every one of these is a place where a `+` where a `-` belongs produces a dial that still looks
 * plausible and is wrong by exactly twice the turn.
 */
object CompassMath {

    /**
     * Degrees the needle is drawn at, for [qiblaBearing] (true north) and [deviceHeading] (the
     * direction the top of the phone points, also true north), both in degrees clockwise.
     *
     * Always in 0..360; a negative result wraps forward, so -10 becomes 350. Either argument may be
     * any real angle, including negative or beyond a full turn, which is what a sensor hands over.
     */
    fun needleRotation(qiblaBearing: Double, deviceHeading: Double): Float {
        val raw = qiblaBearing - deviceHeading
        val wrapped = ((raw % 360.0) + 360.0) % 360.0
        return wrapped.toFloat()
    }

    /**
     * Smooths a fresh [reading] into the previous [previous] angle without taking the long way
     * round the circle.
     *
     * A plain average is wrong across north: from 359 degrees to 1 degree it moves the needle 179
     * degrees the wrong way and the dial spins once whenever the user crosses north. The shortest
     * signed difference is what has to be averaged, and [weight] is how much of the new reading to
     * take (0.2 means "trust the old value four times as much").
     */
    fun smooth(previous: Double, reading: Double, weight: Double): Float {
        val difference = shortestDelta(previous, reading)
        val next = previous + difference * weight
        return (((next % 360.0) + 360.0) % 360.0).toFloat()
    }

    /** Signed difference [to] - [from] in -180..180, i.e. the shorter way round the circle. */
    fun shortestDelta(from: Double, to: Double): Double {
        var delta = (to - from) % 360.0
        if (delta > 180.0) delta -= 360.0
        if (delta < -180.0) delta += 360.0
        return delta
    }

    /**
     * True when [deviceHeading] points within [tolerance] degrees of [qiblaBearing], the "you are
     * facing it" state. Compares through [shortestDelta] so 359 against 1 counts as aligned.
     */
    fun isAligned(
        qiblaBearing: Double,
        deviceHeading: Double,
        tolerance: Double = 5.0
    ): Boolean = kotlin.math.abs(shortestDelta(deviceHeading, qiblaBearing)) <= tolerance

    /**
     * Solar azimuth in degrees clockwise from true north, for a place and instant.
     *
     * This is the no-compass fallback: a phone with no magnetometer can still point the user at the
     * sun, and the difference between the sun's azimuth and the Qibla's is something a person can
     * walk with. [declination] and [hourAngle] are the same quantities the prayer-time solver
     * already computes for the sun, so this adds no model of its own.
     *
     * Verified against the obvious cases: an equinox noon at Tehran (35.7 N) gives 180 (due south),
     * and the same day at hour angle -45 gives 120, i.e. southeast - which is where the morning sun
     * is. At high latitude with a summer declination the answer is still 180, as it must be when
     * the sun stays south of the zenith.
     */
    fun sunAzimuth(latitude: Double, declination: Double, hourAngle: Double): Double {
        val phi = Math.toRadians(latitude)
        val dec = Math.toRadians(declination)
        val hour = Math.toRadians(hourAngle)
        val y = -kotlin.math.cos(dec) * kotlin.math.sin(hour)
        val x = kotlin.math.sin(dec) * kotlin.math.cos(phi) -
            kotlin.math.cos(dec) * kotlin.math.sin(phi) * kotlin.math.cos(hour)
        return (((Math.toDegrees(kotlin.math.atan2(y, x)) % 360.0) + 360.0) % 360.0)
    }

    /**
     * The sun's hour angle in degrees for a clock instant, negative before solar noon.
     *
     * Apparent solar time is mean solar time plus the equation of time, and mean solar time is UTC
     * plus one hour per 15 degrees of longitude. So the hour angle is simply how far apparent noon
     * is from 12 o'clock, in degrees.
     *
     * [secondsOfDayUtc] is seconds since UTC midnight, [equationOfTimeHours] comes from the solar
     * model, and it is a parameter rather than a read so this stays pure.
     */
    fun hourAngle(secondsOfDayUtc: Long, longitude: Double, equationOfTimeHours: Double): Double {
        val utcHours = secondsOfDayUtc / 3600.0
        val apparent = utcHours + longitude / 15.0 + equationOfTimeHours
        return ((apparent - 12.0) * 15.0)
    }
}
