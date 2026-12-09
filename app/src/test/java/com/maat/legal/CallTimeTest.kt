package com.maat.legal.calls

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * عدّاد مدة المكالمة: الشكل اللي بيتعرض، والحالات الطرفية. مافيهوش أندرويد، فبيتجرّب على طول.
 * The call length counter: the shape that is shown and the edge cases. Nothing Android in it, so it
 * runs as it is.
 */
class CallTimeTest {

    @Test
    fun secondsBecomeMinutesAndSeconds() {
        assertEquals("0:00", CallTime.format(0))
        assertEquals("0:07", CallTime.format(7))
        assertEquals("1:00", CallTime.format(60))
        assertEquals("12:05", CallTime.format(725))
    }

    @Test
    fun anHourGetsItsOwnPart() {
        assertEquals("1:00:00", CallTime.format(3600))
        assertEquals("2:03:04", CallTime.format(7384))
    }

    @Test
    fun aNegativeCountIsZeroNotMinus() {
        assertEquals("0:00", CallTime.format(-5))
    }
}
