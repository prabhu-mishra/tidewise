package tidewise.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import tidewise.core.Level
import tidewise.core.Task
import tidewise.core.levelOf
import tidewise.core.missed
import tidewise.core.plusDays
import tidewise.core.readTask
import tidewise.core.suggestions
import tidewise.core.timesThisWeek

fun inDayOrder(settling: Set<String>) = compareBy<Task>({ it.done && it.id !in settling }, { it.time == null }, { it.time }, { !it.important }, { it.effort }, { it.id })

/** The tasks shown on each day, with suggested moves applied. */
private fun columnsFor(tasks: List<Task>, moves: Map<String, LocalDate>, days: List<LocalDate>, settling: Set<String>): List<Column> {
    val byDay = tasks.groupBy { moves[it.id] ?: it.date }
    return days.map { Column(it, byDay[it].orEmpty().sortedWith(inDayOrder(settling))) }
}

@Composable
fun TodayScreen(model: AppModel, shownEnergy: Float, quickAdd: FocusRequester, now: () -> LocalDateTime, onEmpty: () -> Unit, onOpen: (Task) -> Unit) {
    val state = model.state
    val today = model.today
    val energy = state.energyOn(today)
    val moves = remember(state.tasks, state.settings, levelOf(energy), today) { state.suggestions(today) }
    val columns = remember(state.tasks, moves, today, model.settling) { columnsFor(state.tasks, moves, (0..4).map(today::plusDays), model.settling) }

    val times = remember(state.tasks, today) { state.timesThisWeek(today) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Tide(model, shownEnergy, energy)
        CareRow(model, now)
        Washed(model)
        QuickAdd(model, quickAdd, onEmpty)
        val missed = state.missed(today)
        if (missed.isNotEmpty()) Missed(missed, model, onOpen)
        Board(
            columns = columns,
            rows = { width ->
                when {
                    width >= 1000 -> listOf(listOf(0 to 1.6f, 1 to 1f, 2 to 1f, 3 to 1f, 4 to 1f))
                    width >= 720 -> listOf(listOf(0 to 1.4f, 1 to 1f, 2 to 1f), listOf(3 to 1f, 4 to 1f))
                    width >= 480 -> listOf(listOf(0 to 1f), listOf(1 to 1f, 2 to 1f), listOf(3 to 1f, 4 to 1f))
                    else -> (0..4).map { listOf(it to 1f) }
                }
            },
            gliding = !state.settings.reducedMotion,
            header = { DayHeader(it, today) },
            footer = { column -> if (column.date == today) TodayEnd(column.tasks, levelOf(energy)) },
            card = { column, task ->
                TaskCard(task, waiting = task.id in moves && column.date != today,
                    onToggle = { model.toggle(task) }, onOpen = { onOpen(task) }, onKeep = { model.keepToday(task) }, fresh = model.newest == task.id,
                    onStep = { model.toggleStep(task, it) }, times = if (task.repeat != null && column.date == today) times[task.title.lowercase()] ?: 0 else 0)
            },
        )
    }
}

@Composable
private fun Tide(model: AppModel, shown: Float, energy: Int) = BoxWithConstraints(Modifier.fillMaxWidth().glass().padding(20.dp)) {
    val words: @Composable ColumnScope.() -> Unit = {
        Text("${shown.roundToInt()}%", style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.primary)
        Text(levelOf(energy).line(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.heightIn(min = 48.dp))
        Segments(listOf(Level.LOW to "Low tide", Level.MEDIUM to "Mid tide", Level.HIGH to "High tide"), levelOf(energy), { level ->
            model.setEnergy(when (level) { Level.LOW -> 20; Level.MEDIUM -> 55; Level.HIGH -> 90 })
        })
    }
    val pool: @Composable (Modifier) -> Unit = { TideControl(shown, energy, model.finished, model.added, model.gesture, { model.act(Pose.WAVE) }, model::setEnergy, it.height(230.dp)) }
    if (maxWidth > 640.dp) Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(236.dp), content = words)
        pool(Modifier.weight(1f))
    } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(content = words)
        pool(Modifier.fillMaxWidth())
    }
}

