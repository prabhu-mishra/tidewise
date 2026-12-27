package tidewise.app

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import kotlinx.datetime.LocalDateTime
import tidewise.core.Habit
import tidewise.core.Half
import tidewise.core.RoutineStep
import tidewise.core.Sleep
import tidewise.core.Workout
import tidewise.core.careOn
import tidewise.core.movedOn
import tidewise.core.plusDays
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MyDayScreenTest : AppTesting() {
    private fun ComposeUiTest.press(text: String) = onNodeWithText(text).performScrollTo().performClick()
    private fun ComposeUiTest.pressNamed(name: String) = onNodeWithContentDescription(name).performScrollTo().performClick()

    private fun ComposeUiTest.open(tab: String) = onNode(hasText(tab) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performScrollTo().performClick()
    private fun ComposeUiTest.switch(name: String) = onNode(hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)).performScrollTo().performClick()

    @Test
    fun aHabitIsMadeTickedAndDeletedAgain() = start { model ->
        open("My day")
        press("Add a habit")
        onNode(hasContentDescription("What") and hasSetTextAction()).performTextInput("Water the garden")
        onNode(hasContentDescription("On a low day") and hasSetTextAction()).performTextInput("One pot")
        onNode(hasText("Mon") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)).performClick()
        onNode(hasContentDescription("Remind me at") and hasSetTextAction()).performTextInput("8pm")
        onNodeWithText("Save").performScrollTo().performClick()
        val habit = model.state.habits.single()
        assertEquals(listOf("Water the garden", "One pot", "20:00"), listOf(habit.title, habit.small, habit.remindAt.toString()))
        assertEquals((2..7).toSet(), habit.days)
        val pool = onNodeWithContentDescription("Water the garden, Sunday")
        pool.requestFocus()
        pool.performKeyInput { pressKey(Key.Spacebar) }
        assertEquals(setOf(today), model.state.habits.single().done)
        onNodeWithText("once this week").assertExists()
        onNodeWithContentDescription("Water the garden, Monday").assertDoesNotExist()
        press("Water the garden")
        onNodeWithText("Delete").performScrollTo().performClick()
        assertTrue(model.state.habits.isEmpty())
        onNodeWithText("Undo").performClick()
        assertEquals(setOf(today), model.state.habits.single().done)
    }

    @Test
    fun aForgottenDayCanBeFilledInButNotTheFuture() = start { model ->
        open("My day")
        pressNamed("Saturday 26 Dec")
        pressNamed("Water: more")
        press("Good")
        assertEquals(1, model.state.careOn(today.plusDays(-1)).cups)
        assertEquals(Sleep.GOOD, model.state.careOn(today.plusDays(-1)).sleep)
        assertEquals(null, model.tideOffer)
        press("Week after")
        onNodeWithContentDescription("Water: more").assertIsNotEnabled()
        press("Add a workout")
        press("Plan it")
        assertEquals(today.plusDays(6) to false, model.state.workouts.single().run { date to done })
        pressNamed("Back to today")
        assertEquals(today, model.day)
    }

    @Test
    fun aWorkoutIsMovementOnTodayToo() = start { model ->
        model.move(10)
        open("My day")
        press("Add a workout")
        press("Swim")
        press("I did this")
        assertEquals(40, model.state.movedOn(today))
        open("Today")
        onNodeWithText("Moved 40 min").assertExists()
        assertEquals(10, model.state.careOn(today).moved)
    }

    @Test
    fun todayTellsWhatIsOpenAndLeadsThere() = start { model ->
        model.change { it.copy(habits = listOf(Habit("a", "Read"), Habit("b", "Draw")), routine = listOf(RoutineStep("c", "Wash", Half.EVENING))) }
        press("My day: 2 habits and your evening routine")
        onNodeWithText("Self-care").assertExists()
        model.finish("habit a")
        assertEquals(setOf(today), model.state.habits.first().done)
        pressNamed("Draw, Sunday")
        pressNamed("Done: Wash")
        open("Today")
        onNode(hasText("My day:", substring = true)).assertDoesNotExist()
    }

    @Test
    fun partsAndScreensCanBeTurnedOffWithoutLosingAnything() = start { model ->
        model.change { it.copy(workouts = listOf(Workout("w", "Walk", today))) }
        open("Settings")
        switch("Fitness")
        switch("Voyage")
        onNode(hasText("Voyage") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).assertDoesNotExist()
        open("My day")
        onNodeWithText("Fitness").assertDoesNotExist()
        open("Settings")
        switch("Fitness")
        open("My day")
        onNodeWithText("Walk").assertExists()
        assertEquals(1, model.state.workouts.size)
    }

    @Test
    fun aReminderOfAHabitTicksIt() = start { model ->
        model.change { it.copy(habits = listOf(Habit("a", "Read", remindAt = kotlinx.datetime.LocalTime(20, 0)))) }
        val task = model.takeReminders(LocalDateTime.parse("2026-12-27T19:55")).single()
        model.finish(task.id)
        assertEquals(setOf(today), model.state.habits.single().done)
    }
}
