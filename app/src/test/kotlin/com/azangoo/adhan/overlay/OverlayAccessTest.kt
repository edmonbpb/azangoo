package com.azangoo.adhan.overlay

import com.azangoo.adhan.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the brand-specific autostart tour mapping in [OverlayAccess.autoStartHintsFor].
 *
 * [OverlayAccess.autoStartHintsFor] is pure over a manufacturer string, so these run on a plain JVM
 * (the returned resource ids are just integer constants; only `PermissionHealthActivity` resolves
 * them with a real `Context`).
 */
class OverlayAccessTest {

    @Test fun xiaomiRedmiAndPocoShareTheXiaomiTour() {
        for (brand in listOf("Xiaomi", "Xiaomi 220111", "Redmi Note 12", "POCO F5", "  xiaomi  ")) {
            val hints = OverlayAccess.autoStartHintsFor(brand)
            assertEquals("$brand should be treated as Xiaomi", R.string.autostart_brand_title, hints.brandLabelRes)
            assertTrue(
                "$brand should get the Xiaomi bullets",
                hints.hintRes.contains(R.string.autostart_hint_brand_xiaomi_1)
            )
        }
    }

    @Test fun samsungGetsTheSamsungTour() {
        val hints = OverlayAccess.autoStartHintsFor("samsung")
        assertEquals(R.string.autostart_brand_title, hints.brandLabelRes)
        assertTrue(hints.hintRes.contains(R.string.autostart_hint_brand_samsung_1))
        assertTrue(hints.hintRes.contains(R.string.autostart_hint_brand_samsung_2))
    }

    @Test fun huaweiAndHonorShareTheHuaweiTour() {
        for (brand in listOf("HUAWEI", "Huawei Nova", "honor", "HONOR 90")) {
            val hints = OverlayAccess.autoStartHintsFor(brand)
            assertTrue(
                "$brand should get the Huawei bullets",
                hints.hintRes.contains(R.string.autostart_hint_brand_huawei_1)
            )
        }
    }

    @Test fun oppoRealmeAndOnePlusShareTheOppoTour() {
        for (brand in listOf("OPPO", "Oppo Find", "realme", "Realme 11", "OnePlus", "ONEPLUS 12")) {
            val hints = OverlayAccess.autoStartHintsFor(brand)
            assertTrue(
                "$brand should get the Oppo bullets",
                hints.hintRes.contains(R.string.autostart_hint_brand_oppo_1)
            )
        }
    }

    @Test fun vivoAndIqooShareTheVivoTour() {
        for (brand in listOf("vivo", "VIVO X100", "iqoo", "iQOO 12")) {
            val hints = OverlayAccess.autoStartHintsFor(brand)
            assertTrue(
                "$brand should get the Vivo bullets",
                hints.hintRes.contains(R.string.autostart_hint_brand_vivo_1)
            )
        }
    }

    @Test fun unknownManufacturerFallsBackToTheGenericHints() {
        val hints = OverlayAccess.autoStartHintsFor("generic_device")
        assertEquals(4, hints.hintRes.size)
        // The four generic hints exactly - none of the brand bullets.
        assertTrue(hints.hintRes.contains(R.string.autostart_hint_security))
        assertTrue(hints.hintRes.contains(R.string.autostart_hint_battery))
        assertTrue(hints.hintRes.contains(R.string.autostart_hint_recent))
        assertTrue(hints.hintRes.contains(R.string.autostart_hint_optimisation))
        assertFalse(hints.hintRes.contains(R.string.autostart_hint_brand_xiaomi_1))
        assertFalse(hints.hintRes.contains(R.string.autostart_hint_brand_samsung_1))
        assertFalse(hints.hintRes.contains(R.string.autostart_hint_brand_huawei_1))
        assertFalse(hints.hintRes.contains(R.string.autostart_hint_brand_oppo_1))
        assertFalse(hints.hintRes.contains(R.string.autostart_hint_brand_vivo_1))
    }

    @Test fun blankManufacturerFallsBackToTheGenericHints() {
        val hints = OverlayAccess.autoStartHintsFor(" ")
        assertEquals(4, hints.hintRes.size)
        assertTrue(hints.hintRes.contains(R.string.autostart_hint_security))
    }
}
