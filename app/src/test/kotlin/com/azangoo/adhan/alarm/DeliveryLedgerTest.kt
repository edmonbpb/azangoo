package com.azangoo.adhan.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeliveryLedgerTest {

    private val id = 4512

    @Test
    fun safetyNetSharingTheSameInstantIsRefused() {
        val ledger = DeliveryLedger()
        val key = DeliveryLedger.keyFor(id, 1_700_000_000_000L, "FAJR")
        assertTrue(ledger.claim(key, 100L))
        assertFalse(ledger.claim(key, 700_000L))
    }

    @Test
    fun reArmedInstantForTheSameIdIsAllowed() {
        val ledger = DeliveryLedger()
        assertTrue(ledger.claim(DeliveryLedger.keyFor(id, 1L, "FAJR"), 10L))
        // A snooze or a recompute moves the instant; the id is unchanged but must sound again.
        assertTrue(ledger.claim(DeliveryLedger.keyFor(id, 2L, "FAJR"), 20L))
    }

    @Test
    fun fallbackKeyIsStableAndEventScoped() {
        // No armed instant (older pending intents): the key falls back to the prayer name, and it
        // must still separate different events and different prayers.
        val a = DeliveryLedger.keyFor(id, 0L, "FAJR")
        assertEquals(a, DeliveryLedger.keyFor(id, 0L, "FAJR"))
        assertTrue(a != DeliveryLedger.keyFor(id, 0L, "ISHA"))
        assertTrue(a != DeliveryLedger.keyFor(id + 1, 0L, "FAJR"))
    }

    @Test
    fun oldEntriesAreTrimmedInsteadOfGrowingForever() {
        val ledger = DeliveryLedger(capacity = 3)
        for (i in 1..5) ledger.claim("k$i", i.toLong())
        // The two oldest should be gone, so they can be claimed again; the newest stays refused.
        assertTrue(ledger.claim("k1", 100L))
        assertTrue(ledger.claim("k2", 100L))
        assertFalse(ledger.claim("k5", 100L))
    }
}
