package com.azangoo.adhan.data

import java.util.concurrent.atomic.AtomicLong

/** Tracks the newest location request so older asynchronous results can be rejected. */
class LocationRequestGate {
    private val latestRequest = AtomicLong()

    fun next(): Long = latestRequest.incrementAndGet()

    /** Keeps ids allocated before an Activity recreation below every newly allocated id. */
    fun advanceTo(id: Long) {
        latestRequest.updateAndGet { current -> maxOf(current, id) }
    }

    fun isCurrent(id: Long): Boolean = id == latestRequest.get()
}
