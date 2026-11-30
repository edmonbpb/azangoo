package com.azangoo.adhan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationWriteOrderTest {
    @Test fun newerWriteWinsWhenIndependentCallersCompleteOutOfOrder() {
        val order = LocationWriteOrder()
        val olderCaller = order.begin()
        val newerCaller = order.begin()
        val writes = mutableListOf<Long>()
        val callbacks = mutableListOf<Long>()

        fun complete(id: Long) {
            if (order.shouldApply(id)) {
                writes.add(id)
                order.markApplied(id)
            }
            callbacks.add(id)
        }

        complete(newerCaller)
        complete(olderCaller)

        assertEquals(listOf(newerCaller, olderCaller), callbacks)
        assertEquals(listOf(newerCaller), writes)
        assertFalse(order.shouldApply(olderCaller))
    }

    @Test fun failedNewerRequestLeavesOlderValidResultApplicable() {
        val order = LocationWriteOrder()
        val olderCaller = order.begin()
        val newerCaller = order.begin()
        val writes = mutableListOf<Long>()

        assertTrue(newerCaller > olderCaller)
        // The newer caller fails before writing, so it never marks its id as applied.
        assertTrue(order.shouldApply(olderCaller))
        if (order.shouldApply(olderCaller)) {
            writes.add(olderCaller)
            order.markApplied(olderCaller)
        }

        assertEquals(listOf(olderCaller), writes)
        assertFalse(order.shouldApply(olderCaller))
    }
}
