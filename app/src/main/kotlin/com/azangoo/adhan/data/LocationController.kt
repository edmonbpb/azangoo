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
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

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

    private val persistenceExecutor = Executors.newFixedThreadPool(2) { runnable ->
        Thread(runnable, "location-write").apply { isDaemon = true }
    }
    private val geocodeExecutor = Executors.newFixedThreadPool(2) { runnable ->
        Thread(runnable, "location-geocode").apply { isDaemon = true }
    }
    private val writeOrder = LocationWriteOrder()
    private val mainHandler = Handler(Looper.getMainLooper())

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
     * [requestGate] controls only this caller's callback; shared writes are ordered process-wide.
     */
    @SuppressLint("MissingPermission") // guarded by hasPermission() below
    fun updatePosition(
        context: Context,
        force: Boolean = false,
        requestGate: LocationRequestGate = LocationRequestGate(),
        onResult: (Position?) -> Unit = {}
    ) {
        val appContext = context.applicationContext
        val writeId = writeOrder.begin()
        val requestId = requestGate.next()
        val settings = SettingsStore.get(appContext)
        if (settings.locationMode != SettingsStore.MODE_GPS) {
            onResult(null)
            return
        }
        if (!hasPermission(appContext)) {
            onResult(null)
            return
        }
        val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (manager == null) {
            onResult(null)
            return
        }

        val cached = bestCachedFix(manager, force)
        if (cached != null && !force && isFresh(cached.time)) {
            persist(appContext, cached, Source.CACHED, writeId, requestId, requestGate, onResult)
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
                persist(appContext, location, Source.GPS, writeId, requestId, requestGate, onResult)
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
            if (cached != null) {
                persist(appContext, cached, Source.CACHED, writeId, requestId, requestGate, onResult)
            } else {
                onResult(null)
            }
            return
        }

        providers.forEach { provider ->
            runCatching { manager.requestLocationUpdates(provider, 2_000L, 0f, listener, Looper.getMainLooper()) }
        }
        handler.postDelayed({
            if (finished) return@postDelayed
            finished = true
            stop(manager, listener)
            if (cached != null) {
                persist(appContext, cached, Source.CACHED, writeId, requestId, requestGate, onResult)
            } else {
                onResult(null)
            }
        }, FIX_TIMEOUT_MS)
    }

    private fun stop(manager: LocationManager, listener: LocationListener) {
        runCatching { manager.removeUpdates(listener) }
    }

    private fun isFresh(stamp: Long): Boolean =
        stamp > 0 && Duration.ofMillis(System.currentTimeMillis() - stamp) < MAX_CACHE_AGE

    // Lint cannot follow the call chain: getLastKnownLocation needs ACCESS_FINE/COARSE_LOCATION,
    // and updatePosition() returns before this runs unless hasPermission() passed, so the read below
    // is guarded - just not on this line.
    @SuppressLint("MissingPermission")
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
        appContext: Context,
        location: Location,
        source: Source,
        writeId: Long,
        requestId: Long,
        requestGate: LocationRequestGate,
        onResult: (Position?) -> Unit
    ) {
        val lat = location.latitude
        val lon = location.longitude
        if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
            onResult(null)
            return
        }
        val rawElevation = if (location.hasAltitude()) location.altitude else 0.0
        val elevation = if (rawElevation.isFinite()) rawElevation else 0.0
        val coordinates = Coordinates(
            latitude = lat,
            longitude = lon,
            elevation = elevation
        )
        persistenceExecutor.execute {
            val zoneId = TimeZone.getDefault().id
            val names = reverseGeocode(appContext, coordinates)
            val nearest = if (
                names.first.isBlank() && (source == Source.GPS || source == Source.CACHED)
            ) {
                runCatching { CityRepository.get(appContext).nearest(coordinates).firstOrNull() }
                    .getOrNull()
                    ?.takeIf { it.name.isNotBlank() }
            } else {
                null
            }
            val cityName = names.first.ifBlank { nearest?.name.orEmpty() }
            val countryName = if (names.first.isNotBlank()) names.second else nearest?.country.orEmpty()

            mainHandler.post {
                val settings = SettingsStore.get(appContext)
                val callbackIsCurrent = requestGate.isCurrent(requestId)
                val gpsMode = settings.locationMode == SettingsStore.MODE_GPS
                if (gpsMode && writeOrder.shouldApply(writeId)) {
                    // The raw fix overwrites the names only when a fresh city name came back; when
                    // the geocoder went silent, the previously saved place name and country survive.
                    val writeCity = if (cityName.isNotBlank()) cityName else settings.cityName
                    val writeCountry = if (cityName.isNotBlank()) countryName else settings.countryName
                    // One atomic write of every field under the store's own lock, so a reader never
                    // sees half of a position.
                    settings.saveLocation(
                        mode = SettingsStore.MODE_GPS,
                        latitude = coordinates.latitude,
                        longitude = coordinates.longitude,
                        elevationMeters = coordinates.elevation,
                        cityName = writeCity,
                        countryName = writeCountry,
                        timezoneId = zoneId,
                        fixTime = System.currentTimeMillis()
                    )
                    writeOrder.markApplied(writeId)
                }
                if (!callbackIsCurrent || !gpsMode) {
                    onResult(null)
                    return@post
                }
                onResult(
                    Position(
                        coordinates = coordinates,
                        timezoneId = zoneId,
                        cityName = cityName.ifBlank { settings.cityName },
                        countryName = if (cityName.isNotBlank()) countryName else settings.countryName,
                        source = source
                    )
                )
            }
        }
    }

    /**
     * Geocoding is best-effort: AOSP without Play Services often has no geocoder backend, and that
     * must not throw on the alarm path.
     */
    private fun reverseGeocode(appContext: Context, coordinates: Coordinates): Pair<String, String> {
        if (!Geocoder.isPresent()) return "" to ""
        val lookup = geocodeExecutor.submit<Pair<String, String>> {
            runCatching {
                val list: List<Address>? = Geocoder(App.effectiveContext(appContext), App.locale())
                    .getFromLocation(coordinates.latitude, coordinates.longitude, 1)
                val address = list?.firstOrNull()
                if (address == null) {
                    "" to ""
                } else {
                    val city = LocationNamePolicy.cityName(
                        address.locality, address.subLocality, address.adminArea, address.featureName
                    )
                    city to (address.countryName ?: "")
                }
            }.getOrDefault("" to "")
        }
        return try {
            lookup.get(GEOCODE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (_: TimeoutException) {
            lookup.cancel(true)
            "" to ""
        } catch (_: Exception) {
            "" to ""
        }
    }

    private const val FIX_TIMEOUT_MS = 25_000L
    private const val GEOCODE_TIMEOUT_SECONDS = 5L
    private val MAX_CACHE_AGE: Duration = Duration.ofHours(12)
}
