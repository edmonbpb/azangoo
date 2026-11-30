package com.azangoo.adhan.data

import java.util.concurrent.atomic.AtomicLong

/**
 * Orders shared location writes without tying them to any one caller's callback lifetime.
 * A newer request blocks an older write only after the newer write has actually been applied.
 */
class LocationWriteOrder {
    private val nextId = AtomicLong()
    private val latestApplied = AtomicLong()

    fun begin(): Long = nextId.incrementAndGet()

    fun shouldApply(id: Long): Boolean = id > latestApplied.get()

    fun markApplied(id: Long) {
        latestApplied.updateAndGet { current -> maxOf(current, id) }
    }
}
