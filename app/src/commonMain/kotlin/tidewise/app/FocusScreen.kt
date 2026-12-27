package tidewise.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import tidewise.core.Ambience
import tidewise.core.Focus
import tidewise.core.Task
import tidewise.core.find
import tidewise.core.focusLengths

/** One task and the otter. The water sinks as the time passes. */
@Composable
fun FocusScreen(model: AppModel, computer: Computer) {
    val focus = model.focus
    var now by remember { mutableLongStateOf(computer.millis()) }
    LaunchedEffect(focus) {
        while (true) {
            now = computer.millis()
            if (focus == null || focus.paused || focus.over(now)) break
            delay(250)
        }
    }
    val over = focus?.over(now) == true
    LaunchedEffect(over) {
        if (over) computer.tell("Time is up", "${minutesLabel(focus.minutes)} of ${focus.title}.")
    }
    val ambience = model.state.settings.ambience.takeIf { focus != null && !focus.paused && !over } ?: Ambience.NONE
    DisposableEffect(ambience) {
        computer.play(ambience)
        onDispose { computer.play(Ambience.NONE) }
    }

    val colors = MaterialTheme.colorScheme
    val gifts = LocalGifts.current
    val turn by rememberTurn()
    val part by animateFloatAsState(
        if (focus == null) 1f else focus.left(now).toFloat() / (focus.minutes * 60_000L), if (LocalStill.current) snap() else tween(300, easing = LinearEasing),
    )
    val pose = when { focus == null -> Pose.SAIL; over -> Pose.CHEER; focus.paused -> Pose.SAIL; else -> Pose.WORK }
    Box(Modifier.fillMaxSize().background(LocalSea.current.sky)) {
        Canvas(Modifier.fillMaxSize()) {
            val level = size.height * (0.93f - 0.27f * part)
            wave(level - 8.dp.toPx(), 9.dp.toPx(), turn + 2f, colors.primary.copy(alpha = 0.35f))
            val front = Swell(level, 8.dp.toPx(), turn, 1f, size.width)
            translate(size.width / 2, front.y(size.width / 2)) {
                rotate(front.tilt(size.width / 2), Offset.Zero) { crew(pose, stanceOf(pose, turn), 1.35.dp.toPx(), blink = turn in 1.2f..1.29f, gifts = gifts) }
            }
            water(front, colors.primary)
        }
        Column(
            Modifier.align(Alignment.TopCenter).padding(24.dp).widthIn(max = 620.dp).fillMaxWidth()
                .background(colors.surfaceContainer, MaterialTheme.shapes.large).border(1.dp, colors.outlineVariant, MaterialTheme.shapes.large)
                .verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when {
                focus == null -> Choose(model) { task, minutes -> model.startFocus(task, minutes, computer.millis()) }
                over -> Finished(model, focus, computer)
                else -> Running(model, focus, focus.left(now), computer)
            }
        }
    }
}

@Composable
private fun ColumnScope.Choose(model: AppModel, onStart: (Task?, Int) -> Unit) {
    val tasks = remember(model.state.tasks, model.today) { model.openToday().sortedBy { it.fixed }.take(6) }
    var task by remember { mutableStateOf(tasks.firstOrNull()) }
    var minutes by remember(task) { mutableStateOf(task?.minutes?.coerceAtMost(120) ?: 25) }
    Text("What do you want to focus on?", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        tasks.forEach { Pill(it.title, task == it, { task = it }) }
        Pill("Just quiet time", task == null, { task = null })
    }
    Segments(focusLengths(task).map { it to minutesLabel(it) }, minutes, { minutes = it }, small = true)
    Sounds(model)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Action("Back", { model.focusOpen = false })
        Action("Start", { onStart(task, minutes) }, weight = Weight.STRONG)
    }
}

@Composable
private fun Running(model: AppModel, focus: Focus, left: Long, computer: Computer) {
    Text(focus.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
    val seconds = (left + 999) / 1000
    Text("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}", style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.primary)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Action(if (focus.paused) "Go on" else "Pause", { model.pauseFocus(computer.millis()) }, weight = Weight.STRONG)
        Action("Stop", { model.endFocus(computer.millis()) })
    }
    Sounds(model)
}

@Composable
private fun Finished(model: AppModel, focus: Focus, computer: Computer) {
    Text("Time is up", style = MaterialTheme.typography.headlineMedium)
    Text("${minutesLabel(focus.minutes)} of ${focus.title}. Nice and steady.", textAlign = TextAlign.Center)
    val task = focus.taskId?.let(model.state::find)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (task != null && !task.done) Action("It's done", { model.endFocus(computer.millis(), done = true) }, weight = Weight.STRONG)
        Action("5 more minutes", { model.endFocus(computer.millis(), stay = true); model.startFocus(task, 5, computer.millis()) })
        Action("Back to the day", { model.endFocus(computer.millis()) })
    }
}

@Composable
private fun Sounds(model: AppModel) = Segments(
    listOf(Ambience.NONE to "Quiet", Ambience.RAIN to "Rain", Ambience.SEA to "Sea", Ambience.NIGHT to "Night"),
    model.state.settings.ambience, { choice -> model.settings { it.copy(ambience = choice) } }, small = true,
)
