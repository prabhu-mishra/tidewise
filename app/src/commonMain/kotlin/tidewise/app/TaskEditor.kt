package tidewise.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import tidewise.core.Effort
import tidewise.core.MINUTES_RANGE
import tidewise.core.Repeat
import tidewise.core.RepeatKind
import tidewise.core.Task
import tidewise.core.readTask

/** Dates can be typed the same way as in quick add: "fri", "jan 5" or "2027-01-05". */
fun readDate(text: String, today: LocalDate): LocalDate? =
    readTask("x $text", today, "x")?.takeIf { it.title == "X" && it.time == null && it.repeat == null && text.isNotBlank() }?.date

fun readTime(text: String, today: LocalDate): LocalTime? =
    readTask("x $text", today, "x")?.takeIf { it.title == "X" && it.date == today && it.repeat == null }?.time

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskEditor(task: Task, isNew: Boolean, today: LocalDate, onSave: (Task) -> Unit, onDelete: () -> Unit, onSkip: () -> Unit, onClose: () -> Unit) {
    var title by remember { mutableStateOf(task.title) }
    var dateText by remember { mutableStateOf(task.date.toString()) }
    var timeText by remember { mutableStateOf(task.time?.label().orEmpty()) }
    var minutesText by remember { mutableStateOf(task.minutes.toString()) }
    var effort by remember { mutableStateOf(task.effort) }
    var important by remember { mutableStateOf(task.important) }
    var fixed by remember { mutableStateOf(task.fixed) }
    var repeat by remember { mutableStateOf(task.repeat) }

    val date = readDate(dateText, today)
    val time = readTime(timeText, today)
    val timeIsFine = timeText.isBlank() || time != null
    val minutes = minutesText.toIntOrNull()?.takeIf { it in MINUTES_RANGE }
    val ready = title.isNotBlank() && date != null && timeIsFine && minutes != null

    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }

    fun save() {
        if (!ready) return
        onSave(
            task.copy(
                title = title.trim(), time = time, minutes = minutes, effort = effort, important = important, fixed = fixed, repeat = repeat,
                date = if (repeat != null && repeat != task.repeat) repeat!!.firstOnOrAfter(date) else date,
                pinnedOn = task.pinnedOn.takeIf { date == task.date },
            ).let { if (isNew) it.copy(scheduled = it.date) else it },
        )
    }

    Dialog(onDismissRequest = onClose) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.background, modifier = Modifier.widthIn(max = 560.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(if (isNew) "New task" else "Change it", style = MaterialTheme.typography.headlineMedium)
                OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth().focusRequester(first), label = { Text("What") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(dateText, { dateText = it }, Modifier.weight(1.3f), label = { Text("Day") }, singleLine = true, isError = date == null,
                        supportingText = { Text(date?.label(today) ?: "Try fri or jan 5") })
                    OutlinedTextField(timeText, {
                        val before = readTime(timeText, today)
                        timeText = it
                        val now = readTime(it, today)
                        if (before == null && now != null) fixed = true
                        if (it.isBlank()) fixed = false
                    }, Modifier.weight(1f), label = { Text("Time") }, singleLine = true, isError = !timeIsFine,
                        supportingText = { Text(if (timeIsFine) "Optional" else "Try 3pm or 15:00") })
                    OutlinedTextField(minutesText, { minutesText = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f), label = { Text("Minutes") },
                        singleLine = true, isError = minutes == null, supportingText = { Text("5 to 600") })
                }
                Choice("Effort") {
                    Effort.entries.forEach { FilterChip(effort == it, { effort = it }, { Text(it.label()) }) }
                }
                Choice("Repeat") {
                    val on = date ?: today
                    val kinds = listOf(null to "never", RepeatKind.DAILY to "daily", RepeatKind.WEEKLY to "weekly", RepeatKind.MONTHLY to "monthly")
                    kinds.forEach { (kind, name) ->
                        FilterChip(repeat?.kind == kind, {
                            repeat = when (kind) {
                                null -> null
                                RepeatKind.DAILY -> Repeat.Daily
                                RepeatKind.WEEKLY -> Repeat.weekly(on.dayOfWeek.isoDayNumber)
                                RepeatKind.MONTHLY -> Repeat.monthly(on.day)
                            }
                        }, { Text(name) })
                    }
                }
                repeat?.takeIf { it.kind == RepeatKind.WEEKLY }?.let { rule ->
                    Choice("On") {
                        (1..7).forEach { day ->
                            FilterChip(day in rule.weekdays, {
                                val days = if (day in rule.weekdays) rule.weekdays - day else rule.weekdays + day
                                if (days.isNotEmpty()) repeat = rule.copy(weekdays = days)
                            }, { Text(DAY_NAMES[day - 1].take(3)) })
                        }
                    }
                }
                Mark("Important", "Chosen first on a lighter day", important) { important = it }
                Mark("Stays put", "Never moved, like an appointment", fixed) { fixed = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isNew) TextButton(onDelete) { Text("Delete") }
                    if (!isNew && task.repeat != null && !task.done) TextButton(onSkip) { Text("Skip this time") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClose) { Text("Cancel") }
                    Button(::save, enabled = ready) { Text("Save") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choice(name: String, chips: @Composable () -> Unit) = Column {
    Text(name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
}

@Composable
private fun Mark(name: String, help: String, on: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Checkbox(on, onCheckedChange = null)
        Column {
            Text(name)
            Text(help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
