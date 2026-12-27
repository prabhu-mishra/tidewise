package tidewise.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MedicineTest {
    private val today = LocalDate(2026, 12, 28)
    private val eight = LocalTime(8, 0)
    private val late = LocalTime(23, 55)
    private val state = PlannerState(lastDay = today, settings = Settings(parts = DayPart.entries.toSet())).saveMedicine(Medicine("m", "Vitamin D", "1 tablet", listOf(late, eight, eight)))
    private fun PlannerState.due(at: String, sent: Reminders = Reminders()) = dueReminders(LocalDateTime.parse(at), sent)

    @Test
    fun everyTimeIsTickedOnItsOwn() {
        assertEquals(listOf(eight, late), state.medicines.single().times)
        val taken = state.toggleDose("m", today, eight, today)
        assertEquals(listOf(late), taken.openDoses(today).map { it.time })
        assertEquals(2, taken.openDoses(today.plusDays(1)).size)
        assertEquals(state, taken.toggleDose("m", today, eight, today))
        assertEquals(state, state.toggleDose("m", today.plusDays(1), eight, today))
    }

    @Test
    fun everyTimeRemindsOnce() {
        assertTrue(state.due("2026-12-28T07:59").isEmpty())
        val first = state.due("2026-12-28T08:00").single()
        assertEquals("Vitamin D, 1 tablet", first.title)
        val sent = Reminders().afterSending(listOf(first))
        assertTrue(state.due("2026-12-28T08:01", sent).isEmpty())
        assertEquals(1, state.due("2026-12-28T23:55", sent).size)
        assertEquals(1, state.due("2026-12-29T08:00", sent).size, "Tomorrow it comes again")
        assertTrue(state.toggleDose("m", today, eight, today).due("2026-12-28T08:00").isEmpty())
        assertTrue(state.saveMedicine(state.medicines.single().copy(days = setOf(3))).due("2026-12-28T08:00").isEmpty())
    }

    @Test
    fun doneAfterMidnightBelongsToTheDayBefore() {
        val task = state.due("2026-12-28T23:56").single()
        val waiting = Reminders().afterSending(listOf(task)).snooze(task.id, LocalDateTime.parse("2026-12-28T23:56"))
        val again = state.due("2026-12-29T00:06", waiting).single()
        assertEquals(task.id, again.id)
        assertEquals(today to late, state.doseOf(again.id, today.plusDays(1))?.let { it.date to it.time })
        assertNull(state.toggleDose("m", today, late, today).doseOf(task.id, today))
        assertNull(state.doseOf("habit m", today))
    }

    @Test
    fun aLowTideChangesNothing() {
        val low = state.setEnergy(today, 0)
        assertEquals(state.openDoses(today).map { it.time }, low.openDoses(today).map { it.time })
        assertEquals("Vitamin D, 1 tablet", low.due("2026-12-28T08:00").single().title)
    }

    @Test
    fun namesCanBeHiddenAndThePartTurnedOff() {
        fun with(edit: (Settings) -> Settings) = state.copy(settings = edit(state.settings))
        assertEquals("Time for your medicine", with { it.copy(hideMedicine = true) }.due("2026-12-28T08:00").single().title)
        assertTrue(with { it.copy(parts = it.parts - DayPart.MEDICINE) }.due("2026-12-28T08:00").isEmpty())
        assertTrue(with { it.copy(places = emptySet()) }.due("2026-12-28T08:00").isEmpty())
        assertTrue(with { it.copy(reminders = false) }.due("2026-12-28T08:00").isEmpty())
    }

    @Test
    fun todayCountsOnlyWhatIsDue() {
        assertNull(state.stillOpen(today, LocalTime(7, 0)))
        assertEquals(1, state.stillOpen(today, LocalTime(9, 0))?.doses)
        assertNull(state.toggleDose("m", today, eight, today).stillOpen(today, LocalTime(9, 0)))
    }
}
