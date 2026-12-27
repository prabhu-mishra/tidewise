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

    private fun PlannerState.next(now: String, reminders: Reminders = Reminders()) = nextReminder(at(now), reminders)

    @Test
    fun theNextOneIsKnownAhead() {
        val state = stateOf(timed("doctor", "15:00"), timed("train", "00:05", "2027-02-01"), task("plain"))
        assertEquals(at("2026-12-27T14:50"), state.next("2026-12-27T08:00"))
        assertEquals(at("2027-01-31T23:55"), state.next("2026-12-27T14:50"))
        assertEquals(at("2027-01-31T23:55"), state.next("2026-12-27T08:00", Reminders().afterSending(state.tasks.take(1))), "Already said")
        assertEquals(null, stateOf(task("plain")).next("2026-12-27T08:00"))
        assertEquals(null, state.copy(settings = Settings(reminders = false)).next("2026-12-27T08:00"))
        assertEquals(at("2026-12-27T15:03"), state.next("2026-12-27T14:53", Reminders().afterSending(state.tasks.take(1)).snooze("doctor", at("2026-12-27T14:53"))))
    }

    @Test
    fun habitsMedicineBillsAndBirthdaysAreKnownAheadToo() {
        val all = stateOf().copy(settings = Settings(parts = DayPart.entries.toSet(), places = Place.entries.toSet()))
        // 27 December 2026 is a Sunday.
        assertEquals(at("2026-12-30T20:00"), all.saveHabit(Habit("h", "Read", setOf(3), remindAt = LocalTime(20, 0))).next("2026-12-27T08:00"))
        assertEquals(at("2026-12-28T08:00"), all.saveMedicine(Medicine("m", "D", times = listOf(LocalTime(8, 0)))).next("2026-12-27T08:00"))
        assertEquals(at("2026-12-30T09:00"), all.saveBill(Bill("b", "Rent", 100, day("2026-12-31"))).next("2026-12-27T10:00"))
        assertEquals(at("2026-12-29T09:00"), all.saveBirthday(Birthday("a", "Anna", 1, 5, before = 7)).next("2026-12-27T10:00"))
        assertEquals(at("2027-01-04T09:00"), all.saveBirthday(Birthday("a", "Anna", 6, 5)).next("2026-12-27T10:00"), "Looks again later")
    }

    @Test
    fun wakingAtEachNextTimeMissesNothing() {
        val state = stateOf(timed("a", "09:00"), timed("b", "09:04"), timed("c", "21:30"), timed("d", "00:10", "2026-12-28"))
            .saveHabit(Habit("h", "Read", remindAt = LocalTime(9, 0)))
        var now = at("2026-12-27T06:00"); var reminders = Reminders(); val said = mutableListOf<String>()
        while (true) {
            now = state.nextReminder(now, reminders)?.takeIf { it < at("2026-12-28T06:00") } ?: break
            val due = state.dueReminders(now, reminders)
            said += due.map { "${it.id} ${now.time}" }
            reminders = reminders.afterSending(due)
        }
        assertEquals(listOf("a 08:50", "b 08:54", "habit h 09:00", "c 21:20", "d 00:00"), said)
    }
}
