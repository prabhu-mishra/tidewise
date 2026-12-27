package tidewise.core

import kotlin.test.Test
import kotlin.test.assertEquals

class RepeatTest {
    @Test
    fun theThirtyFirstUsesTheLastDayThenReturns() {
        val dates = generateSequence(day("2027-01-31")) { Repeat.monthly(31).nextAfter(it) }.take(4).map { it.toString() }
        assertEquals(listOf("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30"), dates.toList())
    }

    @Test
    fun leapYearsAndYearEnds() {
        assertEquals(day("2028-02-29"), Repeat.monthly(30).nextAfter(day("2028-01-30")))
        assertEquals(day("2027-01-15"), Repeat.monthly(15).nextAfter(day("2026-12-15")))
        assertEquals(day("2027-01-01"), Repeat.Daily.nextAfter(day("2026-12-31")))
    }

    @Test
    fun weeklyPicksTheNearestChosenDay() {
        val rule = Repeat.weekly(1, 3, 5)
        assertEquals(day("2026-12-28"), rule.nextAfter(SUNDAY))
        assertEquals(day("2026-12-30"), rule.nextAfter(day("2026-12-28")))
        assertEquals(day("2027-01-04"), rule.nextAfter(day("2027-01-01")))
    }
}
