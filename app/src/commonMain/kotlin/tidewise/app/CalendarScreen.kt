package tidewise.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.datetime.LocalDate
import tidewise.core.Birthday
import tidewise.core.CalendarDay
import tidewise.core.Span
import tidewise.core.Task
import tidewise.core.calendar
import tidewise.core.firstOfMonth
import tidewise.core.monthOf
import tidewise.core.newId
import tidewise.core.plusDays
import tidewise.core.plusMonths

/** The week or the month. */
@Composable
fun CalendarScreen(model: AppModel, onOpen: (Task) -> Unit, onAdd: (LocalDate) -> Unit) {
    val span = @Composable {
        Segments(listOf(Span.WEEK to "Week", Span.MONTH to "Month"), model.state.settings.span, { new -> model.settings { it.copy(span = new) } })
    }
    if (model.state.settings.span == Span.WEEK) WeekScreen(model, span, onOpen, onAdd) else Month(model, span, onOpen, onAdd)
}

/** A title, the choice of [span], and the way to earlier and later. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarHead(title: String, span: @Composable () -> Unit, isNow: Boolean, onEarlier: () -> Unit, onNow: () -> Unit, onLater: () -> Unit) =
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            span()
            Action("Earlier", onEarlier)
            if (!isNow) Action("Now", onNow)
            Action("Later", onLater)
        }
    }

@Composable
private fun Month(model: AppModel, span: @Composable () -> Unit, onOpen: (Task) -> Unit, onAdd: (LocalDate) -> Unit) {
    val chosen = model.calendarDay
    val today = model.today
    val month = chosen.firstOfMonth()
    fun show(first: LocalDate) { model.calendarDay = if (first == today.firstOfMonth()) today else first }
    val days = remember(model.state, month, today) { model.state.calendar(monthOf(month), today) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        CalendarHead("${chosen.monthName()} ${chosen.year}", span, month == today.firstOfMonth(), { show(month.plusMonths(-1)) }, { model.calendarDay = today }, { show(month.plusMonths(1)) })
        BoxWithConstraints {
            val beside = maxWidth >= 980.dp
            val grid = @Composable { modifier: Modifier -> Grid(model, days, month, modifier) }
            val day = @Composable { modifier: Modifier -> Column(modifier) { Day(model, days.first { it.date == chosen }, onOpen, onAdd) } }
            if (beside) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { grid(Modifier.weight(2.5f)); day(Modifier.weight(1f)) }
            else Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { grid(Modifier); day(Modifier) }
        }
    }
}

/** The arrow keys go from day to day, and Tab leaves the month. */
@Composable
private fun Grid(model: AppModel, days: List<CalendarDay>, month: LocalDate, modifier: Modifier) = BoxWithConstraints(modifier.fillMaxWidth().material(Part.PANEL)) {
    val roomy = maxWidth >= 640.dp
    val focus = remember { FocusRequester() }
    var byKey by remember { mutableStateOf(0) }
    LaunchedEffect(byKey) { if (byKey > 0) focus.requestFocus() }
    // Every past day has the colour of its own tide.
    val settings = model.state.settings
    val dark = LocalLooks.current.dark
    val waters = remember(settings.water, dark) { (0..10).map { lookFor(settings.water, it * 10f, dark).scheme.primary } }
    val gap = if (roomy) 6.dp else 3.dp
    Column(
        Modifier.padding(if (roomy) 16.dp else 8.dp).onPreviewKeyEvent { event ->
            val step = when (event.key) { Key.DirectionLeft -> -1; Key.DirectionRight -> 1; Key.DirectionUp -> -7; Key.DirectionDown -> 7; else -> return@onPreviewKeyEvent false }
            if (event.type == KeyEventType.KeyDown) { model.calendarDay = model.calendarDay.plusDays(step); byKey++ }
            true
        },
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            DAY_NAMES.forEach { Text(it.take(if (roomy) 3 else 2), Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        days.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                week.forEach { day ->
                    val on = day.date == model.calendarDay
                    val tide = model.state.energy[day.date]?.takeIf { day.date < model.today }
                    Cell(day, on, day.date == model.today, day.date.month == month.month, tide, waters[(tide ?: 0) / 10], roomy, Modifier.weight(1f).then(if (on) Modifier.focusRequester(focus) else Modifier).focusProperties { canFocus = on }) { model.calendarDay = day.date }
                }
            }
        }
    }
}

private const val LINES = 4

/** The part of the water in a past day that can be seen through. Words stay readable over it. */
const val PAST_WATER = 0.17f

