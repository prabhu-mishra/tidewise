package tidewise.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import tidewise.core.Birthday
import tidewise.core.Design
import tidewise.core.Level
import tidewise.core.Task
import tidewise.core.birthdaysOn
import tidewise.core.daylight
import tidewise.core.levelOf
import tidewise.core.missed
import tidewise.core.plusDays
import tidewise.core.readTask
import tidewise.core.stillOpen
import tidewise.core.suggestions
import tidewise.core.timesThisWeek

fun inDayOrder(settling: Set<String>) = compareBy<Task>({ it.done && it.id !in settling }, { it.time == null }, { it.time }, { !it.important }, { it.effort }, { it.id })

/** The tasks shown on each day, with suggested moves applied. */
private fun columnsFor(tasks: List<Task>, moves: Map<String, LocalDate>, days: List<LocalDate>, settling: Set<String>): List<Column> {
    val byDay = tasks.groupBy { moves[it.id] ?: it.date }
    // What sank comes last, in the order it sank, so nothing that is already there gives up its place.
    val order = moves.keys.withIndex().associate { it.value to it.index }
    return days.map { day ->
        val here = byDay[day].orEmpty()
        val sunk = here.filter { it.date != day && it.id in moves }.map { it.id }.toSet()
        Column(day, here.sortedWith(compareBy<Task> { if (it.id in sunk) order.getValue(it.id) else -1 }.then(inDayOrder(settling))), sunk)
    }
}

