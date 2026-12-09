package com.azangoo.adhan.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.GeomagneticField
import android.view.Surface
import android.view.WindowManager
import com.azangoo.adhan.core.CompassMath

/**
 * Turns the phone's orientation sensors into a compass heading in degrees, true north.
 *
 * Three sources, tried in this order, because a phone may have any of them and a dial that shows
 * nothing is worse than one that shows an approximate answer:
 *
 * 1. `TYPE_ROTATION_VECTOR` - fused by the platform, but relative to magnetic north, so the
 *    declination is applied here as well.
 * 2. `TYPE_ACCELEROMETER` + `TYPE_MAGNETIC_FIELD` - the classic pair, through `getRotationMatrix`.
 * 3. neither: [available] stays false and the caller shows the sun-based fallback.
 *
 * The listener is registered only between [start] and [stop]; the activity owns that pair and calls
 * it from `onResume`/`onPause`, so a screen the user left is not draining the battery.
 */
class CompassController(
    context: Context,
    private val onHeading: (Float) -> Unit,
    private val onAccuracy: (Boolean) -> Unit = {}
) : SensorEventListener {

    private val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private val rotationSensor: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelerometer: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magnetometer: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    /** False when the device has no usable combination of sensors. */
    val available: Boolean = rotationSensor != null ||
        (accelerometer != null && magnetometer != null)

    val declinationDegrees: Double? get() = declination?.toDouble()
    val sensorSource: String get() = when {
        rotationSensor != null -> "Rotation Vector"
        accelerometer != null && magnetometer != null -> "Accel + Magnetometer"
        else -> "None"
    }
    var lastAccuracyGood: Boolean = true
        private set

    private val rotationMatrix = FloatArray(9)
    private val orientation = FloatArray(3)
    private val gravity = FloatArray(3)
    private val geomagnetic = FloatArray(3)
    private var haveGravity = false
    private var haveGeomagnetic = false
    private var smoothed: Double? = null
    private var declination: Float? = null
    private var started = false

    /**
     * The magnetic declination at the user's position, in degrees, when a caller can supply one.
     *
     * The first two sources answer in different frames: the platform's rotation vector is already
     * corrected, but the accelerometer + magnetometer pair is measured against magnetic north. A
     * five-degree declination in Iran is a visible error on a dial, so the caller passes the value
     * from `GeomagneticField` once coordinates are known and the needle is corrected here.
     */
    fun setLocation(latitude: Double, longitude: Double, altitudeMeters: Double) {
        declination = GeomagneticField(
            latitude.toFloat(),
            longitude.toFloat(),
            altitudeMeters.toFloat(),
            System.currentTimeMillis()
        ).declination
    }

    fun start() {
        if (!available || started) return
        started = true
        if (rotationSensor != null) {
            sensors.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            sensors.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI)
            sensors.registerListener(this, magnetometer, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        if (!started) return
        started = false
        sensors.unregisterListener(this)
        smoothed = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                // Both paths answer against magnetic north: the rotation vector is fused, not
                // declination-corrected. At Tehran's 4-5 degrees that is a visible dial error, so
                // the same correction is applied to each.
                emitHeading(declination?.toDouble() ?: 0.0)
                reportAccuracy(event.accuracy)
            }
            Sensor.TYPE_ACCELEROMETER -> {
                System.arraycopy(event.values, 0, gravity, 0, gravity.size)
                haveGravity = true
                if (haveGeomagnetic) emitFromField()
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                System.arraycopy(event.values, 0, geomagnetic, 0, geomagnetic.size)
                haveGeomagnetic = true
                reportAccuracy(event.accuracy)
                if (haveGravity) emitFromField()
            }
        }
    }

    private fun emitFromField() {
        if (!SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)) return
        emitHeading(declination?.toDouble() ?: 0.0)
    }

    private fun emitHeading(declinationCorrection: Double) {
        SensorManager.getOrientation(rotationMatrix, orientation)
        var degrees = Math.toDegrees(orientation[0].toDouble())
        // orientation[0] is measured against magnetic north for the matrix built here, so the
        // declination has to be added to reach true north; a vector built from
        // getRotationMatrixFromVector is already in the true frame and passes 0.
        degrees += declinationCorrection
        degrees = rotateForScreen(degrees)
        val next = smoothed?.let { CompassMath.smooth(it, degrees, SMOOTHING) }?.toDouble()
            ?: ((degrees % 360.0 + 360.0) % 360.0)
        smoothed = next
        onHeading(next.toFloat())
    }

    /**
     * Corrects for the screen's own rotation. Held in landscape, sensor axes and the drawn dial no
     * longer share a frame; without this the needle is off by the quarter turn the user rotated.
     */
    private fun rotateForScreen(degrees: Double): Double {
        // The deprecated call is the only one that works at minSdk 29; the Display context API
        // needs API 30.
        @Suppress("DEPRECATION")
        val rotation = windowManager.defaultDisplay.rotation
        return when (rotation) {
            Surface.ROTATION_90 -> degrees + 90.0
            Surface.ROTATION_180 -> degrees + 180.0
            Surface.ROTATION_270 -> degrees + 270.0
            else -> degrees
        }
    }

    private fun reportAccuracy(accuracy: Int) {
        if (accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
            accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
        ) {
            lastAccuracyGood = false
            onAccuracy(false)
        } else if (accuracy == SensorManager.SENSOR_STATUS_ACCURACY_HIGH ||
            accuracy == SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
        ) {
            lastAccuracyGood = true
            onAccuracy(true)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD) reportAccuracy(accuracy)
    }

    private companion object {
        /** How much of each new reading to take; low enough to calm the needle, high enough to feel immediate. */
        const val SMOOTHING = 0.25
    }
}
