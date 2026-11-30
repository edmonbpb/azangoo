package com.azangoo.adhan.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LocationPermissionRequestStateTest {
    @Test fun currentGrantIsConsumed() {
        val state = LocationPermissionRequestState()
        state.begin(1L)

        assertEquals(LocationPermissionResult.CURRENT_GRANTED, state.result(1L, granted = true))
        assertEquals(LocationPermissionResult.STALE, state.result(1L, granted = true))
    }

    @Test fun currentDenialIsConsumed() {
        val state = LocationPermissionRequestState()
        state.begin(1L)

        assertEquals(LocationPermissionResult.CURRENT_DENIED, state.result(1L, granted = false))
        assertEquals(LocationPermissionResult.STALE, state.result(1L, granted = false))
    }

    @Test fun cancelledRequestCannotGrantOrDeny() {
        val state = LocationPermissionRequestState()
        state.begin(1L)
        state.cancel()

        assertEquals(LocationPermissionResult.STALE, state.result(1L, granted = true))
        assertEquals(LocationPermissionResult.STALE, state.result(1L, granted = false))
    }

    @Test fun newerRequestSupersedesOlderReply() {
        val state = LocationPermissionRequestState()
        state.begin(1L)
        state.begin(2L)

        assertEquals(LocationPermissionResult.STALE, state.result(1L, granted = true))
        assertEquals(LocationPermissionResult.CURRENT_DENIED, state.result(2L, granted = false))
        assertEquals(LocationPermissionResult.STALE, state.result(1L, granted = false))
    }
}
