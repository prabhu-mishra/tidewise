package tidewise.core

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.serialization.Serializable

/** The parts of My day. Each can be turned off. */
@Serializable
enum class DayPart { TIME_LEFT, WEEK, HABITS, SELF_CARE, MEDICINE, FITNESS, TRACKERS, COMING_UP, TASKS }

/** The screens that can be turned off. */
@Serializable
enum class Place { MY_DAY, WEEK, NOTES, VOYAGE, LOGBOOK, HOME }

/** The halves of Home. Each can be turned off. */
@Serializable
enum class HomePart { SHOPPING, MONEY }

/** [days] uses 1 for Monday to 7 for Sunday. [small] is what is enough on a low day. */
@Serializable
data class Habit(
    val id: String,
    val title: String,
    val days: Set<Int> = (1..7).toSet(),
    val small: String = "",
    val remindAt: LocalTime? = null,
    val done: Set<LocalDate> = emptySet(),
    val sign: Sign? = null,
) {
    fun isOn(date: LocalDate): Boolean = date.dayOfWeek.isoDayNumber in days
    fun titleAt(level: Level): String = if (level == Level.LOW && small.isNotBlank()) small else title
    fun timesIn(week: List<LocalDate>): Int = week.count { it in done }
}

@Serializable
enum class Half { MORNING, EVENING }

/** One step of a routine. A [needed] one is also shown on low days. */
@Serializable
data class RoutineStep(val id: String, val title: String, val half: Half, val needed: Boolean = false, val done: Set<LocalDate> = emptySet())

@Serializable
data class Workout(val id: String, val title: String, val date: LocalDate, val minutes: Int = 30, val effort: Effort = Effort.MEDIUM, val done: Boolean = false)

@Serializable
enum class TrackerKind { COUNT, YES, SCALE, MINUTES }

@Serializable
data class Tracker(val id: String, val title: String, val kind: TrackerKind, val values: Map<LocalDate, Int> = emptyMap(), val sign: Sign? = null) {
    fun on(date: LocalDate): Int = values[date] ?: 0

    fun with(date: LocalDate, value: Int): Tracker {
        val most = when (kind) { TrackerKind.COUNT -> 99; TrackerKind.YES -> 1; TrackerKind.SCALE -> 5; TrackerKind.MINUTES -> 1440 }
        val next = value.coerceIn(0, most)
        return copy(values = if (next == 0) values - date else values + (date to next))
    }
}

/** Monday to Sunday around [date]. */
fun weekOf(date: LocalDate): List<LocalDate> {
    val monday = date.minus(date.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)
    return (0..6).map(monday::plusDays)
}

internal fun <T> Set<T>.toggle(item: T): Set<T> = if (item in this) this - item else this + item

/** Adds [item], or replaces the one with the same id. */
internal fun <T> List<T>.with(item: T, id: (T) -> String): List<T> =
    if (any { id(it) == id(item) }) map { if (id(it) == id(item)) item else it } else this + item

fun PlannerState.saveHabit(habit: Habit) = copy(habits = habits.with(habit) { it.id })
fun PlannerState.removeHabit(id: String) = copy(habits = habits.filter { it.id != id })

/** Only for days that have come, and only on the days of the habit. */
fun PlannerState.toggleHabit(id: String, date: LocalDate, today: LocalDate): PlannerState =
    copy(habits = habits.map { if (it.id == id && date <= today && it.isOn(date)) it.copy(done = it.done.toggle(date)) else it })

fun PlannerState.saveStep(step: RoutineStep) = copy(routine = routine.with(step) { it.id })
fun PlannerState.removeStep(id: String) = copy(routine = routine.filter { it.id != id })
fun PlannerState.toggleRoutine(id: String, date: LocalDate, today: LocalDate): PlannerState =
    copy(routine = routine.map { if (it.id == id && date <= today) it.copy(done = it.done.toggle(date)) else it })

