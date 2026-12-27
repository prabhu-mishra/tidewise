package tidewise.core

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MonthTest {
    private val today = LocalDate(2026, 12, 30)
    private val empty = PlannerState(lastDay = today)
    private fun day(text: String) = LocalDate.parse(text)

    @Test
    fun aMonthIsShownInWholeWeeks() {
        assertEquals(28, monthOf(day("2027-02-10")).size)
        assertEquals(42, monthOf(day("2026-08-31")).size)
        val december = monthOf(today)
        assertEquals(listOf(35, day("2026-11-30"), day("2027-01-03")), listOf(december.size, december.first(), december.last()))
        assertEquals(day("2027-01-01"), today.firstOfMonth().plusMonths(1))
        assertEquals(day("2028-02-29"), monthOf(day("2028-02-01"))[29])
        for (n in 0..60) monthOf(day("2026-01-01").plusMonths(n)).let { days ->
            assertTrue(days.size % 7 == 0 && days.zipWithNext().all { (a, b) -> a.plusDays(1) == b })
        }
    }

    private fun PlannerState.on(date: String) = calendar(monthOf(LocalDate.parse(date)), today).first { it.date == LocalDate.parse(date) }
    private fun CalendarDay.names() = tasks.map { it.title } to coming.map { it.title }

    @Test
    fun aRepeatIsOneTaskAndFainterAfterIt() {
        val standup = Task("s", "Standup", day("2027-01-04"), repeat = Repeat.weekly(1))
        val state = empty.add(standup)
        assertEquals(listOf("Standup") to emptyList(), state.on("2027-01-04").names())
        assertEquals(emptyList<String>() to listOf("Standup"), state.on("2027-01-11").names())
        assertEquals(emptyList<String>() to emptyList<String>(), state.on("2027-01-12").names())
        val missed = empty.copy(tasks = listOf(standup.copy(date = day("2026-12-28"), scheduled = day("2026-12-28"))))
        assertEquals(listOf("Standup") to emptyList(), missed.on("2026-12-28").names())
        assertEquals(emptyList<String>() to listOf("Standup"), missed.on("2027-01-04").names())
        val rent = empty.add(Task("r", "Rent", day("2026-12-31"), repeat = Repeat.monthly(31)))
        assertEquals(listOf("Rent"), rent.on("2027-02-28").coming.map { it.title })
    }

    @Test
    fun whatIsFinishedNextIsWhatWasPromised() {
        val state = empty.add(Task("s", "Water the plants", today, repeat = Repeat.Daily))
        val promised = state.calendar(monthOf(today), today).first { it.coming.isNotEmpty() }.date
        assertEquals(promised, state.finish("s", today, "next").find("next")!!.date)
    }

    @Test
    fun aTaskStandsWhereTodayShowsIt() {
        val state = empty.copy(tasks = listOf(
            Task("a", "Late", today, time = kotlinx.datetime.LocalTime(18, 0)), Task("b", "Any time", today, minutes = 10),
            Task("c", "Early", today, time = kotlinx.datetime.LocalTime(9, 0)), Task("d", "Long", today, minutes = 300),
            Task("e", "Done", day("2026-12-20"), done = true, doneOn = day("2026-12-22")),
        )).setEnergy(today, 10)
        assertEquals(listOf("Early", "Late"), state.on("2026-12-30").tasks.map { it.title }.take(2))
        val moved = state.suggestions(today).getValue("d")
        assertTrue(state.calendar(monthOf(moved), today).first { it.date == moved }.tasks.any { it.id == "d" })
        assertEquals(listOf("Done"), state.on("2026-12-22").tasks.map { it.title })
        assertEquals(state.tasks.size, state.calendar((-20..20).map(today::plusDays), today).sumOf { it.tasks.size })
    }
}
