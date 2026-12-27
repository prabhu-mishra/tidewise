package tidewise.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TimeLeftTest {
    private fun left(stretch: Stretch, at: String) = timeLeft(stretch, LocalDateTime.parse(at)).run { listOf(months, days, hours, minutes, seconds) }

    @Test
    fun aMondayInDecember() {
        val now = "2026-12-28T10:00:00"
        assertEquals(listOf(0, 3, 14, 0, 0), left(Stretch.YEAR, now))
        assertEquals(listOf(0, 3, 14, 0, 0), left(Stretch.MONTH, now))
        assertEquals(listOf(0, 6, 14, 0, 0), left(Stretch.WEEK, now))
        assertEquals(listOf(0, 0, 14, 0, 0), left(Stretch.DAY, now))
        assertEquals(listOf(0, 0, 13, 54, 51), left(Stretch.DAY, "2026-12-28T10:05:09"))
    }

    @Test
    fun theEndOfALongMonth() {
        assertEquals(listOf(4, 0, 6, 0, 0), left(Stretch.YEAR, "2026-08-31T18:00:00"))
        assertEquals(listOf(0, 0, 6, 0, 0), left(Stretch.MONTH, "2026-08-31T18:00:00"))
        assertEquals(listOf(11, 1, 6, 0, 0), left(Stretch.YEAR, "2026-01-30T18:00:00"))
        assertEquals(listOf(0, 1, 6, 0, 0), left(Stretch.MONTH, "2028-02-28T18:00:00"), "A leap year")
        assertEquals(listOf(0, 0, 6, 0, 0), left(Stretch.MONTH, "2026-02-28T18:00:00"))
    }

    @Test
    fun theLastSecondAndMidnight() {
        for (stretch in listOf(Stretch.YEAR, Stretch.MONTH, Stretch.DAY)) assertEquals(listOf(0, 0, 0, 0, 1), left(stretch, "2026-12-31T23:59:59"))
        assertEquals(listOf(0, 0, 0, 0, 1), left(Stretch.WEEK, "2026-12-27T23:59:59"), "Sunday night")
        assertEquals(listOf(12, 0, 0, 0, 0), left(Stretch.YEAR, "2027-01-01T00:00:00"))
        assertEquals(listOf(0, 7, 0, 0, 0), left(Stretch.WEEK, "2026-12-28T00:00:00"))
        assertEquals(listOf(0, 0, 24, 0, 0), left(Stretch.DAY, "2026-12-28T00:00:00"))
        assertEquals(1f, timeLeft(Stretch.YEAR, LocalDateTime.parse("2027-01-01T00:00:00")).part)
    }

    /** Counts back up from what is left, on every day of four years. */
    @Test
    fun itAlwaysAddsUp() {
        var date = LocalDate(2026, 1, 1)
        while (date.year < 2030) {
            for (stretch in listOf(Stretch.YEAR, Stretch.MONTH, Stretch.WEEK)) {
                val left = timeLeft(stretch, LocalDateTime(date, LocalTime(23, 0)))
                val end = date.plusDays(1).plusMonths(left.months).plusDays(left.days)
                assertEquals(when (stretch) { Stretch.YEAR -> LocalDate(date.year + 1, 1, 1); Stretch.MONTH -> date.firstOfMonth().plusMonths(1); else -> weekOf(date).last().plusDays(1) }, end, "$stretch on $date")
                assertTrue(left.hours == 1 && left.days in 0..30 && left.part > 0f && left.part < 1f)
            }
            date = date.plusDays(1)
        }
    }
}
