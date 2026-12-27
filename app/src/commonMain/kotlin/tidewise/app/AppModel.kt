package tidewise.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import tidewise.core.ONE_MINUTE
import tidewise.core.Bottle
import tidewise.core.DayCare
import tidewise.core.Focus
import tidewise.core.Gift
import tidewise.core.Mood
import tidewise.core.PlannerState
import tidewise.core.Reminders
import tidewise.core.Sleep
import tidewise.core.Task
import tidewise.core.add
import tidewise.core.careOn
import tidewise.core.changeCare
import tidewise.core.dueReminders
import tidewise.core.find
import tidewise.core.finish
import tidewise.core.keepToday
import tidewise.core.moveTo
import tidewise.core.openBottle
import tidewise.core.plusDays
import tidewise.core.readTask
import tidewise.core.remove
import tidewise.core.removeBottle
import tidewise.core.setEnergy
import tidewise.core.skip
import tidewise.core.startDay
import tidewise.core.suggestions
import tidewise.core.takeOff
import tidewise.core.throwBottle
import tidewise.core.tideAfter
import tidewise.core.toggleStep
import tidewise.core.unfinish
import tidewise.core.update
import tidewise.core.voyage
import tidewise.core.wear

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

    var gesture by mutableStateOf(Gesture())
        private set

    fun act(pose: Pose) { gesture = Gesture(pose, gesture.number + 1) }

    /** A tide offered after telling how the night was. */
    var tideOffer by mutableStateOf<Int?>(null)
        private set

    fun answerOffer(accept: Boolean) {
        tideOffer?.takeIf { accept }?.let(::setEnergy)
        tideOffer = null
    }

    private fun care(edit: (DayCare) -> DayCare) { state = state.changeCare(today, edit) }

    fun drink(cups: Int) {
        care { it.copy(cups = it.cups + cups) }
        if (cups > 0) act(Pose.DRINK)
    }

    fun move(minutes: Int) {
        care { it.copy(moved = it.moved + minutes) }
        if (minutes > 0) act(Pose.STRETCH)
    }

    fun mood(mood: Mood) = care { it.copy(mood = mood.takeIf { new -> new != it.mood }) }

    /** Null takes it back. */
    fun slept(sleep: Sleep?) {
        care { it.copy(sleep = sleep) }
        tideOffer = state.careOn(today).sleep?.let { state.tideAfter(it, today) }
    }

    /** True while the desktop itself asks for less motion. */
    var desktopStill by mutableStateOf(false)
    val still: Boolean get() = state.settings.reducedMotion || desktopStill

    /** One minute of slow breathing with the sea. Nothing about it is kept. */
    var breathing by mutableStateOf(false)
    var breaths = ONE_MINUTE

    /** True while the focus screen is open, before and during the work. */
    var focusOpen by mutableStateOf(false)
    var focus by mutableStateOf<Focus?>(null)
        private set

    fun startFocus(task: Task?, minutes: Int, now: Long) { focus = Focus.start(task, minutes, now) }
    fun pauseFocus(now: Long) { focus = focus?.let { if (it.paused) it.resume(now) else it.pause(now) } }

    /** Ends the focus time and keeps the minutes worked. */
    fun endFocus(now: Long, done: Boolean = false, stay: Boolean = false) {
        val ended = focus ?: return
        care { it.copy(focused = it.focused + ended.spent(now)) }
        focus = null
        focusOpen = stay
        if (done) ended.taskId?.let(::finish)
    }

    /** What is still open on a day, in the order it is shown. */
    fun openOn(date: LocalDate): List<Task> {
        val moves = state.suggestions(today)
        return state.tasks.filter { !it.done && (moves[it.id] ?: it.date) == date }.sortedWith(inDayOrder(emptySet()))
    }

    fun openToday(): List<Task> = openOn(today)

    var night by mutableStateOf<LocalDateTime?>(null)
        private set

    fun goodNight(now: LocalDateTime) { night = now }
    fun wake() { night = null }

    /** Called often, to notice a new day and the morning after a good night. */
    fun timeIs(now: LocalDateTime) {
        dayIs(now.date)
        val since = night ?: return
        val hours = (now.date.toEpochDays() - since.date.toEpochDays()) * 24 + now.hour - since.hour
        if (now.hour in 5..13 && hours >= 3) wake()
    }

    private fun showNew(id: String) { newest = id; added++ }

    fun dayIs(date: LocalDate) {
        if (date == today) return
        today = date
        tideOffer = null
        state = state.startDay(date)
    }

    fun setEnergy(value: Int) { tideOffer = null; state = state.setEnergy(today, value) }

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
        if (!task.done) { finished++; act(Pose.CHEER) }
        val found = state.voyage().found.size
        settling = if (task.done || still) settling - task.id else settling + task.id
        state = if (task.done) state.unfinish(task.id) else state.finish(task.id, today)
        state.voyage().found.drop(found).lastOrNull()?.let { note = Note("You reached ${it.label()}. The otter found ${it.gift.label()}.") }
    }

    fun save(task: Task) {
        if (state.find(task.id) == null) add(task) else state = state.update(task)
    }

    fun toggleStep(task: Task, index: Int) { state = state.toggleStep(task.id, index) }

    fun addAll(tasks: List<Task>) {
        if (tasks.isEmpty()) return
        undoable(if (tasks.size == 1) "1 task was added." else "${tasks.size} tasks were added.") { tasks.fold(it) { all, task -> all.add(task) } }
        showNew(tasks.last().id)
    }

    fun wear(gift: Gift) { state = if (gift in state.wearing) state.takeOff(gift) else state.wear(gift) }

    fun throwBottle(text: String, opens: LocalDate) {
        state = state.throwBottle(text, today, opens)
        act(Pose.WAVE)
        note = Note("The bottle is at sea. It comes back ${opens.label(today)}.")
    }

    /** The bottle being read on Today. */
    var reading by mutableStateOf<String?>(null)
        private set

    fun openBottle(bottle: Bottle) { reading = bottle.id; state = state.openBottle(bottle.id) }
    fun closeBottle() { reading = null }
    fun removeBottle(bottle: Bottle) {
        if (reading == bottle.id) reading = null
        undoable("The bottle is gone.") { it.removeBottle(bottle.id) }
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
