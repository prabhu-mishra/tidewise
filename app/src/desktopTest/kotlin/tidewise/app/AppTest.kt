package tidewise.app

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipe
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import tidewise.core.Care
import tidewise.core.DayCare
import tidewise.core.Gift
import tidewise.core.Mood
import tidewise.core.PlannerState
import tidewise.core.Settings
import tidewise.core.Water
import tidewise.core.add
import tidewise.core.careOn
import tidewise.core.gifts
import tidewise.core.plusDays
import tidewise.core.readTask
import tidewise.core.suggestions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AppTest {
    private val today = LocalDate(2026, 12, 27)
    private var clockMillis = 0L
    private val told = mutableListOf<String>()
    private val computer = object : Computer {
        override val place = "a folder"
        override fun export() = Unit
        override fun import() = Unit
        override fun time() = LocalDateTime(2026, 12, 27, 22, 30)
        override fun millis() = clockMillis
        override fun tell(title: String, text: String) { told += text }
    }

    private fun start(vararg lines: String, still: Boolean = true, check: ComposeUiTest.(AppModel) -> Unit) = runComposeUiTest {
        val empty = PlannerState(lastDay = today, settings = Settings(reducedMotion = still))
        val model = AppModel(lines.foldIndexed(empty) { i, state, line -> state.add(readTask(line, today, "t$i")!!) }, today)
        setContent { App(model, computer) }
        check(model)
    }

    @Test
    fun quickAddShowsWhatItUnderstoodThenAdds() = start { model ->
        onNodeWithText("Add").assertIsNotEnabled()
        val field = onNode(hasSetTextAction())
        field.performTextInput("dentist tue 9am")
        onNodeWithText("Dentist: Tue 29 Dec, 9 am, stays put", substring = true).assertExists()
        field.performImeAction()
        assertEquals(listOf("Dentist"), model.state.tasks.map { it.title })
        onNodeWithText("Dentist").assertExists()
    }

    @Test
    fun lowTideMovesFlexibleTasksAndKeepsAppointments() = start("doctor 3pm 1h", "clean kitchen 1h", "edit video 2h") { model ->
        onNodeWithText("Low").performClick()
        waitForIdle()
        assertEquals(setOf("t1", "t2"), model.state.suggestions(today).keys)
        onAllNodesWithText("Keep today").onFirst().performScrollTo().performClick()
        assertEquals(1, model.state.suggestions(today).size)
        onNodeWithText("High").performScrollTo().performClick()
        assertTrue(model.state.suggestions(today).isEmpty())
    }

    @Test
    fun draggingTheWaterChangesEnergy() = start("clean 1h") { model ->
        val pool = onNodeWithContentDescription("Tide, your energy today")
        pool.performTouchInput { swipe(center, bottomCenter.copy(y = height - 2f)) }
        assertEquals(0, model.state.energyOn(today))
        pool.performTouchInput { swipe(center, topCenter.copy(y = 2f)) }
        assertEquals(100, model.state.energyOn(today))
        pool.performSemanticsAction(SemanticsActions.SetProgress) { it(42f) }
        assertEquals(42, model.state.energyOn(today))
    }

    @Test
    fun finishingEverythingOnALowDayIsPraised() = start("water plants 10 min") { model ->
        onNodeWithText("Low").performClick()
        onNodeWithContentDescription("Done: Water plants").performScrollTo().performClick()
        assertTrue(model.state.tasks.single().done)
        onNodeWithText("That was plenty. The rest can wait.").assertExists()
    }

    @Test
    fun editingAndUndoingADelete() = start("call sam") { model ->
        onNodeWithText("Call sam").performScrollTo().performClick()
        onNode(hasText("What") and hasSetTextAction()).performTextReplacement("Call Alex")
        onNode(hasText("Day") and hasSetTextAction()).performTextReplacement("fri")
        onNode(hasText("Time") and hasSetTextAction()).performTextReplacement("3pm")
        onNodeWithText("Save").performScrollTo().performClick()
        val changed = model.state.tasks.single()
        assertEquals("Call Alex" to today.plusDays(5), changed.title to changed.date)
        assertTrue(changed.fixed)

        onNodeWithText("Week").performClick()
        onNodeWithText("Call Alex").performScrollTo().performClick()
        onNodeWithText("Delete").performScrollTo().performClick()
        assertTrue(model.state.tasks.isEmpty())
        onNodeWithText("Undo").performClick()
        assertEquals(listOf(changed), model.state.tasks)
    }

    @Test
    fun everyScreenOpens() = start("call sam") {
        onNodeWithText("Week").performClick()
        onNodeWithText("The next seven days").assertExists()
        onNodeWithText("Patterns").performClick()
        onNodeWithText("Set your tide for a week and a pattern shows up here.").assertExists()
        onNodeWithText("Settings").performClick()
        onNodeWithText("How much fits in a day").assertExists()
    }

    @Test
    fun aFinishedTaskStaysPutWhileItsTickIsDrawn() = start("call mum !", "sweep", still = false) { model ->
        mainClock.autoAdvance = false
        fun top(title: String) = onNodeWithText(title).getUnclippedBoundsInRoot().top
        mainClock.advanceTimeBy(1000)
        val before = top("Call mum")
        onNodeWithContentDescription("Done: Call mum").performClick()
        mainClock.advanceTimeBy(400)
        assertEquals(setOf("t0"), model.settling)
        assertTrue(top("Call mum") < top("Sweep"))
        mainClock.advanceTimeBy(2500)
        assertTrue(model.settling.isEmpty())
        assertTrue(top("Call mum") > before && top("Call mum") > top("Sweep"))
    }

    @Test
    fun themeAndGlassCanBeChosen() = start { model ->
        onNodeWithText("Settings").performClick()
        onNodeWithText("Kelp forest").performClick()
        onNodeWithText("Glass").performClick()
        assertEquals(Water.KELP to false, model.state.settings.run { water to glass })
    }

    @Test
    fun aReminderIsGivenOnceAndCanFinishItsTask() = start("doctor 3pm 1h") { model ->
        val now = LocalDateTime.parse("2026-12-27T14:52")
        val task = model.takeReminders(now).single()
        assertEquals("3 pm, in 8 minutes", task.startLabel(now))
        assertTrue(model.takeReminders(now).isEmpty())
        model.finish(task.id)
        model.finish(task.id)
        assertTrue(model.state.tasks.single().done)
    }

    @Test
    fun quickAddWindowAddsAndCloses() = runComposeUiTest {
        val model = AppModel(PlannerState(lastDay = today), today)
        var closed = 0
        setContent { QuickAddWindow(model) { closed++ } }
        onNode(hasSetTextAction()).performTextInput("dentist tue 9am")
        onNode(hasSetTextAction()).performImeAction()
        assertEquals(listOf("Dentist"), model.state.tasks.map { it.title })
        assertEquals(1, closed)
    }

    @Test
    fun clickingTheOtterWavesAndLeavesTheTideAlone() = start { model ->
        val pool = onNodeWithContentDescription("Tide, your energy today")
        pool.performMouseInput { click(Offset(width * 0.7f, height * 0.25f)) }
        assertEquals(Pose.WAVE, model.gesture.pose)
        assertEquals(100, model.state.energyOn(today))
        pool.performMouseInput { click(Offset(width * 0.2f, height * 0.6f)) }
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
    fun aHeadCanBeEmptiedInOneGoAndTakenBack() = start { model ->
        onNodeWithText("Empty your head").performScrollTo().performClick()
        onNodeWithText("One thing on each line. Order does not matter.").performTextInput("- milk\n- dentist tue 9am\n\n- tidy")
        onNodeWithText("Milk: today", substring = true).assertExists()
        assertTrue(model.state.tasks.isEmpty())
        onNodeWithText("Add 3 tasks").performScrollTo().performClick()
        assertEquals(listOf("Milk", "Dentist", "Tidy"), model.state.tasks.map { it.title })
        onNodeWithText("Undo").performClick()
        assertTrue(model.state.tasks.isEmpty())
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
