package tidewise.core

import kotlinx.datetime.LocalDate

/** The names of what was [done] on a day, and its [tide] if one was set. */
data class DayLog(val date: LocalDate, val tide: Int?, val done: List<String>)

/** What a week held. It only knows what happened, never what did not. */
data class LookBack(
    val days: List<DayLog>,
    val habits: List<Pair<String, Int>>,
    val moved: Int,
    val focused: Int,
    val goodNights: Int,
    val brightDays: Int,
) {
    val empty: Boolean get() = days.all { it.done.isEmpty() } && habits.isEmpty() && moved == 0 && focused == 0 && goodNights == 0 && brightDays == 0
}

private fun PlannerState.shows(part: DayPart) = Place.MY_DAY in settings.places && part in settings.parts

/** The week from Monday to Sunday around [date]. What is turned off in Settings is left out. */
fun PlannerState.lookBack(date: LocalDate): LookBack {
    val week = weekOf(date)
    val finished = tasks.filter { it.done }.groupBy { it.doneOn ?: it.date }
    val trained = if (shows(DayPart.FITNESS)) workouts.filter { it.done }.groupBy { it.date } else emptyMap()
    val cares = week.map(::careOn)
    return LookBack(
        days = week.map { day -> DayLog(day, energy[day], finished[day].orEmpty().map { it.title } + trained[day].orEmpty().map { it.title }) },
        habits = if (shows(DayPart.HABITS)) habits.map { it.title to it.timesIn(week) }.filter { it.second > 0 } else emptyList(),
        moved = (if (Care.MOVEMENT in settings.care) cares.sumOf { it.moved } else 0) + week.sumOf { day -> trained[day].orEmpty().sumOf { it.minutes } },
        focused = cares.sumOf { it.focused },
        goodNights = if (Care.SLEEP in settings.care) cares.count { it.sleep == Sleep.GOOD } else 0,
        brightDays = if (Care.MOOD in settings.care) cares.count { it.mood == Mood.BRIGHT } else 0,
    )
}

/** The Monday of the first week with anything in it, and never later than this week. */
fun PlannerState.firstWeek(today: LocalDate): LocalDate {
    val known = energy.keys + care.keys + weeks.keys + tasks.mapNotNull { it.doneOn } + workouts.filter { it.done }.map { it.date } + habits.flatMap { it.done }
    return weekOf(minOf(known.minOrNull() ?: today, today)).first()
}

/** Keeps the user's own words about the week around [date]. */
fun PlannerState.writeWeek(date: LocalDate, text: String): PlannerState {
    val monday = weekOf(date).first()
    return copy(weeks = if (text.isBlank()) weeks - monday else weeks + (monday to text))
}
