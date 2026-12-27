package tidewise.app

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import tidewise.core.Birthday
import tidewise.core.Habit
import tidewise.core.Place
import tidewise.core.Spend
import tidewise.core.addShopping
import tidewise.core.plusDays
import tidewise.core.saveBirthday
import tidewise.core.saveHabit
import tidewise.core.saveSpend
import tidewise.core.setEnergy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SearchAndLookBackTest : AppTesting() {
    private fun ComposeUiTest.open(tab: String) = onNode(hasText(tab) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performScrollTo().performClick()
    private fun ComposeUiTest.box() = onNode(hasContentDescription("Search everything") and hasSetTextAction())
    private fun ComposeUiTest.lookFor(words: String) {
        onNodeWithContentDescription("Search").performClick()
        box().performTextInput(words)
    }

    @Test
    fun theKeysAreEnough() = start("call anna", "anna gift") { _ ->
        onRoot().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.F) } }
        box().assertIsFocused()
        onNodeWithText("Tasks, notes, bills, birthdays and more.").assertExists()
        box().performTextInput("anna")
        box().performKeyInput { pressKey(Key.DirectionDown) }
        onNode(isFocused()).assert(hasText("Anna gift"))
        onNode(isFocused()).performKeyInput { pressKey(Key.Enter) }
        box().assertDoesNotExist()
        onNodeWithText("Change it").assertExists()
        onNode(hasContentDescription("What") and hasSetTextAction()).assert(hasText("Anna gift"))
    }

    @Test
    fun enterOpensTheFirstAndANoteOpensInNotes() = start { model ->
        model.writeMemo("n", "Trip\npack a torch", LocalDateTime(2026, 12, 20, 9, 0))
        lookFor("torch")
        onNodeWithText("pack a torch").assertExists()
        box().performImeAction()
        assertEquals("n", model.memo)
        onNode(hasContentDescription("Note") and hasSetTextAction()).assertExists()
    }

    @Test
    fun nothingFoundSaysSoAndEscapeCloses() = start { _ ->
        lookFor("zebra")
        onNodeWithText("Nothing has these words.").assertExists()
        box().performKeyInput { pressKey(Key.Escape) }
        box().assertDoesNotExist()
    }

    @Test
    fun theBoxStaysWhereItIsWhileTyping() = start(*Array(12) { "rice $it" }) { _ ->
        lookFor("zebra")
        val before = box().fetchSemanticsNode().boundsInRoot
        box().performTextReplacement("rice")
        onNodeWithText("7 more. Another word finds them.").assertExists()
        assertEquals(before, box().fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun othersOpenTheirOwnSheet() = start { model ->
        model.settings { it.copy(places = Place.entries.toSet()) }
        model.change { it.saveBirthday(Birthday("b", "Rice", 1, 5)).saveHabit(Habit("h", "Rinse")).addShopping(listOf("Ribbon" to "")) { "s" } }
        for ((name, title) in listOf("Rice" to "Change this birthday", "Rinse" to "Change this habit")) {
            lookFor("ri")
            onNodeWithText(name).performScrollTo().performClick()
            onNodeWithText(title).assertExists()
            onNodeWithText("Cancel").performScrollTo().performClick()
        }
        lookFor("ribbon")
        box().performImeAction()
        onNodeWithText("Shopping").assertExists()
    }

    @Test
    fun onlyFiveOfAKindAreShown() = start { model ->
        model.settings { it.copy(places = Place.entries.toSet()) }
        model.change { state -> (1..40).fold(state) { all, n -> all.saveSpend(Spend("s$n", "Chai", 2000, today.plusDays(-n))) } }
        lookFor("chai")
        onNodeWithText("35 more. Another word finds them.").assertExists()
        assertEquals(5, onAllNodes(hasText("Chai")).fetchSemanticsNodes().size)
    }

    @Test
    fun aWeekShowsWhatWasDone() = start("taxes") { model ->
        model.toggle(model.state.tasks.single())
        model.change { it.saveHabit(Habit("h", "Read", done = setOf(today, today.plusDays(-1)))).setEnergy(LocalDate(2026, 12, 15), 60) }
        open("Logbook")
        onNodeWithText("This week").assertExists()
        onNodeWithText("Taxes").assertExists()
        onNodeWithText("Read: twice.").assertExists()
        onNodeWithContentDescription("Later week").assertIsNotEnabled()
        onNodeWithContentDescription("Earlier week").performClick()
        onNodeWithText("Last week").assertExists()
        onNodeWithText("Taxes").assertDoesNotExist()
        onNodeWithText("Nothing is written down for this week.").assertExists()
        onNodeWithContentDescription("Earlier week").assertIsNotEnabled()
        onNodeWithContentDescription("Later week").assertIsEnabled()
    }

    @Test
    fun wordsAboutAWeekAreSavedAsTheyAreTyped() = start { model ->
        model.change { it.setEnergy(LocalDate(2026, 12, 15), 60) }
        fun words() = onNode(hasContentDescription("Worth keeping") and hasSetTextAction())
        open("Logbook")
        words().performScrollTo().performTextInput("Soup")
        assertEquals(mapOf(LocalDate(2026, 12, 21) to "Soup"), model.state.weeks)
        onNodeWithContentDescription("Earlier week").performScrollTo().performClick()
        onNodeWithText("Soup").assertDoesNotExist()
        words().performScrollTo().performTextInput("Snow")
        onNodeWithContentDescription("Later week").performScrollTo().performClick()
        words().assert(hasText("Soup"))
        words().performTextReplacement("")
        assertEquals(setOf(LocalDate(2026, 12, 14)), model.state.weeks.keys)
    }

    @Test
    fun aFullDayShowsTheRestWhenAsked() = start(*Array(9) { "thing $it" }) { model ->
        model.state.tasks.forEach(model::toggle)
        open("Logbook")
        onNodeWithText("Thing 7").assertDoesNotExist()
        onNodeWithContentDescription("Show everything of Sunday").performScrollTo().performClick()
        onNodeWithText("Thing 7").assertExists()
        assertTrue(onAllNodes(hasText("9", substring = true)).fetchSemanticsNodes().isEmpty(), "Finished tasks are not counted")
    }
}
