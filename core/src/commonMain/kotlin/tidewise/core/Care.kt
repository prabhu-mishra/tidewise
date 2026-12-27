package tidewise.core

import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
enum class Care { WATER, SLEEP, MOOD, MOVEMENT }

/** [energy] is the tide offered after such a night. */
@Serializable
enum class Sleep(val energy: Int) { BAD(30), OKAY(60), GOOD(90) }

@Serializable
enum class Mood { DOWN, EVEN, BRIGHT }

@Serializable
data class DayCare(
    val cups: Int = 0,
    val sleep: Sleep? = null,
    val mood: Mood? = null,
    val moved: Int = 0,
    val focused: Int = 0,
)

fun PlannerState.careOn(date: LocalDate): DayCare = care[date] ?: DayCare()

fun PlannerState.changeCare(date: LocalDate, edit: (DayCare) -> DayCare): PlannerState {
    val next = edit(careOn(date)).let { it.copy(cups = it.cups.coerceIn(0, 40), moved = it.moved.coerceIn(0, 1440), focused = it.focused.coerceIn(0, 1440)) }
    return copy(care = if (next == DayCare()) care - date else care + (date to next))
}

/** The tide to offer after this night, or null when the day is already planned for that level. */
fun PlannerState.tideAfter(sleep: Sleep, today: LocalDate): Int? =
    sleep.energy.takeIf { levelOf(it) != levelOf(energyOn(today)) }

/** What is usual. A part is null until there are enough days to say something. */
data class CareSummary(val cups: Int?, val moved: Int?, val focused: Int?, val energyByMood: Map<Mood, Int>) {
    val empty: Boolean get() = cups == null && moved == null && focused == null && energyByMood.isEmpty()
}

private const val ENOUGH_DAYS = 7

fun PlannerState.careSummary(today: LocalDate): CareSummary {
    val recent = care.filterKeys { it <= today && it > today.plusDays(-35) }
    fun usual(pick: (DayCare) -> Int): Int? {
        val days = recent.values.map(pick).filter { it > 0 }.sorted()
        return if (days.size < ENOUGH_DAYS) null else days[days.size / 2]
    }
    fun usualMinutes(): Int? {
        val days = (0..34).map { movedOn(today.plusDays(-it)) }.filter { it > 0 }.sorted()
        return if (days.size < ENOUGH_DAYS) null else days[days.size / 2]
    }
    val moods = recent.filter { (date, day) -> day.mood != null && date in energy }
    return CareSummary(
        usual { it.cups }, usualMinutes(), usual { it.focused },
        if (moods.size < ENOUGH_DAYS) emptyMap()
        else moods.entries.groupBy({ it.value.mood!! }, { energyOn(it.key) }).mapValues { it.value.average().toInt() },
    )
}
