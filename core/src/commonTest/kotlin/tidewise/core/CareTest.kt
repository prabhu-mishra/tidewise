package tidewise.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CareTest {
    private val minute = 60_000L

    @Test
    fun careBelongsToItsDayAndNeverGoesBelowZero() {
        var state = stateOf().changeCare(SUNDAY) { it.copy(cups = it.cups + 1, mood = Mood.EVEN) }
        assertEquals(DayCare(cups = 1, mood = Mood.EVEN), state.careOn(SUNDAY))
        assertEquals(DayCare(), state.careOn(SUNDAY.plusDays(1)))
        state = state.changeCare(SUNDAY) { it.copy(cups = it.cups - 5, mood = null) }
        assertTrue(state.care.isEmpty())
    }

    @Test
    fun aNightOffersATideOnlyWhenItChangesTheLevel() {
        assertEquals(30, stateOf(energy = 100).tideAfter(Sleep.BAD, SUNDAY))
        assertNull(stateOf(energy = 20).tideAfter(Sleep.BAD, SUNDAY))
        assertNull(stateOf(energy = 100).tideAfter(Sleep.GOOD, SUNDAY))
        assertEquals(60, stateOf(energy = 100).tideAfter(Sleep.OKAY, SUNDAY))
    }

    @Test
    fun whatIsUsualNeedsAWeek() {
        fun after(days: Int) = (0 until days).fold(stateOf()) { state, n ->
            val day = SUNDAY.plusDays(-n)
            state.setEnergy(day, if (n % 2 == 0) 80 else 20).changeCare(day) { DayCare(cups = n + 1, mood = if (n % 2 == 0) Mood.BRIGHT else Mood.DOWN) }
        }.careSummary(SUNDAY)
        assertEquals(CareSummary(null, null, null, emptyMap()), after(6))
        assertEquals(CareSummary(4, null, null, mapOf(Mood.BRIGHT to 80, Mood.DOWN to 20)), after(7))
    }

    @Test
    fun careIsSavedAndRead() {
        val state = stateOf().changeCare(SUNDAY) { DayCare(3, Sleep.OKAY, Mood.BRIGHT, 20, 50) }
        assertEquals(Decoded.Ok(state), decodeState(encodeState(state)))
    }

    @Test
    fun aPauseDoesNotCount() {
        val start = Focus.start(task("slides", 90), 25, now = 0)
        assertEquals(20 * minute, start.left(5 * minute))
        val paused = start.pause(5 * minute)
        assertEquals(20 * minute, paused.left(65 * minute))
        val again = paused.resume(65 * minute)
        assertFalse(again.over(84 * minute))
        assertTrue(again.over(85 * minute))
        assertEquals(25, again.spent(85 * minute))
    }

    @Test
    fun sleepingPastTheEndFinishesAndStoppingEarlyKeepsWholeMinutes() {
        val focus = Focus.start(null, 25, now = 0)
        assertTrue(focus.over(600 * minute))
        assertEquals(25, focus.spent(600 * minute))
        assertEquals(7, focus.spent(7 * minute + 59_000))
        assertEquals(listOf(15, 25, 45, 90), focusLengths(task("slides", 90)))
        assertEquals(listOf(15, 25, 45), focusLengths(null))
    }
}