/** The sea from the side: the sky and the boat on top, and each day a deeper layer of water. [top] lies on the sky. */
@Composable
fun TodayScreen(
    model: AppModel, shownEnergy: Float, quickAdd: FocusRequester, now: () -> LocalDateTime, height: Dp, side: Dp, above: Dp, below: Dp, tabsHere: Boolean,
    onEmpty: () -> Unit, onOpen: (Task) -> Unit, onMyDay: () -> Unit, top: @Composable (Color) -> Unit,
) {
    val state = model.state
    val today = model.today
    val energy = state.energyOn(today)
    val moves = remember(state.tasks, state.settings, levelOf(energy), today) { state.suggestions(today) }
    val columns = remember(state.tasks, moves, today, model.settling) { columnsFor(state.tasks, moves, (0 until LAYERS).map(today::plusDays), model.settling) }
    val times = remember(state.tasks, today) { state.timesThisWeek(today) }
    val looks = LocalLooks.current
    // In a narrow window the tabs take a second row, so the boat stays further down.
    val roomy = side >= 32.dp || !tabsHere
    val breath = rememberBreath(model)
    val phase = remember { mutableFloatStateOf(0f) }
    val sky = rememberSky(state.settings.skyFollowsClock, now)

    CompositionLocalProvider(LocalDrift provides phase) { Column(Modifier.fillMaxWidth().heightIn(min = height).background(looks.depths.last())) {
        Box {
            TideControl(shownEnergy, energy, model.finished, model.added, model.gesture, sky, looks.depths.first(), looks.surface, looks.water.scheme.primary, above + if (roomy) 150.dp else 206.dp, breath, phase, { model.act(Pose.WAVE) }, model::setEnergy,
                Modifier.fillMaxWidth().height(above + if (roomy) 300.dp else 360.dp).clipToBounds())
            Box(Modifier.padding(top = above).padding(horizontal = side, vertical = if (tabsHere) 20.dp else 8.dp)) { top(sky.ink) }
        }
        OnWater {
            Box { DeepWater(0, Modifier.matchParentSize(), first = true); Column(Modifier.fillMaxWidth().padding(horizontal = side).padding(top = 4.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Text(if (breath == null) levelOf(energy).line() else if (breath.inwards) "Breathe in" else "Breathe out", Modifier.semantics { if (breath != null) liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                    Segments(listOf(Level.LOW to "Low tide", Level.MEDIUM to "Mid tide", Level.HIGH to "High tide"), levelOf(energy), { level ->
                        model.setEnergy(when (level) { Level.LOW -> 20; Level.MEDIUM -> 55; Level.HIGH -> 90 })
                    })
                }
                val open = state.stillOpen(today, now().time)
                if (open != null) Action("My day: ${open.sentence()}", onMyDay, small = true, lines = 3)
                CareRow(model, phase, now)
                Washed(model)
                QuickAdd(model, quickAdd, onEmpty)
                val missed = state.missed(today)
                if (missed.isNotEmpty()) Missed(missed, model, onOpen)
            } }
        }
        Layers(
            columns = columns,
            side = side,
            gliding = !model.still,
            panel = { DeepWater(it) },
            header = { OnWater { LayerName(it, today) } },
            footer = { column -> if (column.date == today) OnWater { TodayEnd(column.tasks, levelOf(energy)) } },
            card = { column, task ->
                val layer = columns.indexOf(column)
                val waiting = task.id in column.sunk
                Sinking(layer) {
                    OnCard(waiting, layer) { TaskCard(task, waiting = waiting, wide = true,
                        onToggle = { model.toggle(task) }, onOpen = { onOpen(task) }, onKeep = { model.keepToday(task) }, fresh = model.newest == task.id,
                        onStep = { model.toggleStep(task, it) }, times = if (task.repeat != null && column.date == today) times[task.title.lowercase()] ?: 0 else 0) }
                }
            },
        )
        Spacer(Modifier.weight(1f))
        Seabed(Modifier.fillMaxWidth().height(110.dp))
        Spacer(Modifier.fillMaxWidth().height(below).background(lerp(looks.depths.last(), SAND, 0.30f)))
    } }
}

/** [air] goes from 0 to 1 and back. */
class Lungs(private val lungs: FloatState, val inwards: Boolean) { val air: Float get() = lungs.floatValue }

/** Null when nobody is breathing along. It ends by itself, and when the screen is left. */
@Composable
private fun rememberBreath(model: AppModel): Lungs? {
    val still = LocalStill.current
    val lungs = remember { mutableFloatStateOf(0f) }
    var inwards by remember { mutableStateOf(true) }
    /** So slow that the pace of calm water is enough. */
    suspend fun fill(to: Float, millis: Int) {
        val from = lungs.floatValue
        val steps = (millis / CALM).toInt().coerceAtLeast(1)
        for (step in 1..steps) {
            delay(millis.toLong() / steps)
            lungs.floatValue = from + (to - from) * (1f - cos(PI.toFloat() * step / steps)) / 2
        }
    }
    LaunchedEffect(model.breathing) {
        if (model.breathing) {
            for (breath in model.breaths) {
                inwards = breath.inwards
                if (still) delay(breath.millis.toLong()) else fill(if (inwards) 1f else 0f, breath.millis)
            }
            model.breathing = false
        } else if (still) lungs.floatValue = 0f else if (lungs.floatValue > 0f) fill(0f, 900)
    }
    DisposableEffect(Unit) { onDispose { model.breathing = false } }
    // Only looks at whether there is air, so a breath does not compose the screen again for each picture.
    val empty by remember { derivedStateOf { lungs.floatValue == 0f } }
    return if (model.breathing || !empty) Lungs(lungs, inwards) else null
}

@Composable
private fun rememberSky(followsClock: Boolean, now: () -> LocalDateTime): SkyLook {
    val looks = LocalLooks.current
    var minute by remember { mutableStateOf(now().time) }
    LaunchedEffect(followsClock) { while (followsClock) { minute = now().time; delay(30_000) } }
    val light = if (followsClock) daylight(minute) else daylight(LocalTime(12, 0))
    return remember(light, looks.dark) { skyOf(light, looks.dark) }
}

/** One layer. Its upper edge is a wave that lies over the layer above. */
@Composable
private fun DeepWater(index: Int, modifier: Modifier = Modifier, first: Boolean = false) {
    val color = LocalLooks.current.depths[index]
    val design = LocalDesign.current
    val light = LocalLight.current
    val drift = LocalDrift.current
    var at by remember { mutableStateOf(Offset.Zero) }
    Canvas(modifier.onGloballyPositioned { at = it.positionInRoot() }) {
        drawRect(color)
        if (design == Design.GLASS) clipRect {
            translate(-at.x, -at.y) { underwater(light, drift.floatValue, lightAt(index), at, size) }
            // Below the open sea the beams begin softly.
            if (first) drawRect(Brush.verticalGradient(listOf(color, color.copy(alpha = 0f)), endY = 90.dp.toPx()))
        }
        if (index == 0) return@Canvas
        val swell = Swell(0f, 7.dp.toPx(), index * 1.7f, 1.4f, size.width)
        fun edge(down: Float) = Path().apply {
            moveTo(0f, 14.dp.toPx())
            var x = 0f
            while (x < size.width + 8f) { lineTo(x.coerceAtMost(size.width), swell.y(x) + down); x += 8f }
            lineTo(size.width, 14.dp.toPx())
            close()
        }
        // Slabs of clay lie on each other: a soft shade above, and light on the edge.
        if (design == Design.CLAY) {
            for (n in 1..4) drawPath(edge(-n * 2.dp.toPx()), Color.Black, alpha = 0.07f)
            drawPath(edge(0f), lerp(color, Color.White, 0.22f))
            drawPath(edge(2.5.dp.toPx()), color)
        } else drawPath(edge(0f), color)
    }
}

@Composable
private fun LayerName(column: Column, today: LocalDate) {
    val left = column.tasks.filter { !it.done }.sumOf { it.minutes }
    val name = when (column.date) { today -> "Today"; today.plusDays(1) -> "Tomorrow"; else -> column.date.weekday() }
    Column(Modifier.fillMaxWidth()) {
        Text(name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(listOfNotNull(column.date.short(), minutesLabel(left).takeIf { left > 0 }).joinToString(", "),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A task that goes deeper sways a little and leaves bubbles. */
@Composable
private fun Sinking(layer: Int, content: @Composable () -> Unit) {
    val still = LocalStill.current
    val fall = remember { Animatable(1f) }
    var was by remember { mutableIntStateOf(layer) }
    LaunchedEffect(layer) {
        val deeper = layer > was
        was = layer
        if (deeper && !still) { fall.snapTo(0f); fall.animateTo(1f, tween(900, easing = LinearEasing)) }
    }
    Box(
        Modifier.graphicsLayer { rotationZ = 1.4f * sin(fall.value * 3.5f * PI.toFloat()) * (1f - fall.value) }
            .drawBehind {
                val part = fall.value
                if (part < 1f) for ((n, x) in listOf(0.22f, 0.5f, 0.71f).withIndex()) {
                    val up = (part * 1.25f - n * 0.12f).coerceIn(0f, 1f)
                    if (up > 0f) drawCircle(Color.White, (3f + n % 2 * 1.8f).dp.toPx(), Offset(size.width * x + 5.dp.toPx() * sin(up * 9f + n), -46.dp.toPx() * up), alpha = 0.6f * (1f - up), style = Stroke(1.5.dp.toPx()))
                }
            },
        propagateMinConstraints = true,
    ) { content() }
}

private val SAND = Color(0xFFE3C48F)

/** The ground of the sea, below the last day. */
@Composable
private fun Seabed(modifier: Modifier) {
    val looks = LocalLooks.current
    Canvas(modifier) {
        val deep = looks.depths.last()
        val sand = lerp(deep, SAND, 0.30f)
        val ground = Swell(size.height - 34.dp.toPx(), 9.dp.toPx(), 0.8f, 0.9f, size.width)
        val kelp = lerp(deep, Color(0xFF6FA35A), 0.45f)
        for ((n, x) in listOf(0.06f, 0.085f, 0.11f, 0.71f, 0.735f, 0.93f).withIndex()) {
            val foot = Offset(size.width * x, ground.y(size.width * x) + 6.dp.toPx())
            val tall = (34 + n * 23 % 32).dp.toPx()
            drawPath(Path().apply {
                moveTo(foot.x, foot.y)
                cubicTo(foot.x - 12.dp.toPx(), foot.y - tall * 0.35f, foot.x + 13.dp.toPx(), foot.y - tall * 0.65f, foot.x - 2.dp.toPx(), foot.y - tall)
            }, kelp, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
        }
        water(ground, sand)
        val stone = lerp(sand, Color.Black, 0.16f)
        for ((x, r) in listOf(0.20f to 9f, 0.225f to 5f, 0.47f to 7f, 0.83f to 11f, 0.855f to 6f)) {
            val at = Offset(size.width * x, ground.y(size.width * x) + 3.dp.toPx())
            drawOval(stone, at - Offset(r.dp.toPx() * 1.4f, r.dp.toPx() * 0.7f), Size(r.dp.toPx() * 2.8f, r.dp.toPx() * 1.6f))
        }
    }
}

@Composable
fun QuickAdd(model: AppModel, focus: FocusRequester, onEmpty: (() -> Unit)? = null, bare: Boolean = LocalWet.current, onAdded: () -> Unit = {}) {
    var text by rememberSaveable { mutableStateOf("") }
    val found = remember(text, model.today) { readTask(text, model.today, "preview") }
    fun add() { if (model.addText(text)) { text = ""; onAdded() } }
    // The line below says what was understood, so it must not hide behind a keyboard.
    val whole = remember { BringIntoViewRequester() }
    var typing by remember { mutableStateOf(false) }
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(typing, keyboard, text.isEmpty()) { if (typing && keyboard > 0) { delay(120); whole.bringIntoView() } }
    Column(Modifier.bringIntoViewRequester(whole).onFocusChanged { typing = it.hasFocus }.then(if (bare) Modifier.padding(bottom = 4.dp) else Modifier.material(Part.PANEL).padding(16.dp))) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(text, { text = it }, Modifier.weight(1f), hint = if (LocalTouch.current) "Try: dentist tue 9am" else "What's on your mind? Try: dentist tue 9am", onDone = ::add, inner = Modifier.focusRequester(focus))
            Action("Add", ::add, Modifier.height(FIELD), enabled = found != null, weight = Weight.STRONG)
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
    Column(Modifier.fillMaxWidth().material(Part.PANEL).padding(horizontal = 20.dp, vertical = 14.dp)) {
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
    Row(Modifier.fillMaxWidth().padding(start = 3.dp, top = 4.dp, bottom = 4.dp), Arrangement.spacedBy(4.dp)) {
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
fun WeekScreen(model: AppModel, span: @Composable () -> Unit, onOpen: (Task) -> Unit, onAdd: (LocalDate) -> Unit) {
    var week by rememberSaveable { mutableStateOf(0) }
    val state = model.state
    val today = model.today
    val moves = remember(state, today) { state.suggestions(today) }
    val first = today.plusDays(week * 7)
    var editing by remember { mutableStateOf<Birthday?>(null) }
    editing?.let { BirthdaySheet(it, model, isNew = false) { editing = null } }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        CalendarHead(if (week == 0) "The next seven days" else "${first.short()} to ${first.plusDays(6).short()}", span, week == 0, { week-- }, { week = 0 }, { week++ })
        Board(
            columns = columnsFor(state.tasks, moves, (0..6).map(first::plusDays), model.settling),
            rows = { width ->
                val perRow = when { width >= 1150 -> 7; width >= 760 -> 4; width >= 480 -> 2; else -> 1 }
                (0..6).chunked(perRow).map { row -> row.map { it to 1f } }
            },
            gliding = !model.still,
            header = { column ->
                Column {
                    DayHeader(column, today)
                    state.birthdaysOn(column.date).forEach { BirthdayRow(it, column.date, tight = true) { editing = it } }
                }
            },
            footer = { column -> Action("Add", { onAdd(column.date) }, weight = Weight.QUIET) },
            card = { column, task ->
                TaskCard(task, waiting = task.id in column.sunk,
                    onToggle = { model.toggle(task) }, onOpen = { onOpen(task) }, onKeep = { model.keepToday(task) }, fresh = model.newest == task.id, onStep = { model.toggleStep(task, it) })
            },
        )
    }
}
