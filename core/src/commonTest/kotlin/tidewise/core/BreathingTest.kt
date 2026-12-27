package tidewise.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BreathingTest {
    @Test
    fun oneMinuteIsSixBreathsWithALongerWayOut() {
        assertEquals(60_000, ONE_MINUTE.sumOf { it.millis })
        assertEquals(6, ONE_MINUTE.count { it.inwards })
        assertTrue(ONE_MINUTE.first().inwards)
        for ((one, next) in ONE_MINUTE.zipWithNext()) assertTrue(one.inwards != next.inwards)
        assertEquals(setOf(4000), ONE_MINUTE.filter { it.inwards }.map { it.millis }.toSet())
        assertEquals(setOf(6000), ONE_MINUTE.filter { !it.inwards }.map { it.millis }.toSet())
    }
}
