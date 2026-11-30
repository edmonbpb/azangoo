package com.azangoo.adhan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationRequestGateTest {
    @Test fun newerRequestMakesOlderTokenStale() {
        val gate = LocationRequestGate()
        val older = gate.next()
        assertTrue(gate.isCurrent(older))

        val newest = gate.next()

        assertFalse(gate.isCurrent(older))
        assertTrue(gate.isCurrent(newest))
    }

    @Test fun independentGatesDoNotInvalidateEachOther() {
        val settingsGate = LocationRequestGate()
        val pickerGate = LocationRequestGate()
        val settingsRequest = settingsGate.next()
        val pickerRequest = pickerGate.next()

        pickerGate.next()

        assertTrue(settingsGate.isCurrent(settingsRequest))
        assertFalse(pickerGate.isCurrent(pickerRequest))
    }

    @Test fun restoredIdsStayBelowNewRequests() {
        val gate = LocationRequestGate()

        gate.advanceTo(7L)

        assertEquals(8L, gate.next())
    }
}
