package tidewise.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VoyageTest {
    private fun read(line: String, id: String) = readTask(line, SUNDAY, id)!!
    private fun with(vararg lines: String, energy: Int = 100) =
        lines.foldIndexed(PlannerState(lastDay = SUNDAY, energy = mapOf(SUNDAY to energy))) { i, state, line -> state.add(read(line, "t$i")) }

    @Test
    fun heavierTasksSailFurtherAndLowDaysHaveATailwind() {
        fun sailed(energy: Int) = listOf("a 10 min", "b 30 min", "c 2h").map { with(it, energy = energy).finish("t0", SUNDAY).sailed }
        assertEquals(listOf(1, 2, 3), sailed(100))
        assertEquals(listOf(1, 2, 3), sailed(50))
        assertEquals(listOf(2, 2, 3), sailed(10))
    }

    @Test
    fun takingBackReturnsOnlyWhatThatTaskSailed() {
        val both = with("a 10 min", "b 2h", energy = 10).finish("t0", SUNDAY).finish("t1", SUNDAY)
        assertEquals(5, both.sailed)
        // The tide has changed since, but the task still gives back the same distance.
        assertEquals(3, both.setEnergy(SUNDAY, 100).unfinish("t0").sailed)
        assertEquals(both.sailed, both.unfinish("t0").finish("t0", SUNDAY).sailed)
    }

    @Test
    fun timeAndDeletingNeverTakeAnythingAway() {
        val state = with("a 2h", "b").finish("t0", SUNDAY)
        assertEquals(3, state.remove("t0").sailed)
        assertEquals(3, state.startDay(SUNDAY.plusDays(60)).sailed)
    }

    @Test
    fun aRepeatingTaskSailsEachTimeAndCanBeTakenBack() {
        val once = with("walk every day 10 min").finish("t0", SUNDAY, "n1")
        assertEquals(0, once.find("n1")!!.sailed)
        assertEquals(2, once.finish("n1", SUNDAY.plusDays(1), "n2").sailed)
        assertEquals(with("walk every day 10 min"), once.unfinish("t0"))
    }

    @Test
    fun islandsAreFoundInOrderAndTheirGiftIsPutOn() {
        assertEquals(Voyage(emptyList(), Island.PEBBLE_COVE, 0.5f), stateOf().copy(sailed = 3).voyage())
        val near = with("a 2h").copy(sailed = 4)
        val there = near.finish("t0", SUNDAY)
        assertEquals(listOf(Island.PEBBLE_COVE), there.voyage().found)
        assertEquals(setOf(Gift.SCARF), there.gifts())
        assertTrue(there.takeOff(Gift.SCARF).gifts().isEmpty())
        assertTrue(there.unfinish("t0").gifts().isEmpty())
        assertNull(stateOf().copy(sailed = 5000).voyage().next)
        assertEquals(12, stateOf().copy(sailed = 5000).voyage().found.size)
        assertEquals(Island.entries.map { it.at }.sorted(), Island.entries.map { it.at })
        assertEquals(Gift.entries.toSet(), Island.entries.map { it.gift }.toSet())
    }

    @Test
    fun onlyOneGiftFitsInEachPlace() {
        val state = stateOf().copy(sailed = 5000).wear(Gift.FLOWER).wear(Gift.SCARF).wear(Gift.CAPTAIN)
        assertEquals(setOf(Gift.SCARF, Gift.CAPTAIN), state.gifts())
    }

    @Test
    fun anOlderFileKeepsEverythingAndCountsWhatWasFinished() {
        val now = with("a 2h", "b 10 min", "c 2h", energy = 10).finish("t0", SUNDAY).finish("t1", SUNDAY)
        val old = encodeState(now.copy(version = 3)).replace(Regex(",\\s*\"sailed\": \\d+"), "")
        assertTrue("sailed" !in old)
        val read = assertIs<Decoded.Ok>(decodeState(old))
        assertEquals(3, read.version)
        assertEquals(now.tasks, read.state.tasks)
        assertEquals(5, read.state.sailed)
        assertEquals(read.state, assertIs<Decoded.Ok>(decodeState(encodeState(read.state))).state)
    }

    @Test
    fun aFileFromBeforeTheSkyKeepsEverything() {
        val now = with("a 2h", "b 10 min", energy = 10).finish("t0", SUNDAY)
        val old = encodeState(now.copy(version = 4)).replace(Regex(",\\s*\"skyFollowsClock\": \\w+"), "")
        assertTrue("skyFollowsClock" !in old)
        val read = assertIs<Decoded.Ok>(decodeState(old))
        assertEquals(4, read.version)
        assertEquals(now.tasks, read.state.tasks)
        assertEquals(now.settings, read.state.settings)
        assertTrue(read.state.settings.skyFollowsClock)
    }

    @Test
    fun stepsAreTickedOneByOneAndStartAgainNextTime() {
        val state = stateOf(read("clean every week", "t").copy(steps = listOf(Step("Sink"), Step("Floor"))))
        val one = state.toggleStep("t", 1)
        assertEquals(listOf(false, true), one.find("t")!!.steps.map { it.done })
        assertEquals(state, one.toggleStep("t", 1))
        val next = one.finish("t", SUNDAY, "n")
        assertEquals(listOf(true, false), listOf(next.find("t")!!.steps.any { it.done }, next.find("n")!!.steps.any { it.done }))
        assertEquals(one, next.unfinish("t"))
    }

    @Test
    fun aBottleWaitsForItsDay() {
        val state = stateOf().throwBottle("  Hello  ", SUNDAY, SUNDAY.plusDays(7), "b")
        assertEquals("Hello", state.bottles.single().text)
        assertTrue(state.washedUp(SUNDAY.plusDays(6)).isEmpty())
        assertEquals(1, state.washedUp(SUNDAY.plusDays(30)).size)
        assertTrue(state.openBottle("b").washedUp(SUNDAY.plusDays(30)).isEmpty())
        assertEquals(1, state.openBottle("b").bottles.size)
        assertEquals(stateOf(), stateOf().throwBottle("  ", SUNDAY, SUNDAY))
        assertEquals(SUNDAY.plusDays(1), stateOf().throwBottle("x", SUNDAY, SUNDAY).bottles.single().opens)
        assertEquals(state, assertIs<Decoded.Ok>(decodeState(encodeState(state))).state)
    }

    @Test
    fun weeklyCountsStartOnMonday() {
        // SUNDAY is the last day of its week.
        val state = (6 downTo 0).fold(with("walk every day 10 min")) { state, ago ->
            state.finish(state.tasks.last().id, SUNDAY.plusDays(-ago), "n$ago")
        }
        assertEquals(7, state.timesThisWeek(SUNDAY)["walk"])
        assertTrue(state.timesThisWeek(SUNDAY.plusDays(1)).isEmpty())
        assertEquals(listOf(Comeback("Walk", 0, 7)), state.comebacks(SUNDAY.plusDays(1)))
        assertTrue(with("once").finish("t0", SUNDAY).comebacks(SUNDAY).isEmpty())
    }

    @Test
    fun theYearEndsTodayAndStartsOnAMonday() {
        for (day in 0..6) {
            val today = SUNDAY.plusDays(day)
            val year = stateOf().setEnergy(today, 40).year(today)
            assertEquals(YEAR_WEEKS, year.size)
            assertEquals(today to 40, year.last().last())
            assertTrue(year.dropLast(1).all { it.size == 7 })
            assertEquals(year.flatten().size, year.flatten().map { it.first }.toSet().size)
        }
    }

    @Test
    fun manyLinesAreReadWithoutTheirListMarks() {
        val text = "- milk\n* call mum 10 min\n\n1. dentist tue 9am\n[ ] tidy\n  2) read\n- [x] stretch\n-5 degrees outside\n   "
        assertEquals(listOf("Milk", "Call mum", "Dentist", "Tidy", "Read", "Stretch", "-5 degrees outside"), readTasks(text, SUNDAY).map { it.title })
    }
}