@Composable
private fun Cell(day: CalendarDay, on: Boolean, isToday: Boolean, inMonth: Boolean, tide: Int?, water: Color, roomy: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ink = if (on) colors.onPrimary else if (inMonth || tide != null) colors.onSurface else colors.onSurfaceVariant
    // Over water, faint words would be hard to read.
    val soft = if (on) colors.onPrimary else if (tide != null) colors.onSurface else colors.onSurfaceVariant
    val shape = MaterialTheme.shapes.small
    val count = day.tasks.size
    Column(
        // As high as four lines of words, so it grows with the size of the text.
        modifier.height(with(LocalDensity.current) { if (roomy) 96.sp.toDp() + 14.dp else 44.sp.toDp() + 8.dp })
            .selectable(on, null, touch(shape, if (on) colors.onPrimary else colors.primary), role = Role.RadioButton, onClick = onClick)
            .saying("${day.date.weekday()} ${day.date.short()}" + when (count) { 0 -> ""; 1 -> ", 1 task"; else -> ", $count tasks" } + day.birthdays.joinToString("") { ", ${it.sentence(day.date)}" })
            .then(if (on) Modifier.material(Part.STRONG, shape) else if (inMonth) Modifier.material(Part.CARD, shape) else Modifier)
            .clip(shape)
            .drawBehind { if (tide != null && !on) wave(size.height * (1f - 0.9f * tide / 100f), 2.dp.toPx(), day.date.day * 0.8f, water.copy(alpha = PAST_WATER)) }
            .padding(horizontal = if (roomy) 7.dp else 2.dp, vertical = 5.dp),
        horizontalAlignment = if (roomy) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        val ring = isToday && !on
        val cake = @Composable { if (day.birthdays.isNotEmpty()) Glyph(Icon.CAKE, true, size = if (roomy) 17.sp else 13.sp, ink = if (on) colors.onPrimary else if (tide != null) colors.onSurface else colors.primary) }
        Row(if (roomy) Modifier.fillMaxWidth() else Modifier, if (roomy) Arrangement.SpaceBetween else Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
            Text(
                "${day.date.day}", Modifier.then(if (ring) Modifier.background(colors.primary, CircleShape).padding(horizontal = 7.dp) else Modifier),
                color = if (ring) colors.onPrimary else ink, style = if (isToday) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge, maxLines = 1,
            )
            cake()
        }
        val all = day.tasks.map { it to true } + day.coming.map { it to false }
        if (roomy) {
            val shown = if (all.size > LINES) all.take(LINES - 1) else all
            shown.forEach { (task, real) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Dot(real, task.done, if (real && !task.done) (if (on) colors.onPrimary else colors.primary) else soft)
                    Text(task.title, color = if (real && !task.done) ink else soft, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (all.size > LINES) Text("${all.size - shown.size} more", color = soft, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        } else Row(Modifier.fillMaxHeight(), Arrangement.spacedBy(3.dp), Alignment.CenterVertically) {
            all.take(4).forEach { (task, real) -> Dot(real, task.done, if (real && !task.done) (if (on) colors.onPrimary else colors.primary) else soft) }
        }
    }
}

/** Replaces the many words in a day with one sentence, and keeps that it can be pressed. */
private fun Modifier.saying(text: String) = semantics(mergeDescendants = true) { contentDescription = text }

/** Full for a task, a ring for what is not a task yet, small for what is done. */
@Composable
private fun Dot(real: Boolean, done: Boolean, color: Color) = Canvas(Modifier.size(7.dp)) {
    if (real) drawCircle(color, if (done) size.width / 4 else size.width / 2)
    else drawCircle(color, size.width / 2 - 0.7.dp.toPx(), style = Stroke(1.4.dp.toPx()))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Day(model: AppModel, day: CalendarDay, onOpen: (Task) -> Unit, onAdd: (LocalDate) -> Unit) =
    DayPanel(if (day.date == model.today) "Today, ${day.date.short()}" else "${day.date.weekday()}, ${day.date.short()}", Icon.CALENDAR) {
        var editing by remember { mutableStateOf<Birthday?>(null) }
        day.birthdays.forEach { BirthdayRow(it, day.date) { editing = it } }
        TasksOn(model, day.date, onOpen)
        if (day.coming.isNotEmpty()) Text("Comes again: " + day.coming.joinToString(", ") { it.title }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Action("Add a task", { onAdd(day.date) })
            Action("Add a birthday", { editing = Birthday(newId(), "", day.date.month.ordinal + 1, day.date.day) })
        }
        editing?.let { birthday -> BirthdaySheet(birthday, model, isNew = model.state.birthdays.none { it.id == birthday.id }) { editing = null } }
    }
