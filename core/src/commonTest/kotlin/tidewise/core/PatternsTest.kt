package tidewise.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PatternsTest {
    private fun energy(days: Int, value: (Int) -> Int) =
        PlannerState(energy = (0 until days).associate { SUNDAY.plusDays(-it) to value(it) }, lastDay = SUNDAY)

    @Test
    fun namesTheLowestDayAfterAWeek() {
        val found = energy(14) { if (it % 7 == 6) 20 else if (it % 7 == 0) 95 else 70 }.patterns(SUNDAY)
        assertEquals(1, found.lowest)
        assertEquals(7, found.highest)
        assertEquals(PATTERN_DAYS, found.days.size)
    }

    @Test
    fun saysNothingTooEarlyOrWhenEven() {
        assertNull(energy(6) { it * 15 }.patterns(SUNDAY).lowest)
        val even = energy(14) { 60 + it % 5 }.patterns(SUNDAY)
        assertTrue(even.enoughEntries)
        assertNull(even.lowest)
    }
}
