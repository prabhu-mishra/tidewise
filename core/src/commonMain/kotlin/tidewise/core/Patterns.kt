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

/** A repeating task that was done lately. */
data class Comeback(val title: String, val thisWeek: Int, val recently: Int)

private fun LocalDate.monday(): LocalDate = plusDays(1 - dayOfWeek.isoDayNumber)

private fun PlannerState.repeatsDone(from: LocalDate, today: LocalDate): Map<String, List<Task>> =
    tasks.filter { task -> task.repeat != null && task.done && task.doneOn?.let { it in from..today } == true }.groupBy { it.title.lowercase() }

/** How often each repeating task was done since Monday, by its title in small letters. */
fun PlannerState.timesThisWeek(today: LocalDate): Map<String, Int> = repeatsDone(today.monday(), today).mapValues { it.value.size }

fun PlannerState.comebacks(today: LocalDate): List<Comeback> {
    val week = timesThisWeek(today)
    return repeatsDone(today.plusDays(1 - PATTERN_DAYS), today)
        .map { (key, done) -> Comeback(done.last().title, week[key] ?: 0, done.size) }
        .sortedWith(compareByDescending<Comeback> { it.recently }.thenBy { it.title })
}

const val YEAR_WEEKS = 53

/** The last year in weeks from Monday. The last week ends today. */
fun PlannerState.year(today: LocalDate): List<List<Pair<LocalDate, Int?>>> {
    val first = today.monday().plusDays(-7 * (YEAR_WEEKS - 1))
    return (0 until YEAR_WEEKS).map { week ->
        (0..6).map { first.plusDays(week * 7 + it) }.filter { it <= today }.map { it to energy[it] }
    }
}
