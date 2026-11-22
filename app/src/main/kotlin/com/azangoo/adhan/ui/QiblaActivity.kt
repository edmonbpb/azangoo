package com.azangoo.adhan.ui

import android.os.Bundle
import android.view.View
import com.azangoo.adhan.R
import com.azangoo.adhan.core.Astronomy
import com.azangoo.adhan.core.CompassGuidance
import com.azangoo.adhan.core.CompassMath
import com.azangoo.adhan.core.Coordinates
import com.azangoo.adhan.core.Qibla
import com.azangoo.adhan.data.LocationController
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.databinding.ActivityQiblaBinding
import com.azangoo.adhan.util.TimeFormat
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.roundToInt

/**
 * The Qibla screen: a needle that stays pointed at the Kaaba as the phone turns.
 *
 * One number decides everything here - `bearing`, the Qibla's direction from the user's position,
 * measured from true north. The needle is drawn at `bearing - deviceHeading` via
 * [CompassMath.needleRotation], so turning the phone moves the needle the other way at the same
 * rate and it continues to point at the same patch of ground.
 *
 * When the phone has no compass at all the screen does not pretend: it shows the bearing as a
 * number, keeps the rose upright as a fixed reference, and offers the sun-based hint, which needs
 * no sensor and no network.
 */
class QiblaActivity : LocalizedActivity() {

    private lateinit var binding: ActivityQiblaBinding
    private lateinit var settings: SettingsStore
    private lateinit var schedule: ScheduleRepository
    private var compass: CompassController? = null
    private var bearing: Double? = null
    private var coordinates: Coordinates? = null
    private var lastGuidance: CompassGuidance.Guidance? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = SettingsStore.get(this)
        schedule = ScheduleRepository.get(this)
        binding = ActivityQiblaBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.buttonBack.setOnClickListener { finish() }
        binding.toolbarTitle.setText(R.string.qibla_title)
        binding.buttonQiblaManual.setOnClickListener { startActivity(android.content.Intent(this, ManualCoordsActivity::class.java)) }
        binding.buttonQiblaAdvanced.setOnClickListener {
            settings.qiblaAdvanced = !settings.qiblaAdvanced
            refreshAdvanced()
        }
        binding.azCompassDial.contentDescription = getString(R.string.qibla_title)
        binding.textQiblaHint.contentDescription = getString(R.string.qibla_title)

