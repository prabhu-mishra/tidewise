package tidewise.core

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

class RemindTest {
    private fun at(text: String) = LocalDateTime.parse(text)
    private fun timed(id: String, time: String, date: String = "2026-12-27") = Task(id, id, day(date), LocalTime.parse(time))
    private fun PlannerState.ids(now: String, reminders: Reminders = Reminders()) = dueReminders(at(now), reminders).map { it.id }

    @Test
    fun comesOnceTenMinutesBefore() {
        val state = stateOf(timed("doctor", "15:00"), task("plain"))
        assertEquals(emptyList(), state.ids("2026-12-27T14:49"))
        assertEquals(listOf("doctor"), state.ids("2026-12-27T14:50"))
        val sent = Reminders().afterSending(state.tasks.take(1))
        for (minute in 50..59) assertEquals(emptyList(), state.ids("2026-12-27T14:$minute", sent))
    }

    @Test
    fun comesBeforeMidnightForAnEarlyTask() {
        val state = stateOf(timed("train", "00:05", "2026-12-28"))
        assertEquals(emptyList(), state.ids("2026-12-27T23:54"))
        assertEquals(listOf("train"), state.ids("2026-12-27T23:55"))
    }

    @Test
    fun comesLateAfterSleepingButNotForever() {
        val state = stateOf(timed("doctor", "15:00"))
        assertEquals(listOf("doctor"), state.ids("2026-12-27T15:15"))
        assertEquals(emptyList(), state.ids("2026-12-27T15:16"))
        assertEquals(emptyList(), state.ids("2026-12-28T14:55"))
    }

    @Test
    fun staysQuietWhenDoneOffOrShownOnAnotherDay() {
        val doctor = timed("doctor", "15:00")
        assertEquals(emptyList(), stateOf(doctor.copy(done = true)).ids("2026-12-27T14:55"))
        val off = stateOf(doctor).copy(settings = Settings(reminders = false))
        assertEquals(emptyList(), off.ids("2026-12-27T14:55"))
        val flexible = stateOf(task("small", 10), doctor.copy(fixed = false, minutes = 120, effort = Effort.HEAVY), energy = 10)
        assertEquals(setOf("doctor"), flexible.suggestions(SUNDAY).keys)
        assertEquals(emptyList(), flexible.ids("2026-12-27T14:55"))
    }

    @Test
    fun aMovedTaskRemindsAgain() {
        val sent = Reminders().afterSending(listOf(timed("doctor", "15:00")))
        assertEquals(listOf("doctor"), stateOf(timed("doctor", "17:00")).ids("2026-12-27T16:50", sent))
    }

    @Test
    fun snoozingBringsItBackOnce() {
        val state = stateOf(timed("doctor", "15:00"))
        val waiting = Reminders().afterSending(state.tasks).snooze("doctor", at("2026-12-27T23:55"))
        assertEquals(emptyList(), state.ids("2026-12-28T00:04", waiting))
        assertEquals(listOf("doctor"), state.ids("2026-12-28T00:05", waiting))
        assertEquals(emptyList(), state.ids("2026-12-28T00:06", waiting.afterSending(state.tasks)))
        assertEquals(emptyList(), stateOf(state.tasks[0].copy(done = true)).ids("2026-12-28T00:05", waiting))
    }

    @Test
    fun followsTheWallClockWhenClocksChange() {
        val state = stateOf(timed("early", "03:05", "2027-03-28"))
        assertEquals(emptyList(), state.ids("2027-03-28T01:55"))
        assertEquals(listOf("early"), state.ids("2027-03-28T03:00"))
        assertEquals(5, state.tasks[0].minutesUntilStart(at("2027-03-28T03:00")))
    }
}
