package tidewise.core

import kotlinx.datetime.LocalTime
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlannerTest {
    private val monday = SUNDAY.plusDays(1)
    private fun timed(id: String) = task(id).copy(time = LocalTime(9, 0), fixed = true)

    @Test
    fun suggestionsBecomeRealWhenTheDayEnds() {
        val state = stateOf(task("a", 40), task("b", 60), energy = 10)
        val shown = state.suggestions(SUNDAY).getValue("b")
        val next = state.startDay(monday)
        assertEquals(shown, next.find("b")!!.date)
        assertEquals(monday, next.find("a")!!.date)
    }

    @Test
    fun missedAppointmentsAreShownNotMoved() {
        val next = stateOf(timed("dentist"), task("flexible")).startDay(monday)
        assertEquals(listOf("dentist"), next.missed(monday).map { it.id })
        assertEquals(SUNDAY, next.find("dentist")!!.date)
    }

    @Test
    fun finishedTasksKeepTheirDate() {
        val next = stateOf(task("a")).finish("a", SUNDAY).startDay(monday)
        assertEquals(SUNDAY, next.find("a")!!.date)
        assertTrue(next.missed(monday).isEmpty())
    }

    @Test
    fun aLongBreakBringsEverythingToToday() {
        val later = SUNDAY.plusDays(30)
        val next = stateOf(task("a", 40), task("b", 60), energy = 10).startDay(later)
        assertTrue(next.tasks.all { it.date == later })
    }

    @Test
    fun aClockSetBackChangesNothing() {
        val state = stateOf(task("a"))
        assertEquals(state, state.startDay(SUNDAY.plusDays(-1)))
    }

    @Test
    fun finishingARepeatCreatesTheNextOne() {
        val state = stateOf(task("water").copy(repeat = Repeat.Daily)).finish("water", SUNDAY, "next")
        assertEquals(monday, state.find("next")!!.date)
        assertEquals(1, state.tasks.count { !it.done })
        assertEquals(state, state.finish("water", SUNDAY, "again"))
    }

    @Test
    fun missedRepeatsDoNotPileUp() {
        val later = SUNDAY.plusDays(5)
        val state = stateOf(task("water").copy(repeat = Repeat.Daily)).startDay(later).finish("water", later, "next")
        assertEquals(later.plusDays(1), state.find("next")!!.date)
        assertEquals(2, state.tasks.size)
    }

    @Test
    fun aMissedRepeatingAppointmentMovesToItsNextDate() {
        val standup = timed("standup").copy(date = monday, scheduled = monday, repeat = Repeat.weekly(1))
        val state = stateOf(standup, today = monday).startDay(monday.plusDays(1))
        assertEquals(monday.plusDays(7), state.find("standup")!!.date)
        assertTrue(state.missed(monday.plusDays(1)).isEmpty())
    }

    @Test
    fun movingOneOccurrenceKeepsTheSchedule() {
        val gym = task("gym", date = monday).copy(repeat = Repeat.weekly(1))
        val state = stateOf(gym).moveTo("gym", monday.plusDays(2), SUNDAY).finish("gym", monday.plusDays(2), "next")
        assertEquals(monday.plusDays(7), state.find("next")!!.date)
    }

    @Test
    fun finishingEarlyDoesNotRepeatTheSameDate() {
        val gym = task("gym", date = monday).copy(repeat = Repeat.weekly(1))
        assertEquals(monday.plusDays(7), stateOf(gym).finish("gym", SUNDAY, "next").find("next")!!.date)
    }

    @Test
    fun undoRemovesAnUntouchedNextOne() {
        val state = stateOf(task("water").copy(repeat = Repeat.Daily))
        assertEquals(state, state.finish("water", SUNDAY, "next").unfinish("water"))
    }

    @Test
    fun undoKeepsAChangedNextOne() {
        val done = stateOf(task("water").copy(repeat = Repeat.Daily)).finish("water", SUNDAY, "next")
        val state = done.update(done.find("next")!!.copy(title = "Changed")).unfinish("water")
        assertEquals("Changed", state.find("next")!!.title)
        assertNull(state.find("water")!!.repeat)
    }

    @Test
    fun skipMovesOnWithoutFinishing() {
        val state = stateOf(task("water").copy(repeat = Repeat.Daily)).skip("water", SUNDAY)
        assertEquals(monday, state.find("water")!!.date)
        assertEquals(1, state.tasks.size)
    }

    @Test
    fun noTaskIsEverLost() {
        repeat(200) { seed ->
            val random = Random(seed)
            var today = SUNDAY
            val tasks = (1..20).map { n ->
                task("t$n", random.nextInt(5, 200), SUNDAY.plusDays(random.nextInt(0, 6)), random.nextBoolean())
                    .let { if (random.nextInt(4) == 0) it.copy(time = LocalTime(9, 0), fixed = true) else it }
                    .let { if (random.nextInt(5) == 0) it.copy(repeat = Repeat.weekly(random.nextInt(1, 8))) else it }
            }
            var state = stateOf(*tasks.toTypedArray())
            repeat(60) {
                state = when (random.nextInt(5)) {
                    0 -> { today = today.plusDays(random.nextInt(1, 5)); state.startDay(today) }
                    1 -> state.finish(state.tasks.random(random).id, today)
                    2 -> state.unfinish(tasks.random(random).id)
                    else -> state.setEnergy(today, random.nextInt(0, 101))
                }
                assertTrue(state.tasks.map { it.id }.containsAll(tasks.map { it.id }), "seed $seed")
                assertEquals(state.tasks.size, state.tasks.distinctBy { it.id }.size, "seed $seed")
            }
        }
    }
}
