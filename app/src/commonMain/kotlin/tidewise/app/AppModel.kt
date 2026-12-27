package tidewise.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import tidewise.core.PlannerState
import tidewise.core.Reminders
import tidewise.core.Task
import tidewise.core.dueReminders
import tidewise.core.add
import tidewise.core.find
import tidewise.core.finish
import tidewise.core.keepToday
import tidewise.core.moveTo
import tidewise.core.plusDays
import tidewise.core.readTask
import tidewise.core.remove
import tidewise.core.setEnergy
import tidewise.core.skip
import tidewise.core.startDay
import tidewise.core.suggestions
import tidewise.core.unfinish
import tidewise.core.update

/** A short note at the bottom of the window. [before] is set when it can be undone. */
data class Note(val text: String, val before: PlannerState? = null)

class AppModel(initial: PlannerState, today: LocalDate, notice: String? = null) {
    var today by mutableStateOf(today)
        private set
    var state by mutableStateOf(initial.startDay(today))
        private set
    var note by mutableStateOf(notice?.let { Note(it) })

    /** Counts that go up when something worth showing happens. */
    var finished by mutableStateOf(0)
        private set
    var added by mutableStateOf(0)
        private set
    var newest by mutableStateOf<String?>(null)
        private set

    /** Just finished. They stay where they are for a moment, so the tick can be seen. */
    var settling by mutableStateOf(emptySet<String>())
        private set

    fun settle() { settling = emptySet() }

    private fun showNew(id: String) { newest = id; added++ }

    fun dayIs(date: LocalDate) {
        if (date == today) return
        today = date
        state = state.startDay(date)
    }

    fun setEnergy(value: Int) { state = state.setEnergy(today, value) }

    fun addText(text: String): Boolean {
        val task = readTask(text, today) ?: return false
        add(task)
        return true
    }

    fun add(task: Task) {
        state = state.add(task)
        showNew(task.id)
        val shown = state.suggestions(today)[task.id]
        note = when {
            shown != null -> Note("It's a lighter day, so this waits until ${shown.label(today)}.")
            task.date > today.plusDays(4) -> Note("Saved for ${task.date.label(today)}.")
            else -> note
        }
    }

    fun toggle(task: Task) {
        if (!task.done) finished++
        settling = if (task.done || state.settings.reducedMotion) settling - task.id else settling + task.id
        state = if (task.done) state.unfinish(task.id) else state.finish(task.id, today)
    }

    fun save(task: Task) {
        if (state.find(task.id) == null) add(task) else state = state.update(task)
    }

    private var reminders = Reminders()

    /** The tasks to remind about now. Each is given out once. */
    fun takeReminders(now: LocalDateTime): List<Task> =
        state.dueReminders(now, reminders).also { if (it.isNotEmpty()) reminders = reminders.afterSending(it) }

    fun remindLater(taskId: String, now: LocalDateTime) { reminders = reminders.snooze(taskId, now) }

    fun finish(taskId: String) { state.find(taskId)?.takeIf { !it.done }?.let(::toggle) }

    fun keepToday(task: Task) { state = state.keepToday(task.id, today) }

    fun delete(task: Task) = undoable("\"${task.title}\" was deleted.") { it.remove(task.id) }
    fun skip(task: Task) = undoable("\"${task.title}\" was skipped this time.") { it.skip(task.id, today) }
    fun reschedule(task: Task) = undoable("\"${task.title}\" is on today now.") { it.moveTo(task.id, today, today) }
    fun replaceAll(imported: PlannerState) = undoable("Your backup is open.") { imported.startDay(today) }

    fun settings(edit: (tidewise.core.Settings) -> tidewise.core.Settings) {
        state = state.copy(settings = edit(state.settings))
    }

    private fun undoable(text: String, change: (PlannerState) -> PlannerState) {
        val before = state
        state = change(state)
        note = Note(text, before)
    }

    fun undo() {
        note?.before?.let { state = it }
        note = null
    }
}
