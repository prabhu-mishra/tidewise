package tidewise.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber

const val PATTERN_DAYS = 35
private const val ENTRIES_NEEDED = 7
private const val CLEAR_DIFFERENCE = 8

/** Weekdays use 1 for Monday to 7 for Sunday. */
data class Patterns(
    val days: List<Pair<LocalDate, Int?>>,
    val averages: Map<Int, Int>,
    val enoughEntries: Boolean,
    val lowest: Int?,
    val highest: Int?,
)

fun PlannerState.patterns(today: LocalDate): Patterns {
    val days = (PATTERN_DAYS - 1 downTo 0).map { ago -> today.plusDays(-ago).let { it to energy[it] } }
    val entries = days.mapNotNull { (date, value) -> value?.let { date.dayOfWeek.isoDayNumber to it } }
    val averages = entries.groupBy({ it.first }, { it.second }).mapValues { (_, values) -> values.average() }
    val low = averages.minByOrNull { it.value }
    val high = averages.maxByOrNull { it.value }
    val enough = entries.size >= ENTRIES_NEEDED
    val clear = enough && low != null && high != null && high.value - low.value >= CLEAR_DIFFERENCE
    return Patterns(
        days = days,
        averages = averages.mapValues { it.value.toInt() },
        enoughEntries = enough,
        lowest = low?.key.takeIf { clear },
        highest = high?.key.takeIf { clear },
    )
}
