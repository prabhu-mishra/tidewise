package tidewise.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import tidewise.core.Bottle
import tidewise.core.DayCare
import tidewise.core.DayReminder
import tidewise.core.Focus
import tidewise.core.Gift
import tidewise.core.Habit
import tidewise.core.Meanwhile
import tidewise.core.Medicine
import tidewise.core.Mood
import tidewise.core.ONE_MINUTE
import tidewise.core.PlannerState
import tidewise.core.Reminders
import tidewise.core.RoutineStep
import tidewise.core.Sleep
import tidewise.core.Task
import tidewise.core.Tracker
import tidewise.core.Workout
import tidewise.core.add
import tidewise.core.afterTelling
import tidewise.core.bringMissed
import tidewise.core.careOn
import tidewise.core.changeCare
import tidewise.core.clearEmptyMemos
import tidewise.core.dayReminders
import tidewise.core.doseOf
import tidewise.core.dueReminders
import tidewise.core.find
import tidewise.core.finish
import tidewise.core.habitOf
import tidewise.core.keepToday
import tidewise.core.moveTo
import tidewise.core.openBottle
import tidewise.core.plusDays
import tidewise.core.readTask
import tidewise.core.remove
import tidewise.core.removeBottle
import tidewise.core.saveWorkout
import tidewise.core.setEnergy
import tidewise.core.skip
import tidewise.core.startDay
import tidewise.core.suggestions
import tidewise.core.takeOff
import tidewise.core.throwBottle
import tidewise.core.tideAfter
import tidewise.core.toggleDose
import tidewise.core.toggleHabit
import tidewise.core.toggleRoutine
import tidewise.core.toggleStep
import tidewise.core.toggleWorkout
import tidewise.core.track
import tidewise.core.unfinish
import tidewise.core.update
import tidewise.core.voyage
import tidewise.core.wear
import tidewise.core.writeMemo

/** A short note at the bottom of the window. [before] is set when it can be undone. */
data class Note(val text: String, val before: PlannerState? = null)

class AppModel(initial: PlannerState, today: LocalDate, notice: String? = null, before: Meanwhile = Meanwhile()) {
    var today by mutableStateOf(today)
        private set
    private var current by mutableStateOf(initial.startDay(today))
    var note by mutableStateOf(notice?.let { Note(it) })

    /** Undo goes back to an earlier state, so it is only offered until something else changes. Otherwise that would be lost. */
    var state: PlannerState
        get() = current
        private set(new) {
            if (new == current) return
            current = new
            if (note?.before != null) note = null
        }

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

    /** The day My day shows. */
    var day by mutableStateOf(today)

    /** The day chosen in the month. */
    var calendarDay by mutableStateOf(today)

    /** The open note. */
    var memo by mutableStateOf<String?>(null)
        private set

    fun openMemo(id: String?) { memo = id; state = state.clearEmptyMemos(id) }
    fun startMemo(id: String, now: LocalDateTime) { openMemo(id); state = state.writeMemo(id, "", now) }
    fun writeMemo(id: String, text: String, now: LocalDateTime) { state = state.writeMemo(id, text, now) }

    /** A small change that needs no word about it. */
    fun change(edit: (PlannerState) -> PlannerState) { state = edit(state) }
    fun changeWithUndo(text: String, edit: (PlannerState) -> PlannerState) = undoable(text, edit)

    /** Something good was done. */
    private fun cheer(done: Boolean) { if (done) { finished++; act(Pose.CHEER) } }

    fun tickHabit(habit: Habit, date: LocalDate) { cheer(date !in habit.done); state = state.toggleHabit(habit.id, date, today) }
    fun tickStep(step: RoutineStep, date: LocalDate) { cheer(date !in step.done); state = state.toggleRoutine(step.id, date, today) }
    fun tickWorkout(workout: Workout) { if (!workout.done) act(Pose.STRETCH); state = state.toggleWorkout(workout.id, today) }
    fun addWorkout(workout: Workout) { if (workout.done) act(Pose.STRETCH); state = state.saveWorkout(workout) }
    fun track(tracker: Tracker, date: LocalDate, value: Int) { state = state.track(tracker.id, date, value, today) }
    fun bringMissed() = undoable("They are on today now.") { it.bringMissed(today) }

    fun careOn(date: LocalDate, edit: (DayCare) -> DayCare) { if (date <= today) state = state.changeCare(date, edit) }
    fun sleptOn(date: LocalDate, sleep: Sleep?) = if (date == today) slept(sleep) else careOn(date) { it.copy(sleep = sleep) }

    private fun care(edit: (DayCare) -> DayCare) = careOn(today, edit)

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
    var focusOpen by mutableStateOf(before.focus != null)
    var focus by mutableStateOf(before.focus)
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
        if (day == today) day = date
        if (calendarDay == today) calendarDay = date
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

    fun tickDose(medicine: Medicine, date: LocalDate, time: LocalTime) { cheer(!medicine.isTaken(date, time)); state = state.toggleDose(medicine.id, date, time, today) }

    /** Bills and birthdays to tell about now. */
    fun dayReminders(now: LocalDateTime): List<DayReminder> = if (quietUntil?.let { now < it } == true) emptyList() else state.dayReminders(now)
    private var quietUntil: LocalDateTime? = null

    /** The state remembers what was told. When it did not work, the next try is in the next hour. */
    fun told(reminder: DayReminder, sent: Boolean, now: LocalDateTime) {
        if (sent) current = state.afterTelling(reminder, now.date)
        else quietUntil = LocalDateTime(if (now.hour == 23) now.date.plusDays(1) else now.date, LocalTime((now.hour + 1) % 24, 0))
    }

    var reminders by mutableStateOf(before.reminders)
        private set

    /** For a device that may end the app at any moment. */
    val meanwhile: Meanwhile get() = Meanwhile(reminders, focus)

    /** The tasks to remind about now. Each is given out once. */
    fun takeReminders(now: LocalDateTime): List<Task> =
        state.dueReminders(now, reminders).also { if (it.isNotEmpty()) reminders = reminders.afterSending(it) }

    fun remindLater(taskId: String, now: LocalDateTime) { reminders = reminders.snooze(taskId, now) }

    /** Done was pressed on a reminder, for a task, a habit or a medicine. */
    fun finish(taskId: String) {
        state.doseOf(taskId, today)?.let { return tickDose(it.medicine, it.date, it.time) }
        state.habitOf(taskId)?.takeIf { today !in it.done }?.let { return tickHabit(it, today) }
        finishTask(taskId)
    }

    private fun finishTask(taskId: String) { state.find(taskId)?.takeIf { !it.done }?.let(::toggle) }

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
