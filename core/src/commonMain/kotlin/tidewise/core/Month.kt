package tidewise.core

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

fun LocalDate.firstOfMonth(): LocalDate = LocalDate(year, month, 1)
fun LocalDate.plusMonths(months: Int): LocalDate = plus(months, DateTimeUnit.MONTH)

/** The whole weeks, Monday to Sunday, that hold the month of [date]. */
fun monthOf(date: LocalDate): List<LocalDate> {
    val first = date.firstOfMonth()
    val last = first.plusMonths(1).plusDays(-1)
    return generateSequence(weekOf(first)) { week -> week.last().plusDays(1).takeIf { it <= last }?.let(::weekOf) }.flatten().toList()
}

/** [coming] holds repeats that are not tasks yet. */
data class CalendarDay(val date: LocalDate, val tasks: List<Task>, val coming: List<Task>, val birthdays: List<Birthday> = emptyList())

private val byTime = compareBy<Task>({ it.done }, { it.time == null }, { it.time }, { !it.important }, { it.effort }, { it.id })

/** What stands on each of these [days], which follow each other. */
fun PlannerState.calendar(days: List<LocalDate>, today: LocalDate): List<CalendarDay> {
    val moves = suggestions(today)
    val here = tasks.groupBy { if (it.done) it.doneOn ?: it.date else moves[it.id] ?: it.date }
    val coming = tasks.asSequence().filter { !it.done }.flatMap { task ->
        val rule = task.repeat ?: return@flatMap emptySequence()
        // The same start as when it is finished, so nothing is promised that will not come.
        generateSequence(rule.nextAfter(maxOf(task.scheduled, today)), rule::nextAfter).takeWhile { it <= days.last() }
            .filter { it >= days.first() && it != task.date }.map { it to task }
    }.groupBy({ it.first }, { it.second })
    return days.map { CalendarDay(it, here[it].orEmpty().sortedWith(byTime), coming[it].orEmpty().sortedWith(byTime), birthdaysOn(it)) }
}
