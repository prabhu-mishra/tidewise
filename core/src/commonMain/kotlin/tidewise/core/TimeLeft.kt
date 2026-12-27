package tidewise.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.periodUntil

enum class Stretch { YEAR, MONTH, WEEK, DAY }

/** [part] goes from 1 at the start to almost 0 at the end. */
data class TimeLeft(val months: Int, val days: Int, val hours: Int, val minutes: Int, val seconds: Int, val part: Float)

private const val DAY_SECONDS = 86_400

/** What is left of the year, month, week or day, by the clock on the wall. */
fun timeLeft(stretch: Stretch, now: LocalDateTime): TimeLeft {
    val today = now.date
    val gone = now.time.toSecondOfDay()
    val (start, end) = when (stretch) {
        Stretch.YEAR -> LocalDate(today.year, 1, 1) to LocalDate(today.year + 1, 1, 1)
        Stretch.MONTH -> today.firstOfMonth().let { it to it.plusMonths(1) }
        Stretch.WEEK -> weekOf(today).first().let { it to it.plusDays(7) }
        Stretch.DAY -> today to today.plusDays(1)
    }
    val left = today.daysUntil(end).toLong() * DAY_SECONDS - gone
    // Whole days are counted from the next midnight on.
    val rest = if (stretch == Stretch.DAY) left.toInt() else (DAY_SECONDS - gone) % DAY_SECONDS
    val from = if (gone == 0) today else today.plusDays(1)
    val months = if (stretch == Stretch.YEAR) from.periodUntil(end).let { it.years * 12 + it.months } else 0
    val days = if (stretch == Stretch.DAY) 0 else from.plusMonths(months).daysUntil(end)
    return TimeLeft(months, days, rest / 3600, rest / 60 % 60, rest % 60, left.toFloat() / (start.daysUntil(end).toLong() * DAY_SECONDS))
}
