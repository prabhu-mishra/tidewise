package tidewise.app

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import tidewise.core.Birthday
import tidewise.core.DayPart
import tidewise.core.Task
import tidewise.core.birthdaysComing
import tidewise.core.comingUp
import tidewise.core.missed
import tidewise.core.plusDays
import tidewise.core.suggestions
import tidewise.core.weekOf

/** What comes back every day or week. Shows [AppModel.day], and only the parts that are on. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyDayScreen(model: AppModel, computer: Computer, onOpen: (Task) -> Unit, onAdd: (LocalDate) -> Unit) {
    val parts = model.state.settings.parts
    val day = if (DayPart.WEEK in parts) model.day else model.today
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(if (day == model.today) "My day" else "${day.weekday()}, ${day.short()}", style = MaterialTheme.typography.headlineMedium)
            if (DayPart.WEEK in parts) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Action("Week before", { model.day = day.plusDays(-7) }, small = true)
                if (day != model.today) Action("Today", { model.day = model.today }, Modifier.semantics { contentDescription = "Back to today" }, small = true)
                Action("Week after", { model.day = day.plusDays(7) }, small = true)
            }
        }
        if (DayPart.TIME_LEFT in parts) TimeLeftPart(computer)
        if (DayPart.WEEK in parts) WeekStrip(model, day)
        val shown = DayPart.entries.filter { it in parts && it != DayPart.WEEK && it != DayPart.TIME_LEFT }
        if (parts.isEmpty()) Text("Every part is turned off. You can turn them on again in Settings.")
        BoxWithConstraints {
            val columns = when { maxWidth >= 1260.dp -> 3; maxWidth >= 760.dp -> 2; else -> 1 }.coerceAtMost(shown.size.coerceAtLeast(1))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for (column in 0 until columns) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    shown.filterIndexed { i, _ -> i % columns == column }.forEach { part ->
                        when (part) {
                            DayPart.HABITS -> HabitsPart(model, day)
                            DayPart.SELF_CARE -> SelfCarePart(model, day)
                            DayPart.MEDICINE -> MedicinePart(model, day)
                            DayPart.FITNESS -> FitnessPart(model, day)
                            DayPart.TRACKERS -> TrackersPart(model, day)
                            DayPart.COMING_UP -> ComingUpPart(model, onOpen)
                            DayPart.TASKS -> TasksPart(model, day, onOpen, onAdd)
                            DayPart.WEEK, DayPart.TIME_LEFT -> Unit
                        }
                    }
                }
            }
        }
    }
}

/** A panel that grows and shrinks calmly with what is in it. */
@Composable
fun DayPanel(title: String, icon: Icon, action: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    // Its own layer, so a change in one part does not draw the others again.
    Column(Modifier.graphicsLayer().fillMaxWidth().material(Part.PANEL).then(if (LocalStill.current) Modifier else Modifier.animateContentSize()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PanelTitle(title, icon, Modifier.weight(1f))
            action()
        }
        content()
    }
}

