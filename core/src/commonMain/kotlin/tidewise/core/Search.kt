package tidewise.core

import kotlinx.datetime.LocalDate

/** In the order they are shown. */
enum class FoundKind { TASK, NOTE, BIRTHDAY, BILL, HABIT, MEDICINE, SHOPPING, SPENDING, FINISHED }

/** [line] is the part of it that has the words, when its [title] does not. */
data class Found(val kind: FoundKind, val id: String, val title: String, val line: String = "")

/** Everything that has every word of [search], by its kind. */
fun PlannerState.search(search: String, today: LocalDate): Map<FoundKind, List<Found>> {
    val words = search.split(Regex("\\s+")).filter(String::isNotEmpty)
    if (words.isEmpty()) return emptyMap()
    fun String.has(word: String) = contains(word, ignoreCase = true)

    fun entry(kind: FoundKind, id: String, title: String, vararg more: String): Found? {
        val lines = more.filter(String::isNotBlank)
        val text = (listOf(title) + lines).joinToString("\n")
        if (!words.all { text.has(it) }) return null
        val line = if (words.all { title.has(it) }) "" else lines.firstOrNull { line -> words.any { line.has(it) && !title.has(it) } }.orEmpty()
        return Found(kind, id, title, line.trim())
    }

    fun task(task: Task) = entry(if (task.done) FoundKind.FINISHED else FoundKind.TASK, task.id, task.title, *task.steps.map { it.text }.toTypedArray())
    val home = if (Place.HOME in settings.places) settings.home else emptySet()
    val day = if (Place.MY_DAY in settings.places) settings.parts else emptySet()
    val all = listOf(
        tasks.filter { !it.done }.sortedWith(compareBy({ it.date }, { it.time == null }, { it.time })).map(::task),
        if (Place.NOTES in settings.places) memosWith("").map { memo -> entry(FoundKind.NOTE, memo.id, memo.title, *memo.text.trim().lines().drop(1).toTypedArray()) } else emptyList(),
        birthdays.sortedBy { it.nextFrom(today) }.map { entry(FoundKind.BIRTHDAY, it.id, it.name) },
        if (HomePart.MONEY in home) bills.sortedBy { it.due }.map { entry(FoundKind.BILL, it.id, it.title) } else emptyList(),
        if (DayPart.HABITS in day) habits.map { entry(FoundKind.HABIT, it.id, it.title, it.small) } else emptyList(),
        if (DayPart.MEDICINE in day) medicines.map { entry(FoundKind.MEDICINE, it.id, it.title, it.dose) } else emptyList(),
        if (HomePart.SHOPPING in home) shopping.sortedBy { it.got }.map { entry(FoundKind.SHOPPING, it.id, it.title) } else emptyList(),
        if (HomePart.MONEY in home) spending.reversed().sortedByDescending { it.date }.map { entry(FoundKind.SPENDING, it.id, it.title) } else emptyList(),
        tasks.filter { it.done }.reversed().sortedByDescending { it.doneOn ?: it.date }.map(::task),
    )
    return all.flatten().filterNotNull()
        // The sort keeps the order above for names that start alike.
        .sortedBy { !it.title.startsWith(words[0], ignoreCase = true) }.groupBy { it.kind }.toList().sortedBy { it.first }.toMap()
}
