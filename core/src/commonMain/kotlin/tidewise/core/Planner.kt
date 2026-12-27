package tidewise.core

import kotlinx.datetime.LocalDate
import kotlin.random.Random

fun newId(): String = Random.nextLong(Long.MAX_VALUE).toString(36) + Random.nextInt(1296).toString(36)

private inline fun PlannerState.change(id: String, edit: (Task) -> Task): PlannerState =
    copy(tasks = tasks.map { if (it.id == id) edit(it) else it })

fun PlannerState.find(id: String): Task? = tasks.firstOrNull { it.id == id }

fun PlannerState.add(task: Task): PlannerState = copy(tasks = tasks + task)

fun PlannerState.remove(id: String): PlannerState = copy(tasks = tasks.filter { it.id != id })

fun PlannerState.setEnergy(date: LocalDate, value: Int): PlannerState =
    copy(energy = energy + (date to value.coerceIn(0, 100)))

/** Saves an edited task. Changing the repeat rule restarts the schedule from the task's date. */
fun PlannerState.update(task: Task): PlannerState = change(task.id) { old ->
    if (old.repeat == task.repeat) task else task.copy(scheduled = task.date)
}

fun PlannerState.keepToday(id: String, today: LocalDate): PlannerState =
    change(id) { it.copy(date = today, pinnedOn = today) }

fun PlannerState.moveTo(id: String, date: LocalDate, today: LocalDate): PlannerState =
    change(id) { it.copy(date = date, pinnedOn = date.takeIf { day -> day == today }) }

fun PlannerState.suggestions(today: LocalDate): Map<String, LocalDate> =
    suggest(tasks, energyOn(today), today, settings)

fun PlannerState.missed(today: LocalDate): List<Task> =
    tasks.filter { !it.done && it.date < today }.sortedWith(compareBy({ it.date }, { it.time }))

/** The date of the occurrence after [task], so missed ones never pile up. */
private fun Repeat.following(task: Task, today: LocalDate): LocalDate = nextAfter(maxOf(task.scheduled, today))

private fun occurrenceAfter(task: Task, rule: Repeat, today: LocalDate, id: String): Task {
    val date = rule.following(task, today)
    return task.copy(
        id = id, date = date, scheduled = date,
        done = false, doneOn = null, pinnedOn = null, nextId = null,
        steps = task.steps.map { it.copy(done = false) }, sailed = 0,
    )
}

fun PlannerState.finish(id: String, today: LocalDate, nextId: String = newId()): PlannerState {
    val task = find(id)?.takeIf { !it.done } ?: return this
    val next = task.repeat?.let { occurrenceAfter(task, it, today, nextId) }
    val distance = task.distanceAt(levelOf(energyOn(today)))
    val finished = change(id) { it.copy(done = true, doneOn = today, nextId = next?.id, sailed = distance) }.sail(distance)
    return if (next == null) finished else finished.add(next)
}

fun PlannerState.unfinish(id: String): PlannerState {
    val task = find(id)?.takeIf { it.done } ?: return this
    val open = task.copy(done = false, doneOn = null, nextId = null, sailed = 0)
    val back = sail(-task.sailed)
    val next = task.nextId?.let(::find) ?: return back.change(id) { open }
    val rule = task.repeat
    val doneOn = task.doneOn
    val untouched = rule != null && doneOn != null && next == occurrenceAfter(task, rule, doneOn, next.id)
    return if (untouched) back.remove(next.id).change(id) { open } else back.change(id) { open.copy(repeat = null) }
}

/** Ticks one step, or takes the tick back. */
fun PlannerState.toggleStep(id: String, index: Int): PlannerState = change(id) { task ->
    task.copy(steps = task.steps.mapIndexed { i, step -> if (i == index) step.copy(done = !step.done) else step })
}

/** Moves a repeating task to its next date without finishing it. */
fun PlannerState.skip(id: String, today: LocalDate): PlannerState = change(id) { task ->
    val date = task.repeat?.following(task, today) ?: return@change task
    task.copy(date = date, scheduled = date, pinnedOn = null)
}

/** Ends the last day used: suggestions become real and unfinished tasks carry over. */
fun PlannerState.startDay(today: LocalDate): PlannerState {
    if (lastDay >= today) return this
    val shown = suggestions(lastDay)
    val moved = tasks.map { task ->
        val placed = shown[task.id]?.let { task.copy(date = it) } ?: task
        val rule = placed.repeat
        when {
            placed.done || placed.date >= today -> placed
            !placed.fixed -> placed.copy(date = today)
            rule != null -> rule.firstOnOrAfter(today).let { placed.copy(date = it, scheduled = it) }
            else -> placed
        }
    }
    return copy(tasks = moved, lastDay = today)
}
