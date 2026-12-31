package com.vknxworks.filesctrl.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NumberTextTest {
    @Test fun onlyAWholeNumberInTheRangeCounts() {
        assertEquals(15, typedNumber("15", 2..120))
        assertEquals(15, typedNumber(" 15 ", 2..120))
        assertEquals(0, typedNumber("0", 0..65535))
        for (t in listOf("1.5", "1,5", "1", "121", "99999999999", "-5", "+5", "ten", "1 5")) {
            assertNull(t, typedNumber(t, 2..120))
            assertTrue(t, numberWrong(t, 2..120))
        }
    }

    @Test fun anEmptyFieldIsNotWrong() {
        for (t in listOf("", "  ")) {
            assertNull(typedNumber(t, 2..120))
            assertFalse(numberWrong(t, 2..120))
        }
    }

    @Test fun theReasonIsTold() {
        assertEquals(NumberFault.NOT_WHOLE, numberFault("1.5", 2..120))
        assertEquals(NumberFault.NOT_WHOLE, numberFault("12,75", 2..120))
        assertEquals(NumberFault.NOT_A_NUMBER, numberFault("ten", 2..120))
        assertEquals(NumberFault.NOT_A_NUMBER, numberFault(".", 2..120))
        assertEquals(NumberFault.OUT_OF_RANGE, numberFault("1", 2..120))
        assertEquals(NumberFault.OUT_OF_RANGE, numberFault("99999999999", 2..120))
        assertNull(numberFault("", 2..120))
        assertNull(numberFault("15", 2..120))
    }
}
