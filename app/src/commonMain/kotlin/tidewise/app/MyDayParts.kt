package tidewise.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import tidewise.core.DayPart
import tidewise.core.Effort
import tidewise.core.Habit
import tidewise.core.Half
import tidewise.core.Level
import tidewise.core.Mood
import tidewise.core.RoutineStep
import tidewise.core.Sign
import tidewise.core.Sleep
import tidewise.core.Step
import tidewise.core.Tracker
import tidewise.core.TrackerKind
import tidewise.core.Workout
import tidewise.core.careOn
import tidewise.core.levelOf
import tidewise.core.movedByWeek
import tidewise.core.movedOn
import tidewise.core.newId
import tidewise.core.removeHabit
import tidewise.core.removeStep
import tidewise.core.removeTracker
import tidewise.core.removeWorkout
import tidewise.core.routineFor
import tidewise.core.saveHabit
import tidewise.core.saveStep
import tidewise.core.saveTracker
import tidewise.core.saveWorkout
import tidewise.core.weekOf

private val POOL = 30.dp

@Composable
internal fun Small(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun HabitsPart(model: AppModel, day: LocalDate) {
    var editing by remember { mutableStateOf<Habit?>(null) }
    val habits = model.state.habits
    DayPanel("Habits", DayPart.HABITS.icon, { Action("Add a habit", { editing = Habit(newId(), "") }, small = true) }) {
        val week = weekOf(day)
        val level = levelOf(model.state.energyOn(day))
        Examples("Something small that you like to do again and again. For example:", HABIT_EXAMPLES, habits.map { it.title }) { model.change { state -> state.saveHabit(it.copy(id = newId())) } }
        if (habits.isNotEmpty()) BoxWithConstraints {
            // With little room the pools go below the name.
            val beside = maxWidth >= 400.dp * LocalDensity.current.fontScale
            Column(verticalArrangement = Arrangement.spacedBy(if (beside) 12.dp else 8.dp)) {
                Row(Modifier.fillMaxWidth(), if (beside) Arrangement.End else Arrangement.Start) {
                    week.forEach { Text(it.weekday().take(2), Modifier.width(POOL + 4.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = if (it == day) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                habits.forEach { habit ->
                    key(habit.id) {
                        val pools = @Composable { Row { week.forEach { date -> Pool(habit, date, model) } } }
                        if (beside) Row(verticalAlignment = Alignment.CenterVertically) { HabitName(habit, day, level, week, Modifier.weight(1f)) { editing = habit }; pools() }
                        else Column { HabitName(habit, day, level, week, Modifier.fillMaxWidth()) { editing = habit }; pools() }
                    }
                }
            }
        }
    }
    editing?.let { habit ->
        HabitSheet(habit, model, isNew = habits.none { it.id == habit.id }) { editing = null }
    }
}

@Composable
private fun HabitName(habit: Habit, day: LocalDate, level: Level, week: List<LocalDate>, modifier: Modifier, onOpen: () -> Unit) = Row(
    modifier.clickable(null, touch(MaterialTheme.shapes.small), role = Role.Button, onClickLabel = "Change this habit", onClick = onOpen).padding(vertical = 4.dp, horizontal = 6.dp),
    Arrangement.spacedBy(9.dp), Alignment.CenterVertically,
) {
    habit.sign?.let { Glyph(it.icon, day in habit.done, ink = MaterialTheme.colorScheme.primary) }
    Column {
        Text(habit.titleAt(level))
        val times = habit.timesIn(week)
        if (times > 0) Small(if (times == 1) "once this week" else "$times times this week")
    }
}

/** One day of a habit. */
@Composable
private fun Pool(habit: Habit, date: LocalDate, model: AppModel) =
    PoolMark(date in habit.done, date <= model.today, "${habit.title}, ${date.weekday()}", habit.isOn(date)) { model.tickHabit(habit, date) }

/** Water fills it when it is [done]. Where nothing was planned there is only a dot. */
@Composable
internal fun PoolMark(done: Boolean, open: Boolean, name: String, planned: Boolean = true, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val full by animateFloatAsState(if (done) 1f else 0f, if (LocalStill.current) snap() else spring(dampingRatio = 0.45f, stiffness = 190f))
    Box(Modifier.width(POOL + 4.dp), Alignment.Center) {
        Canvas(
            Modifier.size(POOL)
                .then(if (open && planned) Modifier.toggleable(done, null, touch(CircleShape), role = Role.Checkbox) { onToggle() }.semantics { contentDescription = name } else Modifier),
        ) {
            if (!planned) { drawCircle(colors.outline, 2.dp.toPx(), alpha = 0.6f); return@Canvas }
            val line = 1.6.dp.toPx()
            val edge = size.width / 2 - 2.dp.toPx()
            if (full > 0.01f) clipPath(Path().apply { addOval(Rect(center, edge)) }) {
                water(Swell(size.height * (1.02f - 1.12f * full), 1.8.dp.toPx() * (1.4f - full).coerceAtLeast(0f), full * 9f, 1f, size.width), colors.primary)
            }
            drawCircle(if (done) colors.primary else colors.outline, edge, style = Stroke(line), alpha = if (open || done) 1f else 0.4f)
        }
    }
}

/** The days of the week. At least one stays chosen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DayChoice(days: Set<Int>, onChange: (Set<Int>) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    (1..7).forEach { n -> Pill(DAY_NAMES[n - 1].take(3), n in days, { (if (n in days) days - n else days + n).let { if (it.isNotEmpty()) onChange(it) } }) }
}

@Composable
private fun HabitSheet(habit: Habit, model: AppModel, isNew: Boolean, onClose: () -> Unit) = Sheet(onClose) {
    var title by remember { mutableStateOf(habit.title) }
    var small by remember { mutableStateOf(habit.small) }
    var days by remember { mutableStateOf(habit.days) }
    var sign by remember { mutableStateOf(habit.sign) }
    var at by remember { mutableStateOf(habit.remindAt?.label().orEmpty()) }
    val time = readTime(at, model.today)
    val ready = title.isNotBlank() && (at.isBlank() || time != null)
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    Text(if (isNew) "New habit" else "Change this habit", style = MaterialTheme.typography.headlineMedium)
    Field(title, { title = it }, name = "What", hint = "Read a chapter", inner = Modifier.focusRequester(first))
    Field(small, { small = it }, name = "On a low day", hint = "One page", help = "A small version that counts just the same. You can leave it empty.")
    Small("On")
    DayChoice(days) { days = it }
    Field(at, { at = it }, Modifier.widthIn(max = 260.dp), name = "Remind me at", hint = "8 pm", wrong = at.isNotBlank() && time == null, help = if (at.isNotBlank() && time == null) "Try 8pm or 20:00" else "Leave it empty for no reminder.")
    Small("Icon")
    SignChoice(sign) { sign = it }
    SheetButtons(ready, if (isNew) null else ({ model.changeWithUndo("\"${habit.title}\" was deleted.") { it.removeHabit(habit.id) }; onClose() }), onClose) {
        model.change { it.saveHabit(habit.copy(title = title.trim(), small = small.trim(), days = days, remindAt = time, sign = sign)) }
        onClose()
    }
}

@Composable
internal fun ColumnScope.SheetButtons(ready: Boolean, onDelete: (() -> Unit)?, onClose: () -> Unit, onSave: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    if (onDelete != null) Action("Delete", onDelete, weight = Weight.QUIET)
    Spacer(Modifier.weight(1f))
    Action("Cancel", onClose, weight = Weight.QUIET)
    Action("Save", onSave, enabled = ready, weight = Weight.STRONG)
}

@Composable
fun SelfCarePart(model: AppModel, day: LocalDate) {
    var changing by rememberSaveable { mutableStateOf(false) }
    var all by remember(day) { mutableStateOf(false) }
    val level = levelOf(model.state.energyOn(day))
    DayPanel("Self-care", DayPart.SELF_CARE.icon, { Action(if (changing) "Done" else "Change", { changing = !changing }, small = true) }) {
        Half.entries.forEach { half ->
            val every = model.state.routine.filter { it.half == half }
            val shown = if (changing || all) every else model.state.routineFor(half, level)
            Text(if (half == Half.MORNING) "Morning" else "Evening", style = MaterialTheme.typography.titleSmall)
            if (!changing) Examples(if (half == Half.MORNING) "A gentle start. For example:" else "A calm end. For example:", ROUTINE_EXAMPLES.getValue(half), every.map { it.title }) { step -> model.change { it.saveStep(step.copy(id = newId())) } }
            Column { shown.forEach { step -> key(step.id) { StepRow(step, day, changing, model) } } }
            if (changing) AddLine("A step for the ${if (half == Half.MORNING) "morning" else "evening"}") { text -> model.change { it.saveStep(RoutineStep(newId(), text, half)) } }
        }
        val short = level == Level.LOW && Half.entries.any { half -> model.state.routineFor(half, level).size < model.state.routine.count { it.half == half } }
        if (short && !changing) Row(verticalAlignment = Alignment.CenterVertically) {
            Small(if (all) "Everything, as on other days." else "A low day needs only this much.", Modifier.weight(1f))
            Action(if (all) "Only what is needed" else "Show every step", { all = !all }, weight = Weight.QUIET, small = true)
        }
    }
}

@Composable
private fun StepRow(step: RoutineStep, day: LocalDate, changing: Boolean, model: AppModel) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Tick(day in step.done, step.title, enabled = day <= model.today) { model.tickStep(step, day) }
    Text(step.title, Modifier.weight(1f), color = if (day in step.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
    if (changing) {
        Pill("Also on low days", step.needed, { model.change { state -> state.saveStep(step.copy(needed = !step.needed)) } })
        Remove(step.title) { model.changeWithUndo("\"${step.title}\" was removed.") { state -> state.removeStep(step.id) } }
    }
}

@Composable
internal fun Remove(name: String, onRemove: () -> Unit) = Action("Remove", onRemove, Modifier.semantics { contentDescription = "Remove $name" }, weight = Weight.QUIET, small = true)

@Composable
internal fun AddLine(hint: String, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    fun add() { if (text.isNotBlank()) { onAdd(text.trim()); text = "" } }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Field(text, { text = it }, Modifier.weight(1f), hint = hint, onDone = ::add)
        Action("Add", ::add, Modifier.height(FIELD), enabled = text.isNotBlank())
    }
}

private val SPORTS = listOf("Walk", "Run", "Stretch", "Strength", "Cycle", "Swim", "Dance")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FitnessPart(model: AppModel, day: LocalDate) {
    var adding by rememberSaveable { mutableStateOf(false) }
    val state = model.state
    val week = weekOf(day)
    DayPanel("Fitness", DayPart.FITNESS.icon, { Action(if (adding) "Close" else "Add a workout", { adding = !adding }, small = true) }) {
        if (adding) {
            var name by remember { mutableStateOf("Walk") }
            var minutes by remember { mutableStateOf(30) }
            var effort by remember { mutableStateOf(Effort.LIGHT) }
            fun save(done: Boolean) { model.addWorkout(Workout(newId(), name.trim(), day, minutes, effort, done)); adding = false }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SPORTS.forEach { Pill(it, name == it, { name = it }) } }
            Field(name, { name = it }, name = "Or something else")
            Small("Minutes")
            Segments(listOf(10, 20, 30, 45, 60, 90).map { it to "$it" }, minutes, { minutes = it }, small = true)
            Small("Effort")
            Segments(Effort.entries.map { it to it.label() }, effort, { effort = it }, small = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (day <= model.today) Action("I did this", { save(true) }, enabled = name.isNotBlank(), weight = Weight.STRONG)
                if (day >= model.today) Action("Plan it", { save(false) }, enabled = name.isNotBlank())
            }
        }
        val total = week.sumOf(state::movedOn)
        Text(if (total > 0) "${minutesLabel(total)} of movement this week" else "Any movement counts, also a short walk.")
        Column {
            state.workouts.filter { it.date in week }.sortedBy { it.date }.forEach { workout ->
                key(workout.id) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Tick(workout.done, workout.title, enabled = workout.date <= model.today) { model.tickWorkout(workout) }
                        Glyph(sportIcon(workout.title), workout.done, ink = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(vertical = 3.dp)) {
                            Text(workout.title)
                            Small("${if (workout.date == model.today) "Today" else workout.date.weekday()}, ${minutesLabel(workout.minutes)}, ${workout.effort.label()}")
                        }
                        if (!workout.done && workout.minutes > 10 && workout.date == model.today && levelOf(state.energyOn(model.today)) == Level.LOW)
                            Action("Make it 10 min", { model.change { all -> all.saveWorkout(workout.copy(minutes = 10, effort = Effort.LIGHT)) } }, small = true)
                        Remove(workout.title) { model.changeWithUndo("\"${workout.title}\" was removed.") { all -> all.removeWorkout(workout.id) } }
                    }
                }
            }
        }
        val weeks = remember(state.workouts, state.care, day) { state.movedByWeek(day) }
        if (weeks.any { it.second > 0 }) Weeks(weeks)
    }
}

/** A column of water for each week, without a goal. */
@Composable
private fun Weeks(weeks: List<Pair<LocalDate, Int>>) {
    val colors = MaterialTheme.colorScheme
    val most = weeks.maxOf { it.second }.coerceAtLeast(60)
    Small("Minutes in the last eight weeks")
    BoxWithConstraints {
        val roomy = maxWidth > 420.dp
        Row(Modifier.fillMaxWidth().height(118.dp), Arrangement.spacedBy(8.dp)) {
            weeks.forEach { (monday, minutes) ->
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "Week of ${monday.short()}: ${minutesLabel(minutes)}" }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (minutes > 0) "$minutes" else "", style = MaterialTheme.typography.labelSmall)
                    Canvas(Modifier.weight(1f).fillMaxWidth()) {
                        val corner = CornerRadius(8.dp.toPx())
                        drawRoundRect(colors.outlineVariant, alpha = 0.45f, cornerRadius = corner)
                        if (minutes > 0) clipPath(Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, corner)) }) {
                            water(Swell(size.height * (1f - 0.92f * minutes / most), 1.6.dp.toPx(), monday.day.toFloat(), 1f, size.width), colors.primary)
                        }
                    }
                    Text(if (roomy) monday.short() else "${monday.day}", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
fun TrackersPart(model: AppModel, day: LocalDate) {
    var editing by remember { mutableStateOf<Tracker?>(null) }
    val state = model.state
    val care = state.careOn(day)
    val open = day <= model.today
    DayPanel("Trackers", DayPart.TRACKERS.icon, { Action("Add a tracker", { editing = Tracker(newId(), "", TrackerKind.COUNT) }, small = true) }) {
        Line("Water", Icon.DROP, care.cups > 0) { Stepper("Water", care.cups, if (care.cups == 1) "1 cup" else "${care.cups} cups", 1, open) { model.careOn(day) { old -> old.copy(cups = it) } } }
        Line("Sleep", Icon.MOON, care.sleep != null) { Segments(listOf(Sleep.BAD to "Bad", Sleep.OKAY to "Okay", Sleep.GOOD to "Good"), care.sleep, { new -> if (open) model.sleptOn(day, new.takeIf { it != care.sleep }) }, small = true) }
        Line("Mood", Icon.SMILE, care.mood != null) { Segments(listOf(Mood.DOWN to "Down", Mood.EVEN to "Even", Mood.BRIGHT to "Bright"), care.mood, { new -> if (open) model.careOn(day) { old -> old.copy(mood = new.takeIf { it != old.mood }) } }, small = true) }
        state.trackers.forEach { tracker ->
            key(tracker.id) {
                val value = tracker.on(day)
                fun set(to: Int) = model.track(tracker, day, to)
                Line(tracker.title, tracker.sign?.icon, value > 0, { editing = tracker }) {
                    when (tracker.kind) {
                        TrackerKind.COUNT -> Stepper(tracker.title, value, "$value", 1, open, ::set)
                        TrackerKind.MINUTES -> Stepper(tracker.title, value, if (value == 0) "0 min" else minutesLabel(value), 10, open, ::set)
                        TrackerKind.YES -> Tick(value == 1, tracker.title, enabled = open) { set(1 - value) }
                        TrackerKind.SCALE -> Drops(tracker.title, value, open, ::set)
                    }
                }
            }
        }
        Examples("You can add your own. For example:", TRACKER_EXAMPLES, state.trackers.map { it.title }) { tracker -> model.change { it.saveTracker(tracker.copy(id = newId())) } }
    }
    editing?.let { tracker -> TrackerSheet(tracker, model, isNew = state.trackers.none { it.id == tracker.id }) { editing = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Line(name: String, icon: Icon?, full: Boolean, onOpen: (() -> Unit)? = null, content: @Composable () -> Unit) =
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Row(if (onOpen == null) Modifier.padding(6.dp) else Modifier.clickable(null, touch(MaterialTheme.shapes.small), role = Role.Button, onClickLabel = "Change this tracker", onClick = onOpen).padding(6.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
            if (icon != null) Glyph(icon, full, ink = MaterialTheme.colorScheme.primary)
            Text(name)
        }
        content()
    }

@Composable
private fun Stepper(name: String, value: Int, shown: String, step: Int, enabled: Boolean, onChange: (Int) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Action("−", { onChange(value - step) }, Modifier.semantics { contentDescription = "$name: less" }, enabled = enabled && value > 0, small = true)
    Text(shown, Modifier.width(76.dp), textAlign = TextAlign.Center)
    Action("+", { onChange(value + step) }, Modifier.semantics { contentDescription = "$name: more" }, enabled = enabled, small = true)
}

/** One to five, as drops that fill from the left. */
@Composable
private fun Drops(name: String, value: Int, enabled: Boolean, onChange: (Int) -> Unit) = Row {
    val colors = MaterialTheme.colorScheme
    (1..5).forEach { n ->
        val full by animateFloatAsState(if (n <= value) 1f else 0f, if (LocalStill.current) snap() else spring(0.5f, 260f))
        Canvas(Modifier.size(34.dp).selectable(n == value, null, touch(CircleShape), enabled, role = Role.RadioButton) { onChange(if (n == value) 0 else n) }.semantics { contentDescription = "$name: $n of 5" }) {
            val r = 7.5.dp.toPx()
            val drop = Path().apply {
                moveTo(0f, -r * 1.75f)
                cubicTo(r * 0.45f, -r * 0.9f, r, -r * 0.45f, r, r * 0.15f)
                cubicTo(r, r * 1.35f, -r, r * 1.35f, -r, r * 0.15f)
                cubicTo(-r, -r * 0.45f, -r * 0.45f, -r * 0.9f, 0f, -r * 1.75f)
                close()
            }
            translate(center.x, center.y + r * 0.3f) {
                if (full > 0.01f) clipPath(drop) { drawRect(colors.primary, Offset(-r * 2, r * 1.2f - r * 3f * full), Size(r * 4, r * 6)) }
                drawPath(drop, if (n <= value) colors.primary else colors.outline, style = Stroke(1.6.dp.toPx()))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackerSheet(tracker: Tracker, model: AppModel, isNew: Boolean, onClose: () -> Unit) = Sheet(onClose) {
    var title by remember { mutableStateOf(tracker.title) }
    var kind by remember { mutableStateOf(tracker.kind) }
    var sign by remember { mutableStateOf(tracker.sign) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    Text(if (isNew) "New tracker" else "Change this tracker", style = MaterialTheme.typography.headlineMedium)
    Field(title, { title = it }, name = "What", hint = "Coffee", inner = Modifier.focusRequester(first))
    if (isNew) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(TrackerKind.COUNT to "A number", TrackerKind.YES to "Yes or no", TrackerKind.SCALE to "One to five", TrackerKind.MINUTES to "Minutes").forEach { (value, name) -> Pill(name, kind == value, { kind = value }) }
    }
    Small("Icon")
    SignChoice(sign) { sign = it }
    SheetButtons(title.isNotBlank(), if (isNew) null else ({ model.changeWithUndo("\"${tracker.title}\" was deleted.") { state -> state.removeTracker(tracker.id) }; onClose() }), onClose) {
        model.change { it.saveTracker(tracker.copy(title = title.trim(), kind = kind, sign = sign)) }
        onClose()
    }
}

private val HABIT_EXAMPLES = listOf(
    Habit("", "Read a chapter", small = "One page", sign = Sign.BOOK), Habit("", "Step outside", small = "Open a window", sign = Sign.LEAF),
    Habit("", "Tidy one corner", small = "Put one thing away", sign = Sign.HOUSE), Habit("", "Practise music", small = "One song", sign = Sign.MUSIC),
).map { it.title to it }

private val ROUTINE_EXAMPLES = mapOf(
    Half.MORNING to listOf(RoutineStep("", "Wash my face", Half.MORNING, needed = true), RoutineStep("", "Eat something", Half.MORNING, needed = true), RoutineStep("", "Open the curtains", Half.MORNING)),
    Half.EVENING to listOf(RoutineStep("", "Brush my teeth", Half.EVENING, needed = true), RoutineStep("", "Lay out clothes", Half.EVENING), RoutineStep("", "Dim the lights", Half.EVENING)),
).mapValues { (_, steps) -> steps.map { it.title to it } }

private val TRACKER_EXAMPLES = listOf(
    Tracker("", "Coffee", TrackerKind.COUNT, sign = Sign.CUP), Tracker("", "Vitamins", TrackerKind.YES, sign = Sign.PILL), Tracker("", "Stress", TrackerKind.SCALE, sign = Sign.HEART), Tracker("", "Practice", TrackerKind.MINUTES, sign = Sign.MUSIC),
).map { it.title to it }
