package tidewise.core

import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable

/** Words that are not a task. */
@Serializable
data class Memo(val id: String, val text: String, val changed: LocalDateTime, val pinned: Boolean = false) {
    val title: String get() = text.lineSequence().map(String::trim).firstOrNull(String::isNotEmpty).orEmpty()

    /** The first words after the title. */
    val preview: String get() = text.lineSequence().map(String::trim).filter(String::isNotEmpty).drop(1).firstOrNull().orEmpty()
}

/** Changes a note, or starts it. */
fun PlannerState.writeMemo(id: String, text: String, now: LocalDateTime): PlannerState {
    val old = memos.firstOrNull { it.id == id } ?: return copy(memos = memos + Memo(id, text, now))
    return if (old.text == text) this else copy(memos = memos.map { if (it.id == id) it.copy(text = text, changed = now) else it })
}

fun PlannerState.pinMemo(id: String): PlannerState = copy(memos = memos.map { if (it.id == id) it.copy(pinned = !it.pinned) else it })
fun PlannerState.removeMemo(id: String): PlannerState = copy(memos = memos.filter { it.id != id })

/** Takes away notes without words, except the one that is [open]. */
fun PlannerState.clearEmptyMemos(open: String? = null): PlannerState =
    if (memos.none { it.text.isBlank() && it.id != open }) this else copy(memos = memos.filter { it.text.isNotBlank() || it.id == open })

/** Notes with every word of [search], pinned ones first and then the last changed. */
fun PlannerState.memosWith(search: String): List<Memo> {
    val words = search.split(' ').filter(String::isNotBlank)
    return memos.filter { memo -> words.all { memo.text.contains(it, ignoreCase = true) } }
        .sortedWith(compareByDescending<Memo> { it.pinned }.thenByDescending { it.changed })
}

/** The line around [cursor], without the mark of a list. */
fun lineAt(text: String, cursor: Int): String {
    val at = cursor.coerceIn(0, text.length)
    val start = text.lastIndexOf('\n', at - 1) + 1
    val end = text.indexOf('\n', at).let { if (it < 0) text.length else it }
    return text.substring(start, end).trim().replace(Regex("^([-*•]|\\[[ x]?])\\s+"), "").trim()
}
