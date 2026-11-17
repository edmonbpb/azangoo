package com.azangoo.adhan.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.azangoo.adhan.App
import com.azangoo.adhan.core.Coordinates
import java.time.Duration

/**
 * Position resolution without Google Play Services.
 *
 * Android Go images frequently ship without the Play Store, so the fused location provider is not
 * an option; this uses the platform [LocationManager] and falls back to the cached fix and then to
 * the bundled city list, in that order. A failed fix must never stop the prayer times - it just
 * leaves the previous position in place.
 */
object LocationController {

    data class Position(
        val coordinates: Coordinates,
        val timezoneId: String,
        val cityName: String,
        val countryName: String,
        val source: Source
    )

    enum class Source { GPS, CACHED, CITY, NONE }

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun isProbablyUseless(context: Context): Boolean {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return true
        return manager.getAllProviders().none { manager.isProviderEnabled(it) }
    }

    /**
     * Requests one fix on the main thread and stores it. [onResult] receives null when nothing
     * better than the stored position was available - the caller should then just reschedule.
     */
    @SuppressLint("MissingPermission") // guarded by hasPermission() below
    fun updatePosition(
        context: Context,
        force: Boolean = false,
        onResult: (Position?) -> Unit = {}
    ) {
        val settings = SettingsStore.get(context)
        if (settings.locationMode != SettingsStore.MODE_GPS) {
            onResult(null)
            return
        }
        if (!hasPermission(context)) {
            onResult(null)
            return
        }
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (manager == null) {
            onResult(null)
            return
        }

        val cached = bestCachedFix(manager, force)
        if (cached != null && !force && isFresh(settings.locationFixTime)) {
            persist(context, cached, Source.CACHED) { onResult(it) }
            return
        }

        val handler = Handler(Looper.getMainLooper())
        var finished = false
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (finished) return
                finished = true
                stop(manager, this)
                handler.removeCallbacksAndMessages(null)
                persist(context, location, Source.GPS) { onResult(it) }
            }

            @Deprecated("Deprecated in the platform API")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }

        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }

        if (providers.isEmpty()) {
            if (cached != null) persist(context, cached, Source.CACHED, onResult) else onResult(null)
            return
        }

        providers.forEach { provider ->
            runCatching { manager.requestLocationUpdates(provider, 2_000L, 0f, listener, Looper.getMainLooper()) }
        }
        handler.postDelayed({
            if (finished) return@postDelayed
            finished = true
            stop(manager, listener)
            if (cached != null) persist(context, cached, Source.CACHED, onResult) else onResult(null)
        }, FIX_TIMEOUT_MS)
    }

    private fun stop(manager: LocationManager, listener: LocationListener) {
        runCatching { manager.removeUpdates(listener) }
    }

    private fun isFresh(stamp: Long): Boolean =
        stamp > 0 && Duration.ofMillis(System.currentTimeMillis() - stamp) < MAX_CACHE_AGE

    private fun bestCachedFix(manager: LocationManager, force: Boolean): Location? {
        if (force) return null
        val candidates = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
        return candidates.maxByOrNull { it.time }
    }

    @SuppressLint("MissingPermission")
    private fun persist(
        context: Context,
        location: Location,
        source: Source,
        onResult: (Position?) -> Unit
    ) {
        val coordinates = Coordinates(
            latitude = location.latitude,
            longitude = location.longitude,
            elevation = if (location.hasAltitude()) location.altitude else 0.0
        )
        val zoneId = java.util.TimeZone.getDefault().id
        val names = reverseGeocode(context, coordinates)
        val settings = SettingsStore.get(context)
        settings.latitude = coordinates.latitude
        settings.longitude = coordinates.longitude
        settings.elevationMeters = coordinates.elevation
        settings.timezoneId = zoneId
        settings.locationFixTime = System.currentTimeMillis()
        if (names.first.isNotEmpty()) {
            settings.cityName = names.first
            settings.countryName = names.second
        } else if (source == Source.GPS) {
            val nearest = CityRepository.get(context).nearest(coordinates).firstOrNull()
            if (nearest != null) {
                settings.cityName = nearest.name
                settings.countryName = nearest.country
            }
        }
        onResult(
            Position(
                coordinates = coordinates,
                timezoneId = zoneId,
                cityName = settings.cityName,
                countryName = settings.countryName,
                source = source
            )
        )
    }

    /**
     * Geocoding is best-effort: AOSP without Play Services often has no geocoder backend, and that
     * must not throw on the alarm path.
     */
    private fun reverseGeocode(context: Context, coordinates: Coordinates): Pair<String, String> {
        if (!Geocoder.isPresent()) return "" to ""
        return runCatching {
            val list: List<Address>? = Geocoder(App.effectiveContext(context), App.locale())
                .getFromLocation(coordinates.latitude, coordinates.longitude, 1)
            val address = list?.firstOrNull() ?: return "" to ""
            val city = listOfNotNull(
                address.locality, address.subLocality, address.adminArea, address.featureName
            ).firstOrNull { !it.isNullOrBlank() } ?: ""
            city to (address.countryName ?: "")
        }.getOrDefault("" to "")
    }

    private const val FIX_TIMEOUT_MS = 25_000L
    private val MAX_CACHE_AGE: Duration = Duration.ofHours(12)
}
