package tidewise.core

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.serialization.Serializable

fun LocalDate.plusDays(days: Int): LocalDate = plus(days, DateTimeUnit.DAY)

@Serializable
enum class RepeatKind { DAILY, WEEKLY, MONTHLY }

/**
 * [weekdays] uses 1 for Monday to 7 for Sunday and matters for weekly repeats.
 * [dayOfMonth] matters for monthly ones. Shorter months use their last day.
 */
@Serializable
data class Repeat(
    val kind: RepeatKind,
    val weekdays: Set<Int> = emptySet(),
    val dayOfMonth: Int = 1,
) {
    fun nextAfter(date: LocalDate): LocalDate = when (kind) {
        RepeatKind.DAILY -> date.plusDays(1)
        RepeatKind.WEEKLY -> {
            val days = weekdays.ifEmpty { setOf(date.dayOfWeek.isoDayNumber) }
            (1..7).map(date::plusDays).first { it.dayOfWeek.isoDayNumber in days }
        }
        RepeatKind.MONTHLY -> {
            val first = LocalDate(date.year, date.month, 1)
            val here = dayIn(first)
            if (here > date) here else dayIn(first.plus(1, DateTimeUnit.MONTH))
        }
    }

    fun firstOnOrAfter(date: LocalDate): LocalDate = nextAfter(date.plusDays(-1))

    private fun dayIn(first: LocalDate): LocalDate {
        val last = first.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
        return LocalDate(first.year, first.month, dayOfMonth.coerceIn(1, last.day))
    }

    companion object {
        val Daily = Repeat(RepeatKind.DAILY)
        fun weekly(vararg days: Int) = Repeat(RepeatKind.WEEKLY, weekdays = days.toSet())
        fun monthly(day: Int) = Repeat(RepeatKind.MONTHLY, dayOfMonth = day)
    }
}
