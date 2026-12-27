package tidewise.app

import androidx.compose.ui.semantics.SemanticsActions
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
import androidx.compose.ui.test.performClick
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
import tidewise.core.PlannerState
import tidewise.core.Settings
import tidewise.core.Water
import tidewise.core.add
import tidewise.core.plusDays
import tidewise.core.readTask
import tidewise.core.suggestions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AppTest {
    private val today = LocalDate(2026, 12, 27)
    private val computer = object : Computer {
        override val place = "a folder"
        override fun export() = Unit
        override fun import() = Unit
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
}
