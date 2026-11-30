package com.azangoo.adhan.data

/** The outcome of the newest still-pending location permission request. */
enum class LocationPermissionResult {
    CURRENT_GRANTED,
    CURRENT_DENIED,
    STALE
}

/**
 * Keeps a permission reply tied to the request that launched it.
 *
 * A newer [begin] replaces the older request, and [cancel] makes any later reply stale. A stale
 * reply never clears a newer pending request, so only the latest request can change UI or mode.
 */
class LocationPermissionRequestState {
    private var pendingId: Long? = null

    fun begin(id: Long) {
        pendingId = id
    }

    fun cancel() {
        pendingId = null
    }

    fun result(id: Long, granted: Boolean): LocationPermissionResult {
        if (pendingId != id) return LocationPermissionResult.STALE
        pendingId = null
        return if (granted) {
            LocationPermissionResult.CURRENT_GRANTED
        } else {
            LocationPermissionResult.CURRENT_DENIED
        }
    }
}
