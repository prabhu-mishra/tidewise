package tidewise.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import kotlinx.datetime.LocalDateTime
import tidewise.core.Care
import tidewise.core.DayCare
import tidewise.core.Gift
import tidewise.core.Mood
import tidewise.core.careOn
import tidewise.core.gifts
import tidewise.core.plusDays
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class OtterTest : AppTesting() {
    @Test
    fun clickingTheOtterWavesAndLeavesTheTideAlone() = start { model ->
        val pool = onNodeWithContentDescription("Tide, your energy today")
        pool.performMouseInput { click(Offset(width * 0.55f, height * 0.4f)) }
        assertEquals(Pose.WAVE, model.gesture.pose)
        assertEquals(100, model.state.energyOn(today))
        pool.performMouseInput { click(Offset(width * 0.2f, height * 0.7f)) }
        assertTrue(model.state.energyOn(today) < 100)
    }

    @Test
    fun careIsLoggedAndABadNightOffersALowerTide() = start { model ->
        onNodeWithText("Drink").performClick()
        onNodeWithText("1 cup").performClick()
        onNodeWithContentDescription("One cup less").performClick()
        onNodeWithText("Bright").performClick()
        onNodeWithContentDescription("Moved 10 minutes more").performClick()
        assertEquals(DayCare(cups = 1, mood = Mood.BRIGHT, moved = 10), model.state.careOn(today))
        onNodeWithText("Bad").performClick()
        assertEquals(100, model.state.energyOn(today))
        onNodeWithText("Set to 30%").performClick()
        assertEquals(30, model.state.energyOn(today))
        onNodeWithText("Bad").performClick()
        assertNull(model.state.careOn(today).sleep)
        assertNull(model.tideOffer)
    }

    @Test
    fun focusRunsToItsEndAndFinishesTheTask() = start("slides 90 min", "doctor 3pm 1h") { model ->
        onNodeWithText("Focus").performClick()
        onNodeWithText("25 min").performClick()
        onNodeWithText("Start").performClick()
        onNodeWithText("25:00").assertExists()
        clockMillis += 10 * 60_000L
        waitUntil(timeoutMillis = 5000) { onAllNodesWithText("15:00").fetchSemanticsNodes().isNotEmpty() }
        clockMillis += 60 * 60_000L
        waitUntil(timeoutMillis = 5000) { onAllNodesWithText("Time is up").fetchSemanticsNodes().isNotEmpty() }
        assertEquals("Slides", told.single().removePrefix("25 min of ").removeSuffix("."))
        onNodeWithText("It's done").performClick()
        assertEquals(25, model.state.careOn(today).focused)
        assertEquals(setOf("t0"), model.state.tasks.filter { it.done }.map { it.id }.toSet())
        onNodeWithText("Good night").assertExists()
    }

    @Test
    fun goodNightShowsTomorrowMovesNothingAndEndsInTheMorning() = start("standup tomorrow 9am", "sweep") { model ->
        val before = model.state
        onNodeWithText("Good night").performClick()
        onNodeWithText("First tomorrow: Standup, 9 am").assertExists()
        assertEquals(before, model.state)
        model.timeIs(LocalDateTime(2026, 12, 27, 23, 59)); assertNotNull(model.night)
        model.timeIs(LocalDateTime(2026, 12, 28, 0, 30)); assertNotNull(model.night)
        model.timeIs(LocalDateTime(2026, 12, 28, 7, 0)); assertNull(model.night)
        onNodeWithText("Good night").performClick()
        onNodeWithText("I'm still up").performClick()
        assertNull(model.night)
    }

    @Test
    fun hiddenCareIsNotShown() = start { model ->
        model.settings { it.copy(care = setOf(Care.WATER)) }
        waitForIdle()
        onNodeWithText("Drink").assertExists()
        onNodeWithText("Slept").assertDoesNotExist()
    }

    @Test
    fun reachingAnIslandGivesTheOtterSomethingAndTakingItBackWorks() = start("slides 2h") { model ->
        model.replaceAll(model.state.copy(sailed = 4)); model.note = null
        waitForIdle()
        onNodeWithContentDescription("Done: Slides").performScrollTo().performClick()
        onNodeWithText("You reached Pebble Cove. The otter found a scarf.").assertExists()
        assertEquals(setOf(Gift.SCARF), model.state.gifts())
        onNodeWithText("Voyage").performScrollTo().performClick()
        onNodeWithText("On the way to Gull Rock").assertExists()
        onNodeWithText("A scarf").performScrollTo().performClick()
        assertTrue(model.state.gifts().isEmpty())
        model.toggle(model.state.tasks.single())
        assertEquals(4, model.state.sailed)
        onNodeWithText("On the way to Pebble Cove").assertExists()
    }

    @Test
    fun aBottleComesBackOnItsDay() = start { model ->
        onNodeWithText("Voyage").performClick()
        onNodeWithText("Dear me").performScrollTo().performTextInput("Well done")
        onNodeWithText("In a week").performScrollTo().performClick()
        onNodeWithText("Throw it in").performScrollTo().performClick()
        onNodeWithText("At sea until Sun 3 Jan 2027.").assertExists()
        onNodeWithText("Well done").assertDoesNotExist()
        onNodeWithText("Today").performScrollTo().performClick()
        onNodeWithText("A bottle washed up").assertDoesNotExist()
        model.dayIs(today.plusDays(9))
        waitForIdle()
        onNodeWithText("Well done").assertDoesNotExist()
        onNodeWithText("Open it").performScrollTo().performClick()
        onNodeWithText("Well done").assertExists()
        onNodeWithText("Keep it").performClick()
        onNodeWithText("Well done").assertDoesNotExist()
        assertEquals("Well done", model.state.bottles.single().text)
    }

    @Test
    fun stepsAreAddedInTheEditorAndTickedOnTheCard() = start("slides 90 min") { model ->
        onNodeWithText("Slides").performScrollTo().performClick()
        for (step in listOf("Open the file", "Write the title")) {
            onNodeWithText("The first small thing to do").performScrollTo().performTextInput(step)
            if (step == "Open the file") onNodeWithText("Add step").performScrollTo().performClick()
        }
        // A step that was typed but not added yet is saved too.
        onNodeWithText("Save").performScrollTo().performClick()
        onNodeWithText("1 of 2").assertExists()
        onNodeWithContentDescription("Step done: Open the file").performScrollTo().performClick()
        onNodeWithText("Write the title").assertExists()
        assertEquals(listOf(true, false), model.state.tasks.single().steps.map { it.done })
        onNodeWithContentDescription("Step done: Write the title").performScrollTo().performClick()
        assertEquals(false, model.state.tasks.single().done)
    }

    @Test
    fun aRepeatingTaskSaysHowOftenItWasDoneThisWeek() = start("walk every day 10 min") { model ->
        assertTrue(onAllNodesWithText("this week", substring = true).fetchSemanticsNodes().isEmpty())
        model.dayIs(today.plusDays(1)); model.toggle(model.state.tasks.last())
        model.dayIs(today.plusDays(2)); model.toggle(model.state.tasks.last { !it.done })
        model.dayIs(today.plusDays(3))
        waitForIdle()
        onNodeWithText("2 times this week").assertExists()
    }
}
