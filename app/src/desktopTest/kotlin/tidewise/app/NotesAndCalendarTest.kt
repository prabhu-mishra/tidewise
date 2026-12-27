package tidewise.app

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.withKeyDown
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import tidewise.core.Habit
import tidewise.core.Letters
import tidewise.core.Sign
import tidewise.core.Span
import tidewise.core.TextSize
import tidewise.core.memosWith
import tidewise.core.plusDays
import tidewise.core.saveHabit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class NotesAndCalendarTest : AppTesting() {
    private fun ComposeUiTest.open(tab: String) = onNode(hasText(tab) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performScrollTo().performClick()
    private fun ComposeUiTest.press(text: String) = onNodeWithText(text).performScrollTo().performClick()
    private fun ComposeUiTest.page() = onNode(hasContentDescription("Note") and hasSetTextAction())

    @Test
    fun aNoteIsSavedAsItIsTyped() = start { model ->
        open("Notes")
        press("New note")
        page().assertIsFocused()
        page().performTextInput("Shopping\n- dentist tue 9am")
        assertEquals("Shopping\n- dentist tue 9am", model.state.memos.single().text)
        press("Make this line a task")
        assertEquals("Dentist" to today.plusDays(2), model.state.tasks.single().run { title to date })
        assertEquals("Shopping\n- dentist tue 9am", model.state.memos.single().text)
        press("New note")
        press("New note")
        assertEquals(2, model.state.memos.size, "An empty one does not stay")
        onNodeWithText("Make this line a task").assertIsNotEnabled()
        open("Today")
        waitForIdle()
        assertEquals(1, model.state.memos.size)
    }

    @Test
    fun aDeletedNoteComesBackAndNothingElseIsLost() = start { model ->
        model.writeMemo("a", "Anna", LocalDateTime(2026, 12, 20, 9, 0))
        model.writeMemo("b", "Bob", LocalDateTime(2026, 12, 21, 9, 0))
        open("Notes")
        press("Anna")
        press("Delete")
        onNodeWithText("Undo").performClick()
        assertEquals(listOf("b", "a"), model.state.memosWith("").map { it.id })
        press("Delete")
        press("Bob")
        page().performTextInput(" called")
        assertEquals("Bob called", model.state.memos.single().text)
        // Going back now would lose what was just typed.
        onNodeWithText("Undo").assertDoesNotExist()
    }

    @Test
    fun searchAndPin() = start { model ->
        for ((n, text) in listOf("Gifts\nAnna: scarf", "Anna called", "Rice").withIndex()) model.writeMemo("$n", text, LocalDateTime(2026, 12, 20 + n, 9, 0))
        open("Notes")
        press("Gifts")
        press("Pin")
        assertEquals("0", model.state.memosWith("").first().id)
        onNodeWithContentDescription("Search notes").performTextInput("anna gift")
        onNodeWithText("Rice").assertDoesNotExist()
        onNodeWithContentDescription("Search notes").performTextInput(" zebra")
        onNodeWithText("No note has these words.").assertExists()
    }

    @Test
    fun theMonthShowsAndTakesTasks() = start("standup every monday 9am", "call sam") { model ->
        open("Calendar")
        onNodeWithContentDescription("Sunday 27 Dec, 1 task").assertIsSelected()
        onNodeWithContentDescription("Thursday 31 Dec").performScrollTo().performClick()
        onNodeWithText("Thursday, 31 Dec").assertExists()
        press("Add a task")
        onNode(hasContentDescription("What") and hasSetTextAction()).performTextInput("Pay rent")
        onNodeWithText("Save").performScrollTo().performClick()
        assertEquals(LocalDate(2026, 12, 31), model.state.tasks.first { it.title == "Pay rent" }.date)
        press("Later")
        onNodeWithText("January 2027").assertExists()
        onNodeWithContentDescription("Monday 4 Jan").performScrollTo().performClick()
        onNodeWithText("Comes again: Standup").assertExists()
        press("Now")
        assertEquals(today, model.calendarDay)
    }

    @Test
    fun theArrowKeysGoFromDayToDay() = start { model ->
        open("Calendar")
        onNodeWithContentDescription("Sunday 27 Dec").requestFocus()
        for (key in listOf(Key.DirectionDown, Key.DirectionRight, Key.DirectionUp, Key.DirectionLeft)) { onRoot().performKeyInput { pressKey(key) }; waitForIdle() }
        assertEquals(today, model.calendarDay)
        repeat(8) { onRoot().performKeyInput { pressKey(Key.DirectionRight) }; waitForIdle() }
        assertEquals(LocalDate(2027, 1, 4), model.calendarDay)
        onNodeWithContentDescription("Monday 4 Jan").assertIsFocused()
        press("Week")
        assertEquals(Span.WEEK, model.state.settings.span)
    }

    @Test
    fun everyScreenHasAKeyAndEveryChoiceOfLettersWorks() = start { model ->
        for (letters in Letters.entries) for (size in TextSize.entries) {
            model.settings { it.copy(letters = letters, textSize = size) }
            waitForIdle()
        }
        for ((key, tab) in listOf(Key.Two to "My day", Key.Three to "Calendar", Key.Four to "Notes", Key.Five to "Voyage", Key.Six to "Logbook", Key.Seven to "Settings", Key.One to "Today")) {
            onRoot().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(key) } }
            waitForIdle()
            onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true) and (hasText(tab) or hasContentDescription(tab))).assertExists()
        }
    }

    @Test
    fun aHabitGetsAnIconAndLosesItAgain() = start { model ->
        model.change { it.saveHabit(Habit("h", "Read")) }
        open("My day")
        press("Read")
        onNodeWithContentDescription("Book").performScrollTo().performClick()
        press("Save")
        assertEquals(Sign.BOOK, model.state.habits.single().sign)
        press("Read")
        onNodeWithContentDescription("Book").performScrollTo().performClick()
        press("Save")
        assertEquals(null, model.state.habits.single().sign)
        assertTrue(onAllNodesWithText("Read").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun everyIconIsDrawnInsideItsSquare() {
        for (icon in Icon.entries) for (path in listOf(icon.body, icon.extra)) path.getBounds().let { box ->
            assertTrue(box.isEmpty && box.width == 0f || box.left >= 1f && box.top >= 1f && box.right <= 23f && box.bottom <= 23f, "$icon $box")
        }
        for (sign in Sign.entries) assertEquals(sign.name, sign.icon.name)
    }
}
