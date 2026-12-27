package tidewise.core

import kotlinx.datetime.LocalDateTime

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

/** The tasks to remind about now. A habit has a time to be reminded at, so it comes at that very minute. */
fun PlannerState.dueReminders(now: LocalDateTime, reminders: Reminders): List<Task> {
    if (!settings.reminders) return emptyList()
    val minute = now.wallMinutes()
    val moved = suggestions(now.date).keys
    return (tasks + habitsToRemind(now.date)).filter { task ->
        val start = task.start()?.wallMinutes()
        val back = reminders.later[task.id]
        when {
            task.done || task.id in moved -> false
            back != null -> minute >= back
            start == null || task.reminderKey() in reminders.sent -> false
            else -> minute in start - (if (habitOf(task.id) != null) 0 else settings.remindBefore)..start + LATE
        }
    }.sortedBy { it.start() }
}

/** Minutes until the task starts. Negative once it has started. */
fun Task.minutesUntilStart(now: LocalDateTime): Int? = start()?.let { (it.wallMinutes() - now.wallMinutes()).toInt() }
