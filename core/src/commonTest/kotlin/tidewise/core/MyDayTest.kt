package tidewise.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MyDayTest {
    /** A Wednesday. */
    private val today = LocalDate(2026, 12, 30)
    private val empty = PlannerState(lastDay = today)
    private val read = Habit("h", "Read a chapter", setOf(1, 3, 5), small = "One page")

    @Test
    fun aHabitIsOnlyTickedOnItsDaysAndNeverAhead() {
        var state = empty.saveHabit(read)
        for (back in 0..2) state = state.toggleHabit("h", today.plusDays(-back), today)
        assertEquals(setOf(LocalDate(2026, 12, 28), today), state.habits.single().done)
        assertEquals(state, state.toggleHabit("h", LocalDate(2027, 1, 1), today))
        assertEquals(2, state.habits.single().timesIn(weekOf(today)))
        assertEquals(setOf(LocalDate(2026, 12, 28)), state.toggleHabit("h", today, today).habits.single().done)
    }

    @Test
    fun aLowDayAsksForTheSmallVersion() {
        assertEquals("One page", read.titleAt(Level.LOW))
        assertEquals("Read a chapter", read.titleAt(Level.MEDIUM))
        assertEquals("Read a chapter", read.copy(small = " ").titleAt(Level.LOW))
    }

    @Test
    fun aHabitRemindsOnceUntilItIsTicked() {
        val state = empty.saveHabit(read.copy(remindAt = LocalTime(20, 0))).setEnergy(today, 10)
        fun due(at: String, state: PlannerState, sent: Reminders = Reminders()) = state.dueReminders(LocalDateTime.parse(at), sent)
        assertTrue(due("2026-12-30T19:59", state).isEmpty())
        assertEquals(1, due("2026-12-30T20:00", state).size)
        val task = due("2026-12-30T20:05", state).single()
        assertEquals("One page", task.title)
        assertEquals("h", state.habitOf(task.id)?.id)
        assertTrue(due("2026-12-30T20:06", state, Reminders().afterSending(listOf(task))).isEmpty())
        assertTrue(due("2026-12-30T20:05", state.toggleHabit("h", today, today)).isEmpty())
        assertTrue(due("2026-12-31T20:05", state).isEmpty(), "Not a day of this habit")
        assertTrue(due("2026-12-30T20:05", state.copy(settings = state.settings.copy(parts = emptySet()))).isEmpty())
    }

    @Test
    fun aLowDayKeepsOnlyTheNeededSteps() {
        val wash = RoutineStep("a", "Wash", Half.MORNING, needed = true)
        val state = empty.saveStep(wash).saveStep(RoutineStep("b", "Tidy", Half.MORNING)).saveStep(RoutineStep("c", "Read", Half.EVENING))
        assertEquals(listOf("a"), state.routineFor(Half.MORNING, Level.LOW).map { it.id })
        assertEquals(listOf("a", "b"), state.routineFor(Half.MORNING, Level.HIGH).map { it.id })
        assertEquals(listOf("c"), state.routineFor(Half.EVENING, Level.LOW).map { it.id }, "Nothing is marked")
        val ticked = state.toggleRoutine("a", today, today)
        assertTrue(today in ticked.routine.first().done && today.plusDays(1) !in ticked.routine.first().done)
    }

    @Test
    fun workoutsCountOnceAsMovement() {
        val state = empty.changeCare(today) { it.copy(moved = 10) }.saveWorkout(Workout("w", "Walk", today, 30))
        assertEquals(10, state.movedOn(today))
        val done = state.toggleWorkout("w", today)
        assertEquals(40, done.movedOn(today))
        assertEquals(10, done.careOn(today).moved)
        assertEquals(10, done.toggleWorkout("w", today).movedOn(today))
        assertEquals(10, done.removeWorkout("w").movedOn(today))
        val later = state.saveWorkout(Workout("x", "Run", today.plusDays(1), 30))
        assertEquals(later, later.toggleWorkout("x", today))
    }

    @Test
    fun weeksStartOnMonday() {
        val state = empty.saveWorkout(Workout("a", "Walk", LocalDate(2026, 12, 28), 20, done = true))
            .saveWorkout(Workout("b", "Walk", LocalDate(2026, 12, 27), 50, done = true)).saveWorkout(Workout("c", "Walk", today, 99))
        val weeks = state.movedByWeek(today)
        assertEquals(8, weeks.size)
        assertEquals(listOf(LocalDate(2026, 12, 21) to 50, LocalDate(2026, 12, 28) to 20), weeks.takeLast(2))
    }

    @Test
    fun trackersStayWithinTheirKind() {
        fun value(kind: TrackerKind, value: Int) = empty.saveTracker(Tracker("t", "It", kind)).track("t", today, value, today).trackers.single().on(today)
        assertEquals(listOf(99, 1, 5, 1440), TrackerKind.entries.map { value(it, 5000) })
        assertEquals(0, value(TrackerKind.COUNT, -1))
        assertEquals(emptyMap(), empty.saveTracker(Tracker("t", "It", TrackerKind.SCALE)).track("t", today, 4, today).track("t", today, 0, today).trackers.single().values)
        assertEquals(0, empty.saveTracker(Tracker("t", "It", TrackerKind.COUNT)).track("t", today.plusDays(1), 3, today).trackers.single().on(today.plusDays(1)))
    }

    @Test
    fun onlyAppointmentsAndImportantTasksComeUp() {
        fun on(id: String, days: Int, time: LocalTime? = null, important: Boolean = false, done: Boolean = false) = Task(id, id, today.plusDays(days), time, important = important, done = done)
        val nine = LocalTime(9, 0)
        val state = empty.copy(tasks = listOf(on("important", 12, important = true), on("dentist", 5, nine), on("plain", 5), on("today", 0, nine), on("done", 4, nine, done = true), on("far", 31, nine), on("last", 30, nine)))
        assertEquals(listOf("dentist", "important", "last"), state.comingUp(today).map { it.id })
    }

    @Test
    fun missedAppointmentsComeToTodayTogether() {
        val state = empty.copy(tasks = listOf(Task("a", "A", today.plusDays(-1), LocalTime(9, 0), fixed = true), Task("b", "B", today.plusDays(-3), LocalTime(9, 0), fixed = true), Task("c", "C", today.plusDays(1))))
        assertEquals(listOf(today, today, today.plusDays(1)), state.bringMissed(today).tasks.map { it.date })
    }

    @Test
    fun todayTellsWhatIsStillOpen() {
        val state = empty.saveHabit(read).saveHabit(Habit("i", "Swim", setOf(2))).saveStep(RoutineStep("a", "Wash", Half.MORNING)).saveStep(RoutineStep("c", "Read", Half.EVENING))
        val morning = LocalTime(9, 0)
        assertEquals(StillOpen(1, Half.MORNING), state.stillOpen(today, morning))
        assertEquals(StillOpen(1, Half.EVENING), state.stillOpen(today, LocalTime(16, 0)))
        val ticked = state.toggleHabit("h", today, today).toggleRoutine("a", today, today)
        assertNull(ticked.stillOpen(today, morning))
        assertNull(state.copy(settings = state.settings.copy(places = emptySet())).stillOpen(today, morning))
        assertEquals(StillOpen(0, Half.MORNING), state.copy(settings = state.settings.copy(parts = setOf(DayPart.SELF_CARE))).stillOpen(today, morning))
    }
}
