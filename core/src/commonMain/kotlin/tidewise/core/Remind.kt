package tidewise.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/** Minutes after the start during which a late reminder still helps. */
private const val LATE = 15
const val SNOOZE = 10
val REMIND_CHOICES = listOf(0, 5, 10, 30, 60)

/** Minutes on the wall clock, so the days around a clock change count like any other. */
private fun LocalDateTime.wallMinutes(): Long = date.toEpochDays() * 1440L + hour * 60 + minute

private fun Task.start(): LocalDateTime? = time?.let { LocalDateTime(date, it) }

/** Changes when the task moves, so a moved task reminds again. */
private fun Task.reminderKey() = "$id ${start()}"

/** What was already sent, and what should come back at a later minute. */
data class Reminders(val sent: Set<String> = emptySet(), val later: Map<String, Long> = emptyMap()) {
    fun afterSending(tasks: List<Task>): Reminders =
        Reminders(sent + tasks.map { it.reminderKey() }, later - tasks.map { it.id }.toSet())

    fun snooze(id: String, now: LocalDateTime): Reminders = copy(later = later + (id to now.wallMinutes() + SNOOZE))
}

/** The tasks to remind about now. A habit or medicine has a time to be reminded at, so it comes at that very minute. */
fun PlannerState.dueReminders(now: LocalDateTime, reminders: Reminders): List<Task> {
    if (!settings.reminders) return emptyList()
    val minute = now.wallMinutes()
    val moved = suggestions(now.date).keys
    return (tasks + habitsToRemind(now.date) + dosesToRemind(now.date)).filter { task ->
        val start = task.start()?.wallMinutes()
        val back = reminders.later[task.id]
        when {
            task.done || task.id in moved -> false
            back != null -> minute >= back
            start == null || task.reminderKey() in reminders.sent -> false
            else -> minute in start - (if (habitOf(task.id) != null || doseOf(task.id, now.date) != null) 0 else settings.remindBefore)..start + LATE
        }
    }.sortedBy { it.start() }
}

/** Minutes until the task starts. Negative once it has started. */
fun Task.minutesUntilStart(now: LocalDateTime): Int? = start()?.let { (it.wallMinutes() - now.wallMinutes()).toInt() }

/** From this time on, bills and birthdays are told about. */
private val MORNING = LocalTime(9, 0)

/** A reminder about a whole day. Exactly one of [bill] and [birthday] is set. */
data class DayReminder(val date: LocalDate, val bill: Bill? = null, val birthday: Birthday? = null)

private fun Bill.wantsReminder(today: LocalDate): Boolean {
    val last = reminded
    val eve = due.plusDays(-1)
    // When neither day had one, it still comes once afterwards.
    return if (today <= due) today >= eve && last != today else last == null || last < eve
}

private fun Birthday.wantsReminder(today: LocalDate): Boolean = nextFrom(today).let { today >= it.plusDays(-before) && reminded != it }

/** Bills and birthdays to tell about now. What was told is kept in the state, so a restart does not repeat it. */
fun PlannerState.dayReminders(now: LocalDateTime): List<DayReminder> {
    if (!settings.reminders || now.time < MORNING) return emptyList()
    val money = Place.HOME in settings.places && HomePart.MONEY in settings.home
    return bills.filter { money && it.wantsReminder(now.date) }.map { DayReminder(it.due, bill = it) } +
        birthdays.filter { it.wantsReminder(now.date) }.map { DayReminder(it.nextFrom(now.date), birthday = it) }
}

fun PlannerState.afterTelling(told: DayReminder, today: LocalDate): PlannerState = copy(
    bills = bills.map { if (it.id == told.bill?.id) it.copy(reminded = today) else it },
    birthdays = birthdays.map { if (it.id == told.birthday?.id) it.copy(reminded = told.date) else it },
)