        // A fresh install has no coordinates, and coordinates() answers (0,0) rather than throwing.
        // At Null Island the bearing is a perfectly well-formed number that means nothing to the
        // user standing in Tehran, so the absent case is caught before the maths instead of after.
        loadBearing()
        // The compass is built first on purpose: `render` asks it whether this phone has sensors at
        // all, and a null there would send every phone, compass or not, down the no-compass branch.
        buildCompass()
        render()
        refreshFixIfStale()
    }

    private var lastHeading: Float? = null

    private fun loadBearing() {
        if (!settings.hasCoordinates) return
        val position = schedule.coordinates()
        coordinates = position
        bearing = runCatching { Qibla.bearing(position) }.getOrNull()
    }

    /**
     * Asks for one fresh GPS fix when the stored one is old.
     *
     * The bearing is a function of where the user stands, so a fix from yesterday's city is a
     * wrong answer delivered with full confidence - and this screen is exactly where a user is
     * most likely to open it after travelling. The request goes through the same one-shot path the
     * main screen uses; when it yields nothing (no permission, GPS off) the stored position stays
     * on screen rather than the dial going blank.
     */
    private fun refreshFixIfStale() {
        if (settings.locationMode != SettingsStore.MODE_GPS) return
        val ageMinutes = (System.currentTimeMillis() - settings.locationFixTime) / 60_000L
        if (ageMinutes < STALE_FIX_MINUTES) return
        LocationController.updatePosition(this, force = true) { position ->
            if (position == null) return@updatePosition
            runOnUiThread {
                coordinates = schedule.coordinates()
                bearing = coordinates?.let { runCatching { Qibla.bearing(it) }.getOrNull() }
                coordinates?.let {
                    compass?.setLocation(it.latitude, it.longitude, it.elevation)
                }
                render()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        compass?.start()
    }

    override fun onPause() {
        compass?.stop()
        super.onPause()
    }

    private fun buildCompass() {
        val controller = CompassController(
            this,
            onHeading = { heading ->
                lastHeading = heading
                val target = bearing
                if (target != null) {
                    val pos = coordinates
                    val distKm = pos?.let { Coordinates.distanceKm(it, Coordinates(Qibla.KAABA_LATITUDE, Qibla.KAABA_LONGITUDE)) } ?: Double.MAX_VALUE
                    if (CompassGuidance.isNearKaaba(distKm)) {
                        binding.textQiblaHint.setText(R.string.qibla_near_kaaba)
                        binding.textQiblaFacing.visibility = View.GONE
                    } else {
                        val facing = CompassMath.isAligned(target, heading.toDouble())
                        binding.azCompassDial.setAligned(facing)
                        binding.textQiblaFacing.visibility = if (facing) View.VISIBLE else View.GONE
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
                binding.textQiblaCalibrate.visibility = if (good) View.GONE else View.VISIBLE
            }
        )
        compass = controller
        coordinates?.let {
            controller.setLocation(it.latitude, it.longitude, it.elevation)
        }
    }

    private fun render() {
        val target = bearing
        val locale = resources.configuration.locales[0]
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
            getString(R.string.qibla_bearing, target),
            locale
        )
        val pos2 = coordinates
        val dist2 = pos2?.let { Coordinates.distanceKm(it, Coordinates(Qibla.KAABA_LATITUDE, Qibla.KAABA_LONGITUDE)) } ?: Double.MAX_VALUE
        if (CompassGuidance.isNearKaaba(dist2)) {
            binding.textQiblaHint.setText(R.string.qibla_near_kaaba)
        } else {
            binding.textQiblaHint.setText(R.string.qibla_hint)
        }
        binding.textQiblaFacing.visibility = View.GONE
        val ageMin = if (settings.locationFixTime == 0L) 0L else ((System.currentTimeMillis() - settings.locationFixTime) / 60_000L).coerceAtLeast(0)
        if (ageMin > STALE_FIX_MINUTES && settings.locationMode == SettingsStore.MODE_GPS) {
            binding.textQiblaSun.setText(R.string.qibla_stale_location)
            binding.textQiblaSun.visibility = View.VISIBLE
        }

        if (compass?.available == true) {
            binding.textQiblaCalibrate.setText(R.string.qibla_calibrate)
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
        binding.buttonQiblaAdvanced.setText(if (advanced) R.string.qibla_hide_advanced else R.string.qibla_show_advanced)
        if (!advanced) return
        val target = bearing ?: return
        val heading = lastHeading?.toDouble() ?: 0.0
        val decl = compass?.declinationDegrees ?: 0.0
        val sensor = when (compass?.sensorSource) {
            "Rotation Vector" -> getString(R.string.qibla_sensor_rotation)
            "Accel + Magnetometer" -> getString(R.string.qibla_sensor_accel_mag)
            else -> getString(R.string.qibla_sensor_none)
        }
        val acc = if (compass?.lastAccuracyGood == true) getString(R.string.qibla_accuracy_good) else getString(R.string.qibla_accuracy_low)
        val src = when (settings.locationMode) {
            SettingsStore.MODE_MANUAL -> getString(R.string.qibla_source_manual)
            SettingsStore.MODE_CITY -> getString(R.string.qibla_source_city)
            SettingsStore.MODE_GPS -> getString(R.string.qibla_source_gps)
            else -> getString(R.string.qibla_source_unknown)
        }
        val ageMin = if (settings.locationFixTime == 0L) 0L else ((System.currentTimeMillis() - settings.locationFixTime) / 60_000L).coerceAtLeast(0)
        binding.textQiblaAdvanced.text = getString(R.string.qibla_advanced, heading, target, decl, sensor, acc, src, ageMin)
    }

    /**
     * "The sun is in the southwest right now; the Qibla is 40 degrees clockwise from the sun."
     *
     * Computed from the same solar model the prayer times use, so this screen needs no network and
     * no sensor. Returns null-safe text only when the sun is actually up - below the horizon the
     * hint would be an instruction to look at nothing.
     */
    private fun sunHint(target: Double, locale: java.util.Locale): CharSequence {
        val position = coordinates ?: return getString(R.string.qibla_no_compass)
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
            // After dark the sun is not a usable landmark, so the screen says only that.
            return getString(R.string.qibla_no_compass)
        }
        val sunAzimuth = CompassMath.sunAzimuth(position.latitude, solar.declination, hourAngle)
        val turn = CompassMath.needleRotation(target, sunAzimuth).roundToInt()
        val direction = compassPoint(sunAzimuth)
        return getString(
            R.string.qibla_sun_hint,
            direction,
            TimeFormat.number(turn, locale)
        )
    }

    /** The nearest of the eight compass names, read from resources so it is translated. */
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
        return getString(res)
    }

    private companion object {
        /** Older than this and the bearing is worth re-asking for. */
        const val STALE_FIX_MINUTES = 30L
    }
}
