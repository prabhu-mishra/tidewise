package tidewise.app

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.dragAndDrop
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDateTime
import tidewise.core.Corners
import tidewise.core.Design
import tidewise.core.PlannerState
import tidewise.core.Settings
import tidewise.core.Water
import tidewise.core.plusDays
import tidewise.core.suggestions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AppTest : AppTesting() {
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
        onNodeWithText("Low tide").performClick()
        waitForIdle()
        assertEquals(setOf("t1", "t2"), model.state.suggestions(today).keys)
        onAllNodesWithContentDescription("Float it back").onFirst().performScrollTo().performClick()
        assertEquals(1, model.state.suggestions(today).size)
        onNodeWithText("High tide").performScrollTo().performClick()
        assertTrue(model.state.suggestions(today).isEmpty())
    }

    @Test
    fun draggingTheWaterChangesEnergy() = start("clean 1h") { model ->
        val pool = onNodeWithContentDescription("Tide, your energy today")
        pool.performMouseInput { dragAndDrop(center, bottomCenter.copy(y = height - 2f)) }
        assertEquals(0, model.state.energyOn(today))
        pool.performMouseInput { dragAndDrop(center, topCenter.copy(y = 2f)) }
        assertEquals(100, model.state.energyOn(today))
        pool.performSemanticsAction(SemanticsActions.SetProgress) { it(42f) }
        assertEquals(42, model.state.energyOn(today))
    }

    @Test
    fun finishingEverythingOnALowDayIsPraised() = start("water plants 10 min") { model ->
        onNodeWithText("Low tide").performClick()
        onNodeWithContentDescription("Done: Water plants").performScrollTo().performClick()
        assertTrue(model.state.tasks.single().done)
        onNodeWithText("That was plenty. The rest can wait.").assertExists()
    }

    @Test
    fun editingAndUndoingADelete() = start("call sam") { model ->
        onNodeWithText("Call sam").performScrollTo().performClick()
        onNode(hasContentDescription("What") and hasSetTextAction()).performTextReplacement("Call Alex")
        onNode(hasContentDescription("Day") and hasSetTextAction()).performTextReplacement("fri")
        onNode(hasContentDescription("Time") and hasSetTextAction()).performTextReplacement("3pm")
        onNodeWithText("Save").performScrollTo().performClick()
        val changed = model.state.tasks.single()
        assertEquals("Call Alex" to today.plusDays(5), changed.title to changed.date)
        assertTrue(changed.fixed)

        onNodeWithText("Calendar").performClick()
        onNodeWithText("Week").performClick()
        onNodeWithText("Call Alex").performScrollTo().performClick()
        onNodeWithText("Delete").performScrollTo().performClick()
        assertTrue(model.state.tasks.isEmpty())
        onNodeWithText("Undo").performClick()
        assertEquals(listOf(changed), model.state.tasks)
    }

    @Test
    fun everyScreenOpens() = start("call sam") {
        onNodeWithText("Calendar").performClick()
        onNodeWithText("December 2026").assertExists()
        onNodeWithText("Week").performClick()
        onNodeWithText("The next seven days").assertExists()
        onNodeWithText("Logbook").performClick()
        onNodeWithText("Set your tide for a week and a pattern shows up here.").assertExists()
        onNodeWithText("Settings").performClick()
        onNodeWithText("How much fits in a day").assertExists()
    }

    @Test
    fun aFinishedTaskStaysPutWhileItsTickIsDrawn() = start("call mum !", "sweep", still = false) { model ->
        mainClock.autoAdvance = false
        fun left(title: String) = onNodeWithText(title).getUnclippedBoundsInRoot().left
        mainClock.advanceTimeBy(1000)
        val before = left("Call mum")
        onNodeWithContentDescription("Done: Call mum").performClick()
        mainClock.advanceTimeBy(400)
        assertEquals(setOf("t0"), model.settling)
        assertTrue(left("Call mum") < left("Sweep"))
        mainClock.advanceTimeBy(2500)
        assertTrue(model.settling.isEmpty())
        assertTrue(left("Call mum") > before && left("Call mum") > left("Sweep"))
    }

    @Test
    fun themeDesignAndCornersCanBeChosen() = start { model ->
        onNodeWithText("Settings").performClick()
        onNodeWithText("Kelp forest").performClick()
        onNodeWithText("Clay").performScrollTo().performClick()
        onNodeWithText("Slightly round").performScrollTo().performClick()
        assertEquals(Triple(Water.KELP, Design.CLAY, Corners.SLIGHT), model.state.settings.run { Triple(water, design, corners) })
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
    fun aWholeListIsAddedInOneGoAndTakenBack() = start { model ->
        onNodeWithText("Add a whole list").performScrollTo().performClick()
        onNodeWithText("One thing on each line. Order does not matter.").performTextInput("- milk\n- dentist tue 9am\n\n- tidy")
        onNodeWithText("Milk: today", substring = true).assertExists()
        assertTrue(model.state.tasks.isEmpty())
        onNodeWithText("Add 3 tasks").performScrollTo().performClick()
        assertEquals(listOf("Milk", "Dentist", "Tidy"), model.state.tasks.map { it.title })
        onNodeWithText("Undo").performClick()
        assertTrue(model.state.tasks.isEmpty())
    }

    @Test
    fun tasksSinkBelowTodayAndFloatBack() = start("doctor 3pm 1h", "edit video 2h") { model ->
        fun depth(title: String) = onNodeWithText(title).getUnclippedBoundsInRoot().top
        val tomorrow = onNodeWithText("Tomorrow")
        assertTrue(depth("Edit video") < tomorrow.getUnclippedBoundsInRoot().top)
        onNodeWithText("Low tide").performClick()
        waitForIdle()
        assertTrue(depth("Edit video") >= tomorrow.getUnclippedBoundsInRoot().top)
        assertTrue(depth("Doctor") < tomorrow.getUnclippedBoundsInRoot().top)
        onNodeWithText("High tide").performScrollTo().performClick()
        waitForIdle()
        assertTrue(depth("Edit video") < tomorrow.getUnclippedBoundsInRoot().top)
    }

    @Test
    fun theSkyCanStayAtMidday() = start { model ->
        onNodeWithText("Settings").performClick()
        onNodeWithText("Sky follows the clock").performScrollTo().performClick()
        assertTrue(!model.state.settings.skyFollowsClock)
    }

    @Test
    fun theDesktopCanAskForLessMotion() = start(still = false) { model ->
        model.desktopStill = true
        onNodeWithText("Settings").performClick()
        onNodeWithText("Reduce motion").performScrollTo().assertIsOn().assertIsNotEnabled()
        onNodeWithText("On, because your desktop asks for it.").assertExists()
        assertTrue(!model.state.settings.reducedMotion)
        model.desktopStill = false
        onNodeWithText("Reduce motion").assertIsOff().performClick()
        assertTrue(model.state.settings.reducedMotion)
    }

    @Test
    fun cardsStayInLineWhenTheTideChanges() = start("doctor 3pm 1h", "edit video 2h", "clean the kitchen 90 min", "letter 60 min", "standup tomorrow 9am", "read tomorrow", "dentist tomorrow 2pm") { model ->
        fun place(title: String) = onNodeWithText(title).getUnclippedBoundsInRoot()
        val own = listOf("Standup", "Read", "Dentist")
        val before = own.map { place(it).left }
        for (energy in listOf(55, 20, 5)) {
            model.setEnergy(energy)
            waitForIdle()
            assertTrue(model.state.suggestions(today).isNotEmpty())
            assertEquals(before, own.map { place(it).left })
            // Every title in a row begins at the same height, whether its task sank or not.
            val rows = model.state.tasks.map { place(it.title).top }.distinct()
            val steps = rows.sorted().zipWithNext { a, b -> b - a }
            assertTrue(steps.all { it > 40.dp }, "$energy: $rows")
        }
    }
}
