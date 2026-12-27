package tidewise.core

import kotlinx.datetime.LocalTime
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DaylightTest {
    private fun at(hour: Int, minute: Int = 0) = daylight(LocalTime(hour, minute))

    @Test
    fun eachPartOfTheDayHasItsSky() {
        assertEquals(1f, at(12).day)
        assertTrue(at(12).sun!! in 0.4f..0.6f)
        assertEquals(1f, at(6, 15).dawn)
        assertTrue(at(6, 15).sun!! < 0.1f)
        assertEquals(1f, at(18, 15).dusk)
        assertTrue(at(18, 15).sun!! > 0.9f)
        for (hour in listOf(23, 3)) {
            assertEquals(1f, at(hour).night)
            assertNull(at(hour).sun)
            assertNotNull(at(hour).moon)
        }
        assertNull(at(12).moon)
    }

    @Test
    fun theSkyNeverJumps() {
        val day = (0..1439).map { at(it / 60, it % 60) }
        for ((now, next) in day.zip(day.drop(1) + day.first())) {
            fun parts(sky: Daylight) = listOf(sky.dawn, sky.day, sky.dusk, sky.night)
            assertTrue(abs(parts(now).sum() - 1f) < 0.001f)
            parts(now).zip(parts(next)).forEach { (a, b) -> assertTrue(abs(a - b) < 0.02f) }
        }
    }
}
