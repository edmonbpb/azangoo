package com.azangoo.adhan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoordsValidatorTest {
    @Test fun validTehran() { assertEquals(35.6892 to 51.3890, CoordsValidator.validate("35.6892", "51.3890")) }
    @Test fun boundariesOk() { assertTrue(CoordsValidator.validate("90", "180") != null); assertTrue(CoordsValidator.validate("-90", "-180") != null) }
    @Test fun outsideRejected() { assertNull(CoordsValidator.validate("90.1", "0")); assertNull(CoordsValidator.validate("0", "180.1")); assertNull(CoordsValidator.validate("-91", "0")) }
    @Test fun emptyAndTextRejected() { assertNull(CoordsValidator.validate("", "0")); assertNull(CoordsValidator.validate("abc", "0")); assertNull(CoordsValidator.validate("35", "")) }
    @Test fun commaAsDot() { assertEquals(35.5 to 51.5, CoordsValidator.validate("35,5", "51,5")) }
    @Test fun nanRejected() { assertFalse(CoordsValidator.validLatitude(Double.NaN)) }
}
