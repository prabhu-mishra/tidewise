package tidewise.core

import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SuggestTest {
    private val busy = arrayOf(
        task("a", 10), task("b", 30), task("c", 120, important = true), task("d", 60), task("e", 45), task("f", 90),
    )

    @Test
    fun levelsChangeAtTheirLimits() {
        assertEquals(
            listOf(Level.LOW, Level.LOW, Level.MEDIUM, Level.MEDIUM, Level.HIGH, Level.HIGH),
            listOf(0, 34, 35, 69, 70, 100).map(::levelOf),
        )
    }

    @Test
    fun highEnergyMovesNothing() = assertTrue(stateOf(*busy, energy = 70).suggestions(SUNDAY).isEmpty())

    @Test
    fun mediumKeepsImportantFirstWithinBudget() {
        val moved = stateOf(*busy, energy = 50).suggestions(SUNDAY).keys
        assertEquals(setOf("d", "e", "f"), moved)
    }

    @Test
    fun lowKeepsAVerySmallDay() {
        val moved = stateOf(*busy, energy = 15).suggestions(SUNDAY).keys
        assertEquals(setOf("c", "d", "e", "f"), moved)
    }

    @Test
    fun raisingEnergyRestoresEverything() {
        val start = stateOf(*busy)
        val back = start.setEnergy(SUNDAY, 15).setEnergy(SUNDAY, 100)
        assertEquals(start.tasks, back.tasks)
        assertTrue(back.suggestions(SUNDAY).isEmpty())
    }

    @Test
    fun timedTasksStayPut() {
        val doctor = task("doctor", 60).copy(time = LocalTime(15, 0), fixed = true)
        assertTrue("doctor" !in stateOf(doctor, *busy, energy = 5).suggestions(SUNDAY))
        assertTrue(readTask("doctor 3pm 1h", SUNDAY)!!.fixed)
    }

    @Test
    fun keepTodayPins() {
        val state = stateOf(*busy, energy = 5)
        assertTrue("f" in state.suggestions(SUNDAY))
        assertTrue("f" !in state.keepToday("f", SUNDAY).suggestions(SUNDAY))
    }

    @Test
    fun oneBigTaskStaysWhenNothingElseDoes() {
        assertEquals(setOf("y"), stateOf(task("x", 120), task("y", 240), energy = 5).suggestions(SUNDAY).keys)
    }

    @Test
    fun finishedTasksUseTheBudget() {
        val state = stateOf(task("a", 40).copy(done = true), task("b", 30), energy = 10)
        assertEquals(setOf("b"), state.suggestions(SUNDAY).keys)
    }

    @Test
    fun movedTasksGoToTheLeastBusyDay() {
        val full = (1..4).filter { it != 3 }.map { task("busy$it", 300, SUNDAY.plusDays(it)) }
        val state = stateOf(task("a", 40), task("b", 60), *full.toTypedArray(), energy = 10)
        assertEquals(mapOf("b" to SUNDAY.plusDays(3)), state.suggestions(SUNDAY))
    }

    @Test
    fun loweringTheTideFurtherOnlyMovesMoreTasks() {
        val many = (1..30).map { task("t$it", 5 + it * 7 % 90, SUNDAY, important = it % 5 == 0) } + (1..4).map { task("d$it", 20 * it, SUNDAY.plusDays(it)) }
        val middle = stateOf(*many.toTypedArray(), energy = 50).suggestions(SUNDAY)
        val low = stateOf(*many.toTypedArray(), energy = 15).suggestions(SUNDAY)
        assertTrue(low.size > middle.size)
        for ((id, day) in middle) if (id in low) assertEquals(day, low[id])
        val same = middle.keys.filter { it in low }
        assertEquals(same, low.keys.take(same.size))
    }

    @Test
    fun movedTasksLandInTheNextFourDays() {
        val many = (1..100).map { task("t$it", 5 + it) }.toTypedArray()
        val days = stateOf(*many, energy = 0).suggestions(SUNDAY).values.toSet()
        assertEquals((1..4).map(SUNDAY::plusDays).toSet(), days)
    }
}
