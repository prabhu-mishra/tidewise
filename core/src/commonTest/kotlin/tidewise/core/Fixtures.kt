package tidewise.core

import kotlinx.datetime.LocalDate

/** A Sunday. */
val SUNDAY = LocalDate(2026, 12, 27)

fun day(text: String) = LocalDate.parse(text)

fun task(id: String, minutes: Int = 30, date: LocalDate = SUNDAY, important: Boolean = false) =
    Task(id = id, title = id, date = date, minutes = minutes, important = important)

fun stateOf(vararg tasks: Task, energy: Int = 100, today: LocalDate = SUNDAY) =
    PlannerState(tasks = tasks.toList(), energy = mapOf(today to energy), lastDay = today)
