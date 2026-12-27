package tidewise.app

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import tidewise.core.Bill
import tidewise.core.Birthday
import tidewise.core.DayPart
import tidewise.core.Medicine
import tidewise.core.Place
import tidewise.core.SpendKind
import tidewise.core.plusDays
import tidewise.core.saveBill
import tidewise.core.saveBirthday
import tidewise.core.saveMedicine
import tidewise.core.showsMedicine
import tidewise.core.stillOpen
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class HomeAndHealthTest : AppTesting() {
    private fun ComposeUiTest.open(tab: String) = onNode(hasText(tab) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performScrollTo().performClick()
    private fun ComposeUiTest.press(text: String) = onNodeWithText(text).performScrollTo().performClick()
    private fun ComposeUiTest.pressNamed(name: String) = onNodeWithContentDescription(name).performScrollTo().performClick()
    private fun ComposeUiTest.write(field: String, text: String) = onNode(hasContentDescription(field) and hasSetTextAction()).run { performScrollTo(); performTextReplacement(text) }
    private fun ComposeUiTest.writeIn(hint: String, text: String) = onNode(hasSetTextAction() and hasAnyDescendant(hasText(hint)), useUnmergedTree = true).run { performScrollTo(); performTextInput(text); onNode(isFocused()).performImeAction() }

    private fun AppModel.everythingOn() = settings { it.copy(parts = DayPart.entries.toSet(), places = Place.entries.toSet()) }
    private val eight = LocalTime(8, 0)

    @Test
    fun homeAndMedicineAreOffUntilTurnedOn() = start { model ->
        onNodeWithText("Home").assertDoesNotExist()
        open("Settings")
        press("The shopping list, bills and spending.")
        press("What you take and when, with reminders.")
        open("Home")
        onNodeWithText("The list is empty.").assertExists()
        open("My day")
        onNodeWithText("Add a medicine").assertExists()
        assertEquals(true, model.state.showsMedicine)
    }

    @Test
    fun shoppingIsTickedClearedAndOfferedAgain() = start { model ->
        model.everythingOn()
        open("Home")
        writeIn("milk 2 L, eggs, bread", "milk 2 L, eggs")
        assertEquals(listOf("Milk", "Eggs"), model.state.shopping.map { it.title })
        pressNamed("Done: Milk")
        press("Clear what I got")
        assertEquals(listOf("Eggs"), model.state.shopping.map { it.title })
        onNodeWithText("Undo").performClick()
        assertEquals(2, model.state.shopping.size)
        press("Clear what I got")
        press("+ Milk")
        assertEquals(listOf("Eggs", "Milk"), model.state.shopping.map { it.title })
        pressNamed("Remove Eggs")
        onNodeWithText("Undo").performClick()
        assertEquals(listOf("Eggs", "Milk"), model.state.shopping.map { it.title })
    }

    @Test
    fun aBillIsAddedPaidAndTakenBack() = start { model ->
        model.everythingOn()
        open("Home")
        press("Add a bill")
        onNodeWithText("Save").assertIsNotEnabled()
        write("What", "Rent")
        write("Amount", "12,000")
        write("Due", "2027-01-31")
        onNodeWithText("Save").performScrollTo().performClick()
        onNodeWithText("Rent, ₹12,000").assertExists()
        pressNamed("Rent is paid")
        assertEquals("2027-02-28", model.state.bills.single().due.toString())
        assertEquals(12_000_00L, model.state.spending.single().paise)
        // Changing the name must not forget the 31st.
        press("Rent, ₹12,000")
        write("What", "Flat")
        onNodeWithText("Save").performScrollTo().performClick()
        assertEquals("Flat" to 31, model.state.bills.single().run { title to day })
        pressNamed("Flat is paid")
        assertEquals("2027-03-31", model.state.bills.single().due.toString())
        onNodeWithText("Undo").performClick()
        assertEquals("2027-02-28" to 1, model.state.bills.single().due.toString() to model.state.spending.size)
    }

    @Test
    fun spendingIsWrittenChangedAndDeleted() = start { model ->
        model.everythingOn()
        open("Home")
        writeIn("chai 20", "chai")
        onNodeWithText("Write a name and an amount, such as chai 20").assertExists()
        assertEquals(0, model.state.spending.size)
        onNode(hasSetTextAction() and hasText("chai")).performTextInput(" 20")
        onNodeWithContentDescription("Add to spending").performClick()
        assertEquals(listOf(2000L to SpendKind.FOOD), model.state.spending.map { it.paise to it.kind })
        press("Today, food")
        write("Amount", "25.50")
        onNodeWithText("Fun").performScrollTo().performClick()
        onNodeWithText("Save").performScrollTo().performClick()
        assertEquals(listOf(2550L to SpendKind.FUN), model.state.spending.map { it.paise to it.kind })
        press("Today, fun")
        press("Delete")
        assertEquals(0, model.state.spending.size)
        onNodeWithText("Undo").performClick()
        assertEquals(1, model.state.spending.size)
        pressNamed("Month before")
        onNodeWithText("November 2026").assertExists()
        onNodeWithText("₹0").assertExists()
    }

    @Test
    fun eachTimeOfAMedicineIsTickedOnItsOwn() = start { model ->
        model.everythingOn()
        model.setEnergy(0)
        open("My day")
        press("Add a medicine")
        write("What", "Vitamin D")
        write("At", "8 am, nine")
        onNodeWithText("Save").assertIsNotEnabled()
        write("At", "9 pm, 8 am")
        onNodeWithText("Save").performScrollTo().performClick()
        pressNamed("Vitamin D, 9 pm")
        assertEquals(mapOf(today to setOf(LocalTime(21, 0))), model.state.medicines.single().taken)
        assertEquals(1, model.state.stillOpen(today, LocalTime(22, 30))?.doses)
        open("Today")
        onNodeWithText("My day: 1 medicine", substring = true).assertExists()
    }

    @Test
    fun doneOnAReminderTicksTheRightTime() = start { model ->
        model.everythingOn()
        model.change { it.saveMedicine(Medicine("m", "Vitamin D", times = listOf(eight, LocalTime(23, 55)))) }
        val late = model.takeReminders(LocalDateTime(2026, 12, 27, 23, 55)).single()
        model.dayIs(LocalDate(2026, 12, 28))
        model.finish(late.id)
        assertEquals(mapOf(today to setOf(LocalTime(23, 55))), model.state.medicines.single().taken)
    }

    @Test
    fun aBirthdayIsAddedInTheCalendarAndComesUp() = start { model ->
        open("Calendar")
        pressNamed("Thursday 31 Dec")
        press("Add a birthday")
        write("Who", "Anna")
        write("Born in", "2006")
        onNodeWithText("Save").performScrollTo().performClick()
        assertEquals(Triple(12, 31, 2006), model.state.birthdays.single().run { Triple(month, day, year) })
        onNodeWithContentDescription("Thursday 31 Dec, Anna turns 20").assertExists()
        press("Week")
        onNodeWithText("Anna turns 20").assertExists()
        open("My day")
        press("Anna turns 20")
        press("Delete")
        assertEquals(0, model.state.birthdays.size)
        onNodeWithText("Undo").performClick()
        assertEquals(1, model.state.birthdays.size)
    }

    @Test
    fun billsAndBirthdaysAreToldOnce() = start { model ->
        model.everythingOn()
        model.change { it.saveBill(Bill("b", "Rent", 12_000_00, today.plusDays(1))).saveBirthday(Birthday("a", "Anna", 12, 27)) }
        val now = LocalDateTime(2026, 12, 27, 9, 0)
        val told = model.dayReminders(now)
        assertEquals(listOf("Rent, ₹12,000" to "Due tomorrow", "Anna's birthday" to "Today"), told.map { it.words(today) })
        model.told(told[0], false, now)
        assertEquals(0, model.dayReminders(LocalDateTime(2026, 12, 27, 9, 59)).size, "It did not work, so it waits")
        assertEquals(2, model.dayReminders(LocalDateTime(2026, 12, 27, 10, 0)).size)
        for (one in told) model.told(one, true, now)
        assertEquals(0, model.dayReminders(LocalDateTime(2026, 12, 27, 20, 0)).size)
    }

    @Test
    fun timeLeftIsAboutNow() = start { model ->
        open("My day")
        onNodeWithContentDescription("Day: 1 hour, 30 minutes left").assertExists()
        onNodeWithContentDescription("Year: 4 days, 1 hour, 30 minutes left").assertExists()
        onNodeWithContentDescription("Week: 1 hour, 30 minutes left").assertExists()
        model.settings { it.copy(parts = it.parts - DayPart.TIME_LEFT) }
        waitForIdle()
        onNodeWithText("Time left").assertDoesNotExist()
    }
}