/** On a low day only what is needed, if anything is marked. */
fun PlannerState.routineFor(half: Half, level: Level): List<RoutineStep> {
    val steps = routine.filter { it.half == half }
    return if (level == Level.LOW && steps.any { it.needed }) steps.filter { it.needed } else steps
}

fun PlannerState.saveWorkout(workout: Workout) = copy(workouts = workouts.with(workout.copy(minutes = workout.minutes.coerceIn(MINUTES_RANGE))) { it.id })
fun PlannerState.removeWorkout(id: String) = copy(workouts = workouts.filter { it.id != id })
fun PlannerState.toggleWorkout(id: String, today: LocalDate): PlannerState =
    copy(workouts = workouts.map { if (it.id == id && it.date <= today) it.copy(done = !it.done) else it })

/** All movement of a day: what was written down by hand, and the workouts. */
fun PlannerState.movedOn(date: LocalDate): Int = careOn(date).moved + workouts.filter { it.done && it.date == date }.sumOf { it.minutes }

/** The first day of each of the last [weeks] weeks with its minutes, oldest first. */
fun PlannerState.movedByWeek(today: LocalDate, weeks: Int = 8): List<Pair<LocalDate, Int>> =
    (weeks - 1 downTo 0).map { back -> weekOf(today.plusDays(-7 * back)).let { week -> week.first() to week.sumOf(::movedOn) } }

fun PlannerState.saveTracker(tracker: Tracker) = copy(trackers = trackers.with(tracker) { it.id })
fun PlannerState.removeTracker(id: String) = copy(trackers = trackers.filter { it.id != id })
fun PlannerState.track(id: String, date: LocalDate, value: Int, today: LocalDate): PlannerState =
    copy(trackers = trackers.map { if (it.id == id && date <= today) it.with(date, value) else it })

const val COMING_DAYS = 30

fun PlannerState.comingUp(today: LocalDate): List<Task> =
    tasks.filter { !it.done && it.date > today && it.date <= today.plusDays(COMING_DAYS) && (it.time != null || it.important) }
        .sortedWith(compareBy({ it.date }, { it.time == null }, { it.time }, { it.title }))

/** Brings every missed appointment to today. */
fun PlannerState.bringMissed(today: LocalDate): PlannerState = missed(today).fold(this) { state, task -> state.moveTo(task.id, today, today) }

/** What is still open in My day. [doses] counts the medicine whose time has come. */
data class StillOpen(val habits: Int, val routine: Half?, val doses: Int = 0)

private val EVENING = LocalTime(16, 0)

fun PlannerState.stillOpen(today: LocalDate, now: LocalTime): StillOpen? {
    if (Place.MY_DAY !in settings.places) return null
    val left = if (DayPart.HABITS in settings.parts) habits.count { it.isOn(today) && today !in it.done } else 0
    val half = if (now < EVENING) Half.MORNING else Half.EVENING
    val routineLeft = DayPart.SELF_CARE in settings.parts && routineFor(half, levelOf(energyOn(today))).any { today !in it.done }
    val doses = openDoses(today).count { it.time <= now }
    return StillOpen(left, half.takeIf { routineLeft }, doses).takeIf { left > 0 || routineLeft || doses > 0 }
}

private const val HABIT = "habit "

/** Habits with a time look like tasks to the reminders. */
internal fun PlannerState.habitsToRemind(date: LocalDate): List<Task> =
    if (Place.MY_DAY !in settings.places || DayPart.HABITS !in settings.parts) emptyList()
    else habits.filter { it.remindAt != null && it.isOn(date) && date !in it.done }
        .map { Task(HABIT + it.id, it.titleAt(levelOf(energyOn(date))), date, it.remindAt, fixed = true) }

/** The habit behind a reminder, or null when it was for a task. */
fun PlannerState.habitOf(taskId: String): Habit? = habits.firstOrNull { HABIT + it.id == taskId }