@Composable
fun QuickAdd(model: AppModel, focus: FocusRequester, onEmpty: (() -> Unit)? = null, onAdded: () -> Unit = {}) {
    var text by rememberSaveable { mutableStateOf("") }
    val found = remember(text, model.today) { readTask(text, model.today, "preview") }
    fun add() { if (model.addText(text)) { text = ""; onAdded() } }
    Column(Modifier.glass().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = text, onValueChange = { text = it }, singleLine = true,
                placeholder = { Text("What's on your mind? Try: dentist tue 9am") },
                shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = LocalSea.current.card, focusedContainerColor = LocalSea.current.card),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
            Action("Add", ::add, Modifier.height(48.dp), enabled = found != null, weight = Weight.STRONG)
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, top = 6.dp)) {
        Text(
            when {
                text.isBlank() -> "Days, times, lengths and repeats are picked up for you."
                found == null -> "Add a few words to say what it is."
                else -> "${found.title}: ${found.reading(model.today)}"
            },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (onEmpty != null) Action("Add a whole list", onEmpty, weight = Weight.QUIET, small = true)
        }
    }
}

@Composable
private fun Missed(tasks: List<Task>, model: AppModel, onOpen: (Task) -> Unit) {
    Column(Modifier.fillMaxWidth().glass().padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text("Missed", style = MaterialTheme.typography.titleMedium)
            tasks.forEach { task ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${task.title}, ${task.date.label(model.today)}${task.time?.let { " at ${it.label()}" }.orEmpty()}", Modifier.weight(1f))
                    Action("It's done", { model.toggle(task) }, weight = Weight.QUIET)
                    Action("Today", { model.reschedule(task) }, weight = Weight.QUIET)
                    Action("Another day", { onOpen(task) }, weight = Weight.QUIET)
                }
            }
    }
}

@Composable
fun DayHeader(column: Column, today: LocalDate) {
    val left = column.tasks.filter { !it.done }.sumOf { it.minutes }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
        Text(if (column.date == today) "Today" else column.date.weekday().take(3) + " " + column.date.day,
            style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).alignByBaseline())
        if (left > 0) Text(minutesLabel(left), Modifier.alignByBaseline(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TodayEnd(tasks: List<Task>, level: Level) {
    val text = when {
        tasks.isEmpty() -> "Nothing here yet. Add one thing, or enjoy the calm."
        tasks.any { !it.done } -> return
        level == Level.LOW -> "That was plenty. The rest can wait."
        else -> "All done for today."
    }
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp))
}

@Composable
fun WeekScreen(model: AppModel, onOpen: (Task) -> Unit, onAdd: (LocalDate) -> Unit) {
    var week by rememberSaveable { mutableStateOf(0) }
    val state = model.state
    val today = model.today
    val moves = remember(state, today) { state.suggestions(today) }
    val first = today.plusDays(week * 7)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (week == 0) "The next seven days" else "${first.short()} to ${first.plusDays(6).short()}",
                style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            Action("Earlier", { week-- })
            if (week != 0) Action("Now", { week = 0 })
            Action("Later", { week++ })
        }
        Board(
            columns = columnsFor(state.tasks, moves, (0..6).map(first::plusDays), model.settling),
            rows = { width ->
                val perRow = when { width >= 1150 -> 7; width >= 760 -> 4; width >= 480 -> 2; else -> 1 }
                (0..6).chunked(perRow).map { row -> row.map { it to 1f } }
            },
            gliding = !state.settings.reducedMotion,
            header = { DayHeader(it, today) },
            footer = { column -> Action("Add", { onAdd(column.date) }, weight = Weight.QUIET) },
            card = { column, task ->
                TaskCard(task, waiting = task.id in moves && column.date != today,
                    onToggle = { model.toggle(task) }, onOpen = { onOpen(task) }, onKeep = { model.keepToday(task) }, fresh = model.newest == task.id, onStep = { model.toggleStep(task, it) })
            },
        )
    }
}
