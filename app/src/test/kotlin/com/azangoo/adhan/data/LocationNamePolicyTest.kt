package com.azangoo.adhan.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A location result may name the city, its district, its province, or only the returned feature.
 * Picking the wrong field leaves a broad province on screen instead of the nearby place the user
 * expected, so the precedence and blank handling stay pinned here.
 */
class LocationNamePolicyTest {
    @Test fun prefersLocality() {
        assertEquals("Tehran", LocationNamePolicy.cityName("Tehran", "District", "Province", "Feature"))
    }

    @Test fun trimsPaddedNonBlankInput() {
        assertEquals("Tehran", LocationNamePolicy.cityName("  Tehran  ", "District", "Province", "Feature"))
    }

    @Test fun fallsBackInOrder() {
        assertEquals("District", LocationNamePolicy.cityName(" ", "District", "Province", "Feature"))
        assertEquals("Province", LocationNamePolicy.cityName(null, null, "Province", "Feature"))
        assertEquals("Feature", LocationNamePolicy.cityName(null, null, null, "Feature"))
    }

    @Test fun blankReturnsEmpty() {
        assertEquals("", LocationNamePolicy.cityName(" ", null, "", "  "))
    }
}
