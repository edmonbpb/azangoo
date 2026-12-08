package com.azangoo.adhan.ui

import android.content.Intent
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.azangoo.adhan.BuildConfig
import com.azangoo.adhan.R
import com.azangoo.adhan.core.Astronomy
import com.azangoo.adhan.core.CompassGuidance
import com.azangoo.adhan.core.CompassMath
import com.azangoo.adhan.core.Coordinates
import com.azangoo.adhan.core.Qibla
import com.azangoo.adhan.data.LocationController
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.databinding.IncludeQiblaContentBinding
import com.azangoo.adhan.util.TimeFormat
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.roundToInt

/**
 * Shared controller for the Qibla compass UI so it can live both inside the main screen's Qibla
 * tab (preserving the bottom navigation bar) and inside the standalone [QiblaActivity].
 */
class QiblaPanelController(
    private val activity: AppCompatActivity,
    private val binding: IncludeQiblaContentBinding
) {
    private val settings = SettingsStore.get(activity)
    private val schedule = ScheduleRepository.get(activity)
    private var compass: CompassController? = null
    private var bearing: Double? = null
    private var coordinates: Coordinates? = null
    private var lastGuidance: CompassGuidance.Guidance? = null
    private var lastHeading: Float? = null

    /** Whether the last compass accuracy report was good enough to trust the facing badge. */
    private var accuracyGood = true

    /** Debug builds only: while true, real sensor accuracy reports are ignored so the simulated
     *  low-accuracy state stays on screen long enough to inspect. Always false in release. */
    private var debugAccuracyHold = false

    private var initialized = false
    private var fixRefreshInFlight = false

    fun initIfNeeded() {
        if (initialized) return
        initialized = true
        binding.buttonQiblaManual.setOnClickListener {
            activity.startActivity(Intent(activity, ManualCoordsActivity::class.java))
        }
        binding.buttonQiblaAdvanced.setOnClickListener {
            settings.qiblaAdvanced = !settings.qiblaAdvanced
            refreshAdvanced()
        }
        if (BuildConfig.DEBUG) {
            // Debug build only: long-press the dial to toggle a held low-accuracy state. While held,
            // real sensor reports are ignored so the calibrate-low text and hidden badge stay on
            // screen for inspection; the next long-press (or the debug intent extra) releases it.
            binding.azCompassDial.setOnLongClickListener {
                debugAccuracyHold = !debugAccuracyHold
                if (debugAccuracyHold) {
                    applyAccuracy(false)
                } else {
                    applyAccuracy(compass?.lastAccuracyGood ?: true)
                }
                Toast.makeText(
                    activity,
                    if (debugAccuracyHold) R.string.qibla_debug_hold_on
                    else R.string.qibla_debug_hold_off,
                    Toast.LENGTH_SHORT
                ).show()
                refreshAdvanced()
                true
            }
        }
        binding.azCompassDial.contentDescription = activity.getString(R.string.qibla_title)
        binding.textQiblaHint.contentDescription = activity.getString(R.string.qibla_title)
        loadBearing()
        buildCompass()
        render()
        refreshFixIfStale()
    }

    fun reload() {
        initIfNeeded()
        loadBearing()
        coordinates?.let {
            compass?.setLocation(it.latitude, it.longitude, it.elevation)
        }
        render()
    }

    fun onResume() {
        initIfNeeded()
        loadBearing()
        coordinates?.let {
            compass?.setLocation(it.latitude, it.longitude, it.elevation)
        }
        render()
        refreshFixIfStale()
        compass?.start()
    }

    fun onPause() {
        compass?.stop()
    }

    /**
     * Debug builds only. Toggles the simulated low-accuracy hold; called from the long-press
     * gesture and from MainActivity's debug intent extra. No-op in release.
     */
    fun toggleDebugAccuracy() {
        if (!BuildConfig.DEBUG) return
        binding.azCompassDial.performLongClick()
    }

    private fun loadBearing() {
        if (!settings.hasCoordinates) {
            coordinates = null
            bearing = null
            return
        }
        val position = schedule.coordinates()
        coordinates = position
        bearing = runCatching { Qibla.bearing(position) }.getOrNull()
    }

    private fun refreshFixIfStale() {
        if (fixRefreshInFlight) return
        if (settings.locationMode != SettingsStore.MODE_GPS) return
        val ageMinutes = (System.currentTimeMillis() - settings.locationFixTime) / 60_000L
        if (ageMinutes < STALE_FIX_MINUTES) return
        fixRefreshInFlight = true
        LocationController.updatePosition(activity, force = true) { position ->
            fixRefreshInFlight = false
            if (position == null || activity.isFinishing || activity.isDestroyed) return@updatePosition
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                coordinates = schedule.coordinates()
                bearing = coordinates?.let { runCatching { Qibla.bearing(it) }.getOrNull() }
                coordinates?.let {
                    compass?.setLocation(it.latitude, it.longitude, it.elevation)
                }
                render()
            }
        }
    }

    private fun buildCompass() {
        val controller = CompassController(
            activity,
            onHeading = { heading ->
                lastHeading = heading
                val target = bearing
                if (target != null) {
                    val pos = coordinates
                    val distKm = pos?.let {
                        Coordinates.distanceKm(it, Coordinates(Qibla.KAABA_LATITUDE, Qibla.KAABA_LONGITUDE))
                    } ?: Double.MAX_VALUE
                    if (CompassGuidance.isNearKaaba(distKm)) {
                        binding.textQiblaHint.setText(R.string.qibla_near_kaaba)
                        binding.textQiblaFacing.visibility = View.GONE
                    } else {
                        val facing = CompassMath.isAligned(target, heading.toDouble())
                        binding.azCompassDial.setAligned(facing && accuracyGood)
                        // A low-trust heading must never claim "you are facing"; the calibrate line
                        // is the honest statement until accuracy recovers.
                        binding.textQiblaFacing.visibility =
                            if (facing && accuracyGood) View.VISIBLE else View.GONE
                        val delta = CompassMath.shortestDelta(heading.toDouble(), target)
                        val guidance = CompassGuidance.guidanceFor(delta)
                        if (guidance != lastGuidance) {
                            lastGuidance = guidance
                            binding.textQiblaHint.setText(
                                when (guidance) {
                                    CompassGuidance.Guidance.TURN_LEFT -> R.string.qibla_turn_left
                                    CompassGuidance.Guidance.TURN_RIGHT -> R.string.qibla_turn_right
                                    CompassGuidance.Guidance.NEAR_SLOW -> R.string.qibla_near_slow
                                    CompassGuidance.Guidance.ALIGNED -> R.string.qibla_hint
                                }
                            )
                        }
                    }
                    binding.azCompassDial.setOrientation(target.toFloat(), heading)
                    refreshAdvanced()
                }
            },
            onAccuracy = { good ->
                // A debug hold keeps the simulated state on screen; the real report resumes the moment
                // the hold is released, so release builds never reach this branch.
                if (!(BuildConfig.DEBUG && debugAccuracyHold)) applyAccuracy(good)
            }
        )
        compass = controller
        coordinates?.let {
            controller.setLocation(it.latitude, it.longitude, it.elevation)
        }
    }

    /**
     * The single authority for the low-accuracy Qibla UI: keeps [accuracyGood] in sync, shows or
     * hides the calibrate line, and drops the low-trust "you are facing" badge and dial-aligned
     * state. Both the real [CompassController] accuracy reports and the debug long-press go through
     * here, so the badge, the calibrate text and the advanced readout never disagree.
     */
    private fun applyAccuracy(good: Boolean) {
        accuracyGood = good
        binding.textQiblaCalibrate.visibility = if (good) View.GONE else View.VISIBLE
        if (good) {
            binding.textQiblaCalibrate.setText(R.string.qibla_calibrate)
        } else {
            // A bad reading drops the low-trust "you are facing" badge and the dial's aligned
            // state on the spot; the next onHeading will keep them off while accuracy is low,
            // so a stationary, already-aligned phone cannot keep a stale badge.
            binding.textQiblaCalibrate.setText(R.string.qibla_calibrate_low_accuracy)
            binding.textQiblaFacing.visibility = View.GONE
            binding.azCompassDial.setAligned(false)
        }
    }

    private fun render() {
        val target = bearing
        val locale = activity.resources.configuration.locales[0]
        if (target == null) {
            lastGuidance = null
            binding.azCompassDial.setOrientation(0f)
            binding.textQiblaBearing.text = "—"
            binding.textQiblaHint.setText(R.string.qibla_needs_location)
            binding.textQiblaSun.visibility = View.GONE
            binding.textQiblaCalibrate.visibility = View.GONE
            binding.textQiblaFacing.visibility = View.GONE
            refreshAdvanced()
            return
        }
        binding.azCompassDial.setOrientation(target.toFloat())
        binding.textQiblaBearing.text = TimeFormat.toArabicIndicDigits(
            activity.getString(R.string.qibla_bearing, target),
            locale
        )
        val pos2 = coordinates
        val dist2 = pos2?.let {
            Coordinates.distanceKm(it, Coordinates(Qibla.KAABA_LATITUDE, Qibla.KAABA_LONGITUDE))
        } ?: Double.MAX_VALUE
        if (CompassGuidance.isNearKaaba(dist2)) {
            binding.textQiblaHint.setText(R.string.qibla_near_kaaba)
        } else {
            binding.textQiblaHint.setText(R.string.qibla_hint)
        }
        binding.textQiblaFacing.visibility = View.GONE
        val ageMin = if (settings.locationFixTime == 0L) 0L else
            ((System.currentTimeMillis() - settings.locationFixTime) / 60_000L).coerceAtLeast(0)
        if (ageMin > STALE_FIX_MINUTES && settings.locationMode == SettingsStore.MODE_GPS) {
            binding.textQiblaSun.setText(R.string.qibla_stale_location)
            binding.textQiblaSun.visibility = View.VISIBLE
        }

        if (compass?.available == true) {
            // A fresh accuracy report set the text to qibla_calibrate when it improved; here we only
            // re-target the low-accuracy case so a bad reading explains itself even on a full render.
            binding.textQiblaCalibrate.setText(
                if (accuracyGood) R.string.qibla_calibrate else R.string.qibla_calibrate_low_accuracy
            )
            if (ageMin <= STALE_FIX_MINUTES || settings.locationMode != SettingsStore.MODE_GPS) {
                binding.textQiblaSun.visibility = View.GONE
            }
        } else {
            binding.textQiblaCalibrate.setText(R.string.qibla_no_compass)
            binding.textQiblaSun.visibility = View.VISIBLE
            binding.textQiblaSun.text = sunHint(target, locale)
        }
        refreshAdvanced()
    }

    private fun refreshAdvanced() {
        val advanced = settings.qiblaAdvanced
        binding.textQiblaAdvanced.visibility = if (advanced) View.VISIBLE else View.GONE
        binding.buttonQiblaAdvanced.setText(
            if (advanced) R.string.qibla_hide_advanced else R.string.qibla_show_advanced
        )
        if (!advanced) return
        val target = bearing ?: return
        val heading = lastHeading?.toDouble() ?: 0.0
        val decl = compass?.declinationDegrees ?: 0.0
        val sensor = when (compass?.sensorSource) {
            "Rotation Vector" -> activity.getString(R.string.qibla_sensor_rotation)
            "Accel + Magnetometer" -> activity.getString(R.string.qibla_sensor_accel_mag)
            else -> activity.getString(R.string.qibla_sensor_none)
        }
        val acc = if (accuracyGood) {
            activity.getString(R.string.qibla_accuracy_good)
        } else {
            activity.getString(R.string.qibla_accuracy_low)
        }
        val src = when (settings.locationMode) {
            SettingsStore.MODE_MANUAL -> activity.getString(R.string.qibla_source_manual)
            SettingsStore.MODE_CITY -> activity.getString(R.string.qibla_source_city)
            SettingsStore.MODE_GPS -> activity.getString(R.string.qibla_source_gps)
            else -> activity.getString(R.string.qibla_source_unknown)
        }
        val ageMin = if (settings.locationFixTime == 0L) 0L else
            ((System.currentTimeMillis() - settings.locationFixTime) / 60_000L).coerceAtLeast(0)
        binding.textQiblaAdvanced.text =
            activity.getString(R.string.qibla_advanced, heading, target, decl, sensor, acc, src, ageMin)
    }

    private fun sunHint(target: Double, locale: java.util.Locale): CharSequence {
        val position = coordinates ?: return activity.getString(R.string.qibla_no_compass)
        val now = Instant.now()
        val jd = Astronomy.julianDate(now.epochSecond)
        val solar = Astronomy.solarCoordinates(jd)
        val hourAngle = CompassMath.hourAngle(
            now.atZone(ZoneOffset.UTC).toLocalTime().toSecondOfDay().toLong(),
            position.longitude,
            solar.equationOfTime
        )
        val altitude = Astronomy.sunAltitude(position.latitude, solar.declination, hourAngle)
        if (altitude < 0.0) {
            return activity.getString(R.string.qibla_no_compass)
        }
        val sunAzimuth = CompassMath.sunAzimuth(position.latitude, solar.declination, hourAngle)
        val turn = CompassMath.needleRotation(target, sunAzimuth).roundToInt()
        val direction = compassPoint(sunAzimuth)
        return activity.getString(
            R.string.qibla_sun_hint,
            direction,
            TimeFormat.number(turn, locale)
        )
    }

    private fun compassPoint(azimuth: Double): String {
        val index = ((((azimuth + 22.5) % 360.0) / 45.0).toInt()) % 8
        val res = when (index) {
            0 -> R.string.sun_dir_north
            1 -> R.string.sun_dir_northeast
            2 -> R.string.sun_dir_east
            3 -> R.string.sun_dir_southeast
            4 -> R.string.sun_dir_south
            5 -> R.string.sun_dir_southwest
            6 -> R.string.sun_dir_west
            else -> R.string.sun_dir_northwest
        }
        return activity.getString(res)
    }

    private companion object {
        const val STALE_FIX_MINUTES = 30L
    }
}
