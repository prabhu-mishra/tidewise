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
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import kotlinx.datetime.LocalDate
import tidewise.core.Level
import tidewise.core.Task
import tidewise.core.levelOf
import tidewise.core.missed
import tidewise.core.plusDays
import tidewise.core.readTask
import tidewise.core.suggestions

private val inDayOrder = compareBy<Task>({ it.done }, { it.time == null }, { it.time }, { !it.important }, { it.effort }, { it.id })

/** The tasks shown on each day, with suggested moves applied. */
private fun columnsFor(tasks: List<Task>, moves: Map<String, LocalDate>, days: List<LocalDate>): List<Column> {
    val byDay = tasks.groupBy { moves[it.id] ?: it.date }
    return days.map { Column(it, byDay[it].orEmpty().sortedWith(inDayOrder)) }
}

@Composable
fun TodayScreen(model: AppModel, shownEnergy: Float, quickAdd: FocusRequester, onOpen: (Task) -> Unit) {
    val state = model.state
    val today = model.today
    val energy = state.energyOn(today)
    val moves = remember(state.tasks, state.settings, levelOf(energy), today) { state.suggestions(today) }
    val columns = remember(state.tasks, moves, today) { columnsFor(state.tasks, moves, (0..4).map(today::plusDays)) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Tide(model, shownEnergy, energy)
        QuickAdd(model, quickAdd)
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
                    onToggle = { model.toggle(task) }, onOpen = { onOpen(task) }, onKeep = { model.keepToday(task) })
            },
        )
    }
}

@Composable
private fun Tide(model: AppModel, shown: Float, energy: Int) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val moving = !model.state.settings.reducedMotion
    val words: @Composable ColumnScope.() -> Unit = {
        Text("$energy%", style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.primary)
        Text(levelOf(energy).line(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.heightIn(min = 48.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Low" to 15, "Half" to 50, "High" to 100).forEach { (name, value) ->
                FilterChip(selected = levelOf(energy) == levelOf(value), onClick = { model.setEnergy(value) }, label = { Text(name) })
            }
        }
    }
    val pool: @Composable (Modifier) -> Unit = { TideControl(shown, energy, moving, model::setEnergy, it.height(190.dp)) }
    if (maxWidth > 640.dp) Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(236.dp), content = words)
        pool(Modifier.weight(1f))
    } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(content = words)
        pool(Modifier.fillMaxWidth())
    }
}

@Composable
private fun QuickAdd(model: AppModel, focus: FocusRequester) {
    var text by rememberSaveable { mutableStateOf("") }
    val found = remember(text, model.today) { readTask(text, model.today, "preview") }
    fun add() { if (model.addText(text)) text = "" }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = text, onValueChange = { text = it }, singleLine = true,
                placeholder = { Text("What's on your mind? Try: dentist tue 9am") },
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
            Button(onClick = ::add, enabled = found != null, shape = MaterialTheme.shapes.medium, modifier = Modifier.height(56.dp)) { Text("Add") }
        }
        Text(
            when {
                text.isBlank() -> "Days, times, lengths and repeats are picked up for you."
                found == null -> "Add a few words to say what it is."
                else -> "${found.title}  →  ${found.reading(model.today)}"
            },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, top = 6.dp),
        )
    }
}

@Composable
private fun Missed(tasks: List<Task>, model: AppModel, onOpen: (Task) -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text("Missed", style = MaterialTheme.typography.titleMedium)
            tasks.forEach { task ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${task.title}, ${task.date.label(model.today)}${task.time?.let { " at ${it.label()}" }.orEmpty()}", Modifier.weight(1f))
                    TextButton({ model.toggle(task) }) { Text("It's done") }
                    TextButton({ model.reschedule(task) }) { Text("Today") }
                    TextButton({ onOpen(task) }) { Text("Another day") }
                }
            }
        }
    }
}

@Composable
fun DayHeader(column: Column, today: LocalDate) {
    val left = column.tasks.filter { !it.done }.sumOf { it.minutes }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.Bottom) {
        Text(if (column.date == today) "Today" else column.date.weekday().take(3) + " " + column.date.day,
            style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (left > 0) Text(minutesLabel(left), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (week == 0) "The next seven days" else "${first.short()} to ${first.plusDays(6).short()}",
                style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            TextButton({ week-- }) { Text("Earlier") }
            if (week != 0) TextButton({ week = 0 }) { Text("Now") }
            TextButton({ week++ }) { Text("Later") }
        }
        Board(
            columns = columnsFor(state.tasks, moves, (0..6).map(first::plusDays)),
            rows = { width ->
                val perRow = when { width >= 1150 -> 7; width >= 760 -> 4; width >= 480 -> 2; else -> 1 }
                (0..6).chunked(perRow).map { row -> row.map { it to 1f } }
            },
            gliding = !state.settings.reducedMotion,
            header = { DayHeader(it, today) },
            footer = { column -> TextButton({ onAdd(column.date) }) { Text("Add") } },
            card = { column, task ->
                TaskCard(task, waiting = task.id in moves && column.date != today,
                    onToggle = { model.toggle(task) }, onOpen = { onOpen(task) }, onKeep = { model.keepToday(task) })
            },
        )
    }
}
