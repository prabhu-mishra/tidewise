package tidewise.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import tidewise.core.DayCare
import tidewise.core.Mood
import tidewise.core.ONE_MINUTE
import tidewise.core.Sleep
import tidewise.core.careOn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class CareTest : AppTesting() {
    @Test
    fun careIsLoggedAndABadNightOffersALowerTide() = start { model ->
        onNodeWithText("Drink").performClick()
        onNodeWithText("1 cup").performClick()
        onNodeWithContentDescription("One cup less").performClick()
        onNodeWithText("Bright").performClick()
        onNodeWithContentDescription("Moved 10 minutes more").performClick()
        assertEquals(DayCare(cups = 1, mood = Mood.BRIGHT, moved = 10), model.state.careOn(today))
        val kelp = onNodeWithContentDescription("How you slept")
        kelp.requestFocus()
        kelp.performKeyInput { pressKey(Key.DirectionUp) }
        assertEquals(Sleep.BAD, model.state.careOn(today).sleep)
        assertEquals(100, model.state.energyOn(today))
        onNodeWithText("Set to 30%").performClick()
        assertEquals(30, model.state.energyOn(today))
        kelp.requestFocus()
        kelp.performKeyInput { pressKey(Key.DirectionDown) }
        assertNull(model.state.careOn(today).sleep)
        assertNull(model.tideOffer)
    }

    @Test
    fun theShellFillsFromTheKeyboardToo() = start { model ->
        val shell = onNodeWithText("Drink")
        shell.requestFocus()
        shell.performKeyInput { pressKey(Key.Enter); pressKey(Key.Spacebar) }
        assertEquals(2, model.state.careOn(today).cups)
        onNodeWithText("2 cups").assertExists()
    }

    @Test
    fun theKelpIsPulledUpOrPutDownWithAPress() = start { model ->
        val kelp = onNodeWithContentDescription("How you slept")
        fun slept() = model.state.careOn(today).sleep
        // From the feet to the chin
        kelp.performMouseInput { moveTo(Offset(110.dp.toPx(), 20f)); press(); moveTo(Offset(70.dp.toPx(), 20f)); moveTo(Offset(40.dp.toPx(), 20f)) }
        assertNull(slept())
        kelp.performMouseInput { release() }
        assertEquals(Sleep.GOOD, slept())
        for ((x, sleep) in listOf(72 to Sleep.OKAY, 94 to Sleep.BAD, 140 to null)) {
            kelp.performMouseInput { click(Offset(x.dp.toPx(), 20f)) }
            assertEquals(sleep, slept())
        }
        assertEquals(100, model.state.energyOn(today))
    }

    @Test
    fun breathingEndsAfterSixBreathsAndKeepsNothing() = start { model ->
        mainClock.autoAdvance = false
        val before = model.state
        model.breaths = ONE_MINUTE.map { it.copy(millis = it.millis / 20) }
        onNodeWithText("Breathe").performClick()
        mainClock.advanceTimeBy(50)
        for (breath in 1..6) {
            onNodeWithText("Breathe in").assertExists()
            mainClock.advanceTimeBy(200)
            onNodeWithText("Breathe out").assertExists()
            mainClock.advanceTimeBy(300)
        }
        assertTrue(!model.breathing)
        onNodeWithText("Breathe").assertExists()
        assertEquals(before, model.state)
    }

    @Test
    fun breathingStopsAtOnceWhenAsked() = start(still = false) { model ->
        mainClock.autoAdvance = false
        fun begin() { onNodeWithText("Breathe").performClick(); mainClock.advanceTimeBy(1500); assertTrue(model.breathing) }
        begin()
        onNodeWithText("Stop").performClick()
        assertTrue(!model.breathing)
        mainClock.advanceTimeBy(1200)
        onNodeWithText("Breathe in").assertDoesNotExist()
        begin()
        onNodeWithText("Stop").performKeyInput { pressKey(Key.Escape) }
        assertTrue(!model.breathing)
        mainClock.advanceTimeBy(1200)
        begin()
        onNodeWithText("Calendar").performClick()
        mainClock.advanceTimeBy(200)
        assertTrue(!model.breathing)
    }
}
