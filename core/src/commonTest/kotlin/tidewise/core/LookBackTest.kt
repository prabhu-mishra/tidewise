package tidewise.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class LookBackTest {
    private val monday = LocalDate(2026, 12, 21)
    private val empty = PlannerState(lastDay = monday)
    private fun day(n: Int) = monday.plusDays(n)

    @Test
    fun aTaskStandsOnTheDayItWasFinished() {
        val state = empty.add(Task("a", "Taxes", day(5))).add(Task("b", "Still open", day(1))).finish("a", day(1)).setEnergy(day(1), 40)
        val days = state.lookBack(day(6)).days
        assertEquals((0..6).map(::day), days.map { it.date })
        assertEquals(DayLog(day(1), 40, listOf("Taxes")), days[1])
        assertTrue(days.filter { it.date != day(1) }.all { it.done.isEmpty() && it.tide == null })
        assertTrue(state.lookBack(day(7)).empty, "The next week has nothing yet")
    }

    @Test
    fun itAddsUpOnlyThisWeek() {
        val state = empty.saveHabit(Habit("h", "Read", done = setOf(day(-1), day(0), day(3), day(7)))).saveHabit(Habit("i", "Sing"))
            .saveWorkout(Workout("w", "Swim", day(2), 45, done = true)).saveWorkout(Workout("x", "Run", day(3), 60))
            .changeCare(day(2)) { it.copy(moved = 30, focused = 25, sleep = Sleep.GOOD, mood = Mood.DOWN) }
            .changeCare(day(4)) { it.copy(focused = 25, sleep = Sleep.BAD, mood = Mood.BRIGHT) }.changeCare(day(7)) { it.copy(moved = 500) }
        val week = state.lookBack(day(0))
        assertEquals(listOf("Read" to 2), week.habits)
        assertEquals(75, week.moved)
        assertEquals(50, week.focused)
        assertEquals(1, week.goodNights)
        assertEquals(1, week.brightDays)
        assertEquals(listOf("Swim"), week.days[2].done)
        assertTrue(week.days[3].done.isEmpty(), "Planned, but not done")
    }

    @Test
    fun whatIsTurnedOffIsLeftOut() {
        val state = empty.saveHabit(Habit("h", "Read", done = setOf(day(0)))).saveWorkout(Workout("w", "Swim", day(2), 45, done = true))
            .changeCare(day(2)) { it.copy(moved = 30, sleep = Sleep.GOOD, mood = Mood.BRIGHT) }
        assertFalse(state.lookBack(monday).empty)
        assertTrue(state.copy(settings = Settings(places = setOf(Place.LOGBOOK), care = emptySet())).lookBack(monday).empty)
        assertEquals(30, state.copy(settings = Settings(parts = emptySet())).lookBack(monday).moved)
    }

    @Test
    fun theFirstWeekIsTheOneWithAnythingInIt() {
        assertEquals(monday, empty.firstWeek(day(6)))
        assertEquals(LocalDate(2026, 11, 30), empty.setEnergy(LocalDate(2026, 12, 3), 50).firstWeek(day(6)))
        assertEquals(LocalDate(2026, 11, 30), empty.writeWeek(LocalDate(2026, 12, 3), "Good").firstWeek(day(6)))
        assertEquals(monday, empty.saveWorkout(Workout("w", "Swim", day(9), 45, done = true)).firstWeek(day(6)))
    }

    @Test
    fun oneTextForEachWeek() {
        val state = empty.writeWeek(day(6), "Soup").writeWeek(day(7), "Snow").writeWeek(day(0), "Soup and bread")
        assertEquals(mapOf(day(0) to "Soup and bread", day(7) to "Snow"), state.weeks)
        assertEquals(setOf(day(7)), state.writeWeek(day(3), " ").weeks.keys)
    }
}