/** Ready examples. Nothing is added before one is pressed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Examples(text: String, examples: List<Pair<String, T>>, have: List<String>, onAdd: (T) -> Unit) {
    // Someone who starts with nothing can press more than one.
    val fresh = remember { have.isEmpty() }
    val left = examples.filter { it.first !in have }
    if (left.isEmpty() || !(fresh || have.isEmpty())) return
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        left.forEach { (name, value) -> Action("+ $name", { onAdd(value) }, small = true) }
    }
}

@Composable
private fun WeekStrip(model: AppModel, day: LocalDate) {
    val week = weekOf(day)
    val state = model.state
    val colors = MaterialTheme.colorScheme
    val moves = remember(state, model.today) { state.suggestions(model.today) }
    BoxWithConstraints {
        // Short words where long ones would be cut off.
        val short = maxWidth < 460.dp * LocalDensity.current.fontScale
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (short) 5.dp else 8.dp)) {
            week.forEach { date ->
                val on = date == day
                val ink = if (on) colors.onPrimary else colors.onSurface
                val tasks = state.tasks.count { !it.done && (moves[it.id] ?: it.date) == date }
                Column(
                    Modifier.weight(1f)
                        .selectable(on, null, touch(MaterialTheme.shapes.medium, if (on) colors.onPrimary else colors.primary), role = Role.RadioButton) { model.day = date }
                        .semantics { contentDescription = "${date.weekday()} ${date.short()}" + when (tasks) { 0 -> ""; 1 -> ", 1 task"; else -> ", $tasks tasks" } }
                        .material(if (on) Part.STRONG else Part.CARD, MaterialTheme.shapes.medium).padding(vertical = 9.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(if (date == model.today && !short) "Today" else date.weekday().take(3), color = ink, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
                    Text("${date.day}", color = ink, style = MaterialTheme.typography.titleLarge)
                    Text(when { tasks == 0 -> ""; short -> "$tasks"; tasks == 1 -> "1 task"; else -> "$tasks tasks" }, color = ink, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

/** A small calendar sheet with one day. */
@Composable
internal fun DayTile(above: String, day: Int) = Column(Modifier.width(50.dp).material(Part.CARD, MaterialTheme.shapes.small).padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Text(above, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    Text("$day", style = MaterialTheme.typography.titleMedium)
}

/** Something ahead. Exactly one of [task] and [birthday] is set. */
private class Ahead(val date: LocalDate, val task: Task? = null, val birthday: Birthday? = null)

@Composable
private fun ComingUpPart(model: AppModel, onOpen: (Task) -> Unit) = DayPanel("Coming up", DayPart.COMING_UP.icon) {
    val coming = remember(model.state.tasks, model.state.birthdays, model.today) {
        // Sorting keeps the order of each day: birthdays first.
        (model.state.birthdaysComing(model.today).map { (date, birthday) -> Ahead(date, birthday = birthday) } + model.state.comingUp(model.today).map { Ahead(it.date, it) }).sortedBy { it.date }
    }
    var all by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Birthday?>(null) }
    val colors = MaterialTheme.colorScheme
    if (coming.isEmpty()) Text("No appointments, important tasks or birthdays in the next 30 days.", color = colors.onSurfaceVariant)
    (if (all) coming else coming.take(6)).forEach { ahead ->
        Row(
            Modifier.fillMaxWidth().selectable(false, null, touch(MaterialTheme.shapes.small), role = Role.Button) { ahead.task?.let(onOpen); editing = ahead.birthday }.padding(4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            DayTile(ahead.date.weekday().take(3), ahead.date.day)
            Column(Modifier.weight(1f)) {
                Text(ahead.task?.title ?: ahead.birthday!!.sentence(ahead.date), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(ahead.date.label(model.today), ahead.task?.time?.label()).joinToString(", "), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            if (ahead.birthday != null) Glyph(Icon.CAKE, true, ink = colors.primary)
        }
    }
    if (coming.size > 6) Action(if (all) "Show fewer" else "Show all ${coming.size}", { all = !all }, weight = Weight.QUIET, small = true)
    editing?.let { BirthdaySheet(it, model, isNew = false) { editing = null } }
}

@Composable
private fun TasksPart(model: AppModel, day: LocalDate, onOpen: (Task) -> Unit, onAdd: (LocalDate) -> Unit) = DayPanel("Tasks and reminders", DayPart.TASKS.icon) {
    val state = model.state
    val today = model.today
    val missed = state.missed(today)
    if (day == today) {
        CompactAdd(model)
        if (missed.isNotEmpty()) Action(if (missed.size == 1) "Bring 1 missed to today" else "Bring ${missed.size} missed to today", model::bringMissed)
    }
    TasksOn(model, day, onOpen)
    if (day != today) Action("Add a task", { onAdd(day) })
}

/** The tasks of one day, below each other. */
@Composable
fun TasksOn(model: AppModel, day: LocalDate, onOpen: (Task) -> Unit) {
    val state = model.state
    val today = model.today
    val moves = remember(state, today) { state.suggestions(today) }
    val tasks = remember(state.tasks, moves, day, model.settling) {
        state.tasks.filter { if (it.done) (it.doneOn ?: it.date) == day else (moves[it.id] ?: it.date) == day }.sortedWith(inDayOrder(model.settling))
    }
    if (tasks.isEmpty()) Text("Nothing here yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    tasks.forEach { task ->
        TaskCard(task, waiting = task.id in moves && !task.done, onToggle = { model.toggle(task) }, onOpen = { onOpen(task) }, onKeep = { model.keepToday(task) },
            fresh = model.newest == task.id, onStep = { model.toggleStep(task, it) }, wide = true)
    }
}

@Composable
private fun CompactAdd(model: AppModel) {
    val focus = remember { FocusRequester() }
    QuickAdd(model, focus, bare = true)
}
