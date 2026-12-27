package tidewise.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BirthdayTest {
    private val today = LocalDate(2026, 12, 28)
    private val anna = Birthday("a", "Anna", 1, 5, 2007)
    private val empty = PlannerState(lastDay = today, settings = Settings(places = Place.entries.toSet()))

    @Test
    fun comesOverTheEndOfTheYear() {
        assertEquals(LocalDate(2027, 1, 5), anna.nextFrom(today))
        assertEquals(20, anna.ageOn(anna.nextFrom(today)))
        assertNull(anna.copy(year = null).ageOn(today))
        assertNull(anna.copy(year = 2027).ageOn(LocalDate(2027, 1, 5)))
        val state = empty.saveBirthday(anna).saveBirthday(Birthday("b", "Bob", 12, 28)).saveBirthday(Birthday("c", "Cem", 1, 28))
        assertEquals(listOf("b", "a"), state.birthdaysComing(today).map { it.second.id }, "Today counts, and 31 days ahead does not")
        assertEquals(listOf(LocalDate(2027, 1, 5)), state.calendar(monthOf(LocalDate(2027, 1, 1)), today).filter { day -> day.birthdays.any { it.id == "a" } }.map { it.date })
    }

    @Test
    fun aLeapDayComesEveryYear() {
        val leap = Birthday("l", "Lea", 2, 29)
        assertEquals(listOf(28, 29), listOf(2027, 2028).map { leap.inYear(it).day })
        assertEquals(LocalDate(2028, 2, 29), leap.nextFrom(LocalDate(2027, 3, 1)))
        assertEquals(1, empty.saveBirthday(leap).birthdaysOn(LocalDate(2027, 2, 28)).size)
        assertTrue(isDayOfYear(2, 29) && !isDayOfYear(2, 30) && !isDayOfYear(13, 1) && !isDayOfYear(4, 31))
    }

    private fun PlannerState.told(at: String) = dayReminders(LocalDateTime.parse(at))

    @Test
    fun remindsOnceAWeekBefore() {
        val state = empty.saveBirthday(anna.copy(before = 7))
        assertTrue(state.told("2026-12-28T12:00").isEmpty())
        assertTrue(state.told("2026-12-29T08:59").isEmpty())
        val told = state.told("2026-12-29T09:00").single()
        assertEquals(LocalDate(2027, 1, 5), told.date)
        assertEquals(1, state.told("2027-01-04T10:00").size, "The computer was off until now")
        assertTrue(state.told("2027-01-06T10:00").isEmpty())
        val after = state.afterTelling(told, day("2026-12-29"))
        assertTrue(after.told("2026-12-29T09:01").isEmpty() && after.told("2027-01-05T09:00").isEmpty())
        assertEquals(1, after.told("2027-12-29T09:00").size, "The next year")
    }

    @Test
    fun aBillRemindsTheDayBeforeAndOnTheDay() {
        val state = empty.saveBill(Bill("r", "Rent", 100, day("2027-01-01")))
        assertTrue(state.told("2026-12-30T12:00").isEmpty())
        val eve = state.afterTelling(state.told("2026-12-31T09:00").single(), day("2026-12-31"))
        assertTrue(eve.told("2026-12-31T20:00").isEmpty())
        val done = eve.afterTelling(eve.told("2027-01-01T09:00").single(), day("2027-01-01"))
        assertTrue(done.told("2027-01-01T21:00").isEmpty() && done.told("2027-01-02T09:00").isEmpty())
        val late = state.told("2027-01-08T09:00").single()
        assertTrue(state.afterTelling(late, day("2027-01-08")).told("2027-01-09T09:00").isEmpty(), "Only once when it is late")
        assertEquals(1, done.payBill("r", day("2027-01-02"), "p").told("2027-01-31T09:00").size, "The next month")
    }

    @Test
    fun aBillIsQuietWhenItsPartIsOff() {
        val state = empty.saveBill(Bill("r", "Rent", 100, today))
        assertEquals(1, state.told("2026-12-28T09:00").size)
        for (settings in listOf(Settings(), state.settings.copy(home = setOf(HomePart.SHOPPING)), state.settings.copy(reminders = false)))
            assertTrue(state.copy(settings = settings).told("2026-12-28T09:00").isEmpty())
    }
}
