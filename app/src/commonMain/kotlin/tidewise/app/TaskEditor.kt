package tidewise.app

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import tidewise.core.Effort
import tidewise.core.MINUTES_RANGE
import tidewise.core.Repeat
import tidewise.core.RepeatKind
import tidewise.core.Step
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

    var steps by remember { mutableStateOf(task.steps) }
    var stepText by remember { mutableStateOf("") }

    val date = readDate(dateText, today)
    val time = readTime(timeText, today)
    val timeIsFine = timeText.isBlank() || time != null
    val minutes = minutesText.toIntOrNull()?.takeIf { it in MINUTES_RANGE }
    val ready = title.isNotBlank() && date != null && timeIsFine && minutes != null

    val first = remember { FocusRequester() }

    fun addStep() { if (stepText.isNotBlank()) { steps = steps + Step(stepText.trim()); stepText = "" } }

    fun save() {
        if (!ready) return
        addStep()
        onSave(
            task.copy(
                title = title.trim(), time = time, minutes = minutes, effort = effort, important = important, fixed = fixed, repeat = repeat, steps = steps,
                date = if (repeat != null && repeat != task.repeat) repeat!!.firstOnOrAfter(date) else date,
                pinnedOn = task.pinnedOn.takeIf { date == task.date },
            ).let { if (isNew) it.copy(scheduled = it.date) else it },
        )
    }

    Sheet(onClose) {
        StartTyping(first, isNew)
        Text(if (isNew) "New task" else "Change it", style = MaterialTheme.typography.headlineMedium)
        Field(title, { title = it }, name = "What", inner = Modifier.focusRequester(first))
        val day = @Composable { modifier: Modifier -> Field(dateText, { dateText = it }, modifier, name = "Day", wrong = date == null, help = date?.label(today) ?: "Try fri or jan 5") }
        val start = @Composable { modifier: Modifier ->
            Field(timeText, {
                val before = readTime(timeText, today)
                timeText = it
                val now = readTime(it, today)
                if (before == null && now != null) fixed = true
                if (it.isBlank()) fixed = false
            }, modifier, name = "Time", wrong = !timeIsFine, help = if (timeIsFine) "Optional" else "Try 3pm or 15:00")
        }
        val length = @Composable { modifier: Modifier -> Field(minutesText, { minutesText = it.filter(Char::isDigit).take(3) }, modifier, name = "Minutes", wrong = minutes == null, help = "5 to 600") }
        BoxWithConstraints {
            // A date needs its room, so on a phone it has a line of its own.
            if (maxWidth >= 380.dp * LocalDensity.current.fontScale) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { day(Modifier.weight(1.3f)); start(Modifier.weight(1f)); length(Modifier.weight(1f)) }
            else Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                day(Modifier)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { start(Modifier.weight(1f)); length(Modifier.weight(1f)) }
            }
        }
        Choice("Effort") {
            Effort.entries.forEach { Pill(it.label(), effort == it, { effort = it }) }
        }
        Choice("Repeat") {
            val on = date ?: today
            val kinds = listOf(null to "never", RepeatKind.DAILY to "daily", RepeatKind.WEEKLY to "weekly", RepeatKind.MONTHLY to "monthly")
            kinds.forEach { (kind, name) ->
                Pill(name, repeat?.kind == kind, {
                    repeat = when (kind) {
                        null -> null
                        RepeatKind.DAILY -> Repeat.Daily
                        RepeatKind.WEEKLY -> Repeat.weekly(on.dayOfWeek.isoDayNumber)
                        RepeatKind.MONTHLY -> Repeat.monthly(on.day)
                    }
                })
            }
        }
        repeat?.takeIf { it.kind == RepeatKind.WEEKLY }?.let { rule ->
            Choice("On") {
                (1..7).forEach { day ->
                    Pill(DAY_NAMES[day - 1].take(3), day in rule.weekdays, {
                        val days = if (day in rule.weekdays) rule.weekdays - day else rule.weekdays + day
                        if (days.isNotEmpty()) repeat = rule.copy(weekdays = days)
                    })
                }
            }
        }
        Choice("Small steps") {}
        steps.forEachIndexed { i, step ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).toggleable(step.done, null, touch(MaterialTheme.shapes.small), role = Role.Checkbox) { on ->
                    steps = steps.mapIndexed { n, old -> if (n == i) old.copy(done = on) else old }
                }.padding(6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Checkbox(step.done, onCheckedChange = null)
                    Text(step.text)
                }
                Action("Remove", { steps = steps.filterIndexed { n, _ -> n != i } }, weight = Weight.QUIET, small = true)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(stepText, { stepText = it }, Modifier.weight(1f), hint = "The first small thing to do", onDone = ::addStep)
            Action("Add step", ::addStep, Modifier.height(FIELD), enabled = stepText.isNotBlank())
        }
        Mark("Important", "Chosen first on a lighter day", important) { important = it }
        Mark("Stays put", "Never moved, like an appointment", fixed) { fixed = it }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!isNew) Action("Delete", onDelete, weight = Weight.QUIET)
            if (!isNew && task.repeat != null && !task.done) Action("Skip this time", onSkip, weight = Weight.QUIET)
            Spacer(Modifier.weight(1f))
            Action("Cancel", onClose, weight = Weight.QUIET)
            Action("Save", ::save, enabled = ready, weight = Weight.STRONG)
        }
    }
}

/** The keyboard of a phone hides half of what was opened, so there it only comes by itself for something new. */
@Composable
internal fun StartTyping(first: FocusRequester, isNew: Boolean) {
    val touch = LocalTouch.current
    LaunchedEffect(Unit) { if (isNew || !touch) first.requestFocus() }
}

/** A window over the planner. It is solid, so that everything in it is easy to read. */
@Composable
fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Dialog(onClose, DialogProperties(usePlatformDefaultWidth = !LocalTouch.current)) {
    val shape = MaterialTheme.shapes.extraLarge
    val edge = LocalSea.current.edge
    val touch = LocalTouch.current
    Surface(
        (if (touch) Modifier.padding(horizontal = 12.dp, vertical = 8.dp) else Modifier).onPreviewKeyEvent { event -> (event.key == Key.Escape && event.type == KeyEventType.KeyDown).also { if (it) onClose() } }.widthIn(max = 560.dp).border(1.dp, Brush.verticalGradient(listOf(edge, edge.copy(alpha = edge.alpha * 0.25f))), shape),
        shape = shape, color = MaterialTheme.colorScheme.surfaceContainer,
    ) { Column(Modifier.verticalScroll(rememberScrollState()).padding(if (touch) 22.dp else 28.dp), Arrangement.spacedBy(14.dp), content = content) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choice(name: String, chips: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
}

@Composable
private fun Mark(name: String, help: String, on: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(on, null, touch(MaterialTheme.shapes.small), role = Role.Checkbox, onValueChange = onChange).padding(6.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Checkbox(on, onCheckedChange = null)
        Column {
            Text(name)
            Text(help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
