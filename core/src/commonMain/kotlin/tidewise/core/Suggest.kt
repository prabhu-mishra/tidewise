package tidewise.core

import kotlinx.datetime.LocalDate

enum class Level { LOW, MEDIUM, HIGH }

fun levelOf(energy: Int): Level = when {
    energy >= 70 -> Level.HIGH
    energy >= 35 -> Level.MEDIUM
    else -> Level.LOW
}

private const val DAYS_AHEAD = 4

/**
 * Where today's tasks should be shown at this energy.
 * Only tasks that would move are in the result, the first to sink first. Nothing is changed.
 */
fun suggest(tasks: List<Task>, energy: Int, today: LocalDate, settings: Settings): Map<String, LocalDate> {
    val level = levelOf(energy)
    if (level == Level.HIGH) return emptyMap()
    val (staying, flexible) = tasks.filter { it.date == today }
        .partition { it.done || it.fixed || it.pinnedOn == today }

    val inOrder = flexible.sortedWith(
        compareByDescending<Task> { it.important }.thenBy { it.effort }.thenBy { it.minutes }.thenBy { it.id },
    )
    fun movedWith(budget: Int): List<Task> {
        var used = staying.sumOf { it.minutes }
        val kept = mutableSetOf<String>()
        for (task in inOrder) {
            if (used + task.minutes <= budget) {
                kept += task.id
                used += task.minutes
            }
        }
        if (staying.isEmpty() && kept.isEmpty()) inOrder.firstOrNull()?.let { kept += it.id }
        return inOrder.filter { it.id !in kept }
            .sortedWith(compareByDescending<Task> { it.important }.thenByDescending(::weight).thenBy { it.id })
    }

    val load = (1..DAYS_AHEAD).associate { ahead ->
        val day = today.plusDays(ahead)
        day to tasks.filter { it.date == day && !it.done }.sumOf(::weight)
    }.toMutableMap()
    fun place(moved: List<Task>) = moved.associate { task ->
        val day = load.entries.minWith(compareBy({ it.value }, { it.key })).key
        load[day] = load.getValue(day) + weight(task)
        task.id to day
    }

    val middle = place(movedWith(settings.mediumBudget))
    if (level == Level.MEDIUM) return middle
    // A low tide starts from the middle one, so nothing that already sank changes its day again.
    val moved = movedWith(settings.lowBudget)
    val ids = moved.map { it.id }.toSet()
    return middle.filterKeys { it in ids } + place(moved.filter { it.id !in middle })
}

private fun weight(task: Task): Int = task.minutes * (task.effort.ordinal + 2)
