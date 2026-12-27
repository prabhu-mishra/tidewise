package tidewise.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

class SearchTest {
    private val today = LocalDate(2026, 12, 28)
    private val everything = Settings(parts = DayPart.entries.toSet(), places = Place.entries.toSet())
    private val empty = PlannerState(lastDay = today, settings = everything)
    private fun PlannerState.names(words: String) = search(words, today).values.flatten().map { it.title }

    @Test
    fun everyWordHasToBeThereInAnyOrderAndCase() {
        val state = empty.writeMemo("n", "Gifts\nfor Anna: a scarf", LocalDateTime(2026, 12, 20, 9, 0)).add(Task("t", "Call Anna", today))
        assertEquals(listOf("Call Anna", "Gifts"), state.names("anna"))
        assertEquals(mapOf(FoundKind.NOTE to listOf(Found(FoundKind.NOTE, "n", "Gifts", "for Anna: a scarf"))), state.search("ANNA  gift", today))
        assertEquals(emptyList(), state.names("anna zebra"))
        assertTrue(state.search("  ", today).isEmpty())
    }

    @Test
    fun aStepFindsItsTask() {
        val state = empty.add(Task("t", "Pack", today, steps = listOf(Step("Socks"), Step("A torch"))))
        assertEquals(listOf(Found(FoundKind.TASK, "t", "Pack", "A torch")), state.search("torch", today).getValue(FoundKind.TASK))
        assertEquals("", state.search("pack", today).getValue(FoundKind.TASK).single().line)
    }

    private val rice = empty.add(Task("t", "Rice", today)).add(Task("d", "Rice", today)).finish("d", today)
        .writeMemo("n", "Rice", LocalDateTime(2026, 12, 20, 9, 0)).saveBirthday(Birthday("b", "Rice", 1, 5)).saveBill(Bill("i", "Rice", 100, today))
        .saveHabit(Habit("h", "Rice")).saveMedicine(Medicine("m", "Rice", times = listOf(LocalTime(8, 0)))).addShopping(listOf("Rice" to "1 kg")) { "s" }
        .saveSpend(Spend("p", "Rice", 100, today))

    @Test
    fun allKindsAreFoundInTheirOrder() {
        assertEquals(FoundKind.entries.toList(), rice.search("rice", today).keys.toList())
        assertEquals(listOf("t", "n", "b", "i", "h", "m", "s", "p", "d"), rice.search("rice", today).values.flatten().map { it.id })
    }

    @Test
    fun whatIsTurnedOffIsNotFound() {
        val off = rice.copy(settings = Settings(places = emptySet()))
        assertEquals(setOf(FoundKind.TASK, FoundKind.BIRTHDAY, FoundKind.FINISHED), off.search("rice", today).keys)
        val usual = rice.copy(settings = Settings(places = setOf(Place.HOME, Place.MY_DAY), parts = setOf(DayPart.HABITS), home = setOf(HomePart.SHOPPING)))
        assertEquals(setOf(FoundKind.TASK, FoundKind.BIRTHDAY, FoundKind.HABIT, FoundKind.SHOPPING, FoundKind.FINISHED), usual.search("rice", today).keys)
    }

    @Test
    fun namesThatStartWithTheWordComeFirst() {
        val state = empty.add(Task("a", "Buy tea", today)).add(Task("b", "Tea with Sam", today.plusDays(9))).add(Task("c", "Team lunch", today.plusDays(2)))
        assertEquals(listOf("Team lunch", "Tea with Sam", "Buy tea"), state.names("tea"))
    }

    @Test
    fun theLatestSpendingComesFirst() {
        val state = (0..5).fold(empty) { all, n -> all.saveSpend(Spend("s$n", "Chai", 2000, today.plusDays(if (n == 5) -9 else -n / 2))) }
        assertEquals(listOf("s1", "s0", "s3", "s2", "s4", "s5"), state.search("chai", today).getValue(FoundKind.SPENDING).map { it.id })
    }
}
