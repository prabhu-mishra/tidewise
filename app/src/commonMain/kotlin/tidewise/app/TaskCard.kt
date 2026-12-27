package tidewise.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tidewise.core.Step
import tidewise.core.Task
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** [times] is how often a repeating task was done this week. [waiting] marks a task from today that is only suggested for this day. A [fresh] card grows into place. */
@Composable
fun TaskCard(task: Task, waiting: Boolean, onToggle: () -> Unit, onOpen: () -> Unit, onKeep: () -> Unit, fresh: Boolean = false, onStep: (Int) -> Unit = {}, times: Int = 0, wide: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val still = LocalStill.current
    val grown = remember { Animatable(if (fresh && !still) 0f else 1f) }
    LaunchedEffect(Unit) { grown.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 380f)) }

    Column(
        Modifier.fillMaxWidth()
            .graphicsLayer {
                val size = 0.86f + 0.14f * grown.value
                scaleX = size; scaleY = size; alpha = (grown.value * 2).coerceIn(0f, 1f)
            }
            .clickable(null, touch(shape), onClick = onOpen)
            .then(when {
                // Solid, because it glides over the others on its way down.
                task.done -> Modifier.material(Part.CARD, shape, colors.surfaceContainer)
                task.important && !waiting -> Modifier.material(Part.CARD, shape, colors.primaryContainer)
                else -> Modifier.material(Part.CARD, shape)
            })
            .padding(start = 4.dp, end = if (waiting && wide) 8.dp else 12.dp, top = 6.dp, bottom = 6.dp),
    ) {
        Row {
            Tick(task.done, task.title, onToggle = onToggle)
            Column(Modifier.padding(top = 5.dp, bottom = 5.dp).weight(1f)) {
                Title(task)
                Text(if (waiting) "${minutesLabel(task.minutes)}, sank from today" else task.details(),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = if (wide) 1 else 3, overflow = TextOverflow.Ellipsis)
                if (times > 0) Text(if (times == 1) "once this week" else "$times times this week",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            if (waiting && wide) FloatBack(onKeep)
        }
        val next = task.steps.indexOfFirst { !it.done }
        if (next >= 0 && !task.done) NextStep(task.steps, next) { onStep(next) }
        if (waiting && !wide) Action("Float it back", onKeep, Modifier.align(Alignment.End).padding(bottom = 4.dp), small = true)
    }
}

/** An arrow up. It takes no extra height, so cards beside each other stay in line. */
@Composable
private fun RowScope.FloatBack(onKeep: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(
        Modifier.align(Alignment.CenterVertically).padding(start = 2.dp).size(32.dp)
            .clickable(null, touch(CircleShape), role = Role.Button, onClick = onKeep)
            .semantics { contentDescription = "Float it back" }
            .background(ink.copy(alpha = 0.12f), CircleShape).border(1.dp, ink.copy(alpha = 0.3f), CircleShape),
    ) {
        val line = 2.dp.toPx()
        val (x, y) = center.x to center.y
        val up = 6.dp.toPx()
        drawLine(ink, Offset(x, y + up), Offset(x, y - up), line, StrokeCap.Round)
        for (way in listOf(-1, 1)) drawLine(ink, Offset(x, y - up), Offset(x + way * 5.dp.toPx(), y - up + 5.dp.toPx()), line, StrokeCap.Round)
    }
}

/** The first open step, with its own small tick. */
@Composable
private fun NextStep(steps: List<Step>, next: Int, onDone: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(start = 32.dp)
            .toggleable(false, null, touch(MaterialTheme.shapes.small), role = Role.Checkbox) { onDone() }
            .semantics { contentDescription = "Step done: ${steps[next].text}" }.padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(13.dp)) { drawRoundRect(colors.outline, style = Stroke(1.5.dp.toPx()), cornerRadius = CornerRadius(4.dp.toPx())) }
        Text(steps[next].text, Modifier.padding(start = 8.dp).weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text("${next.coerceAtLeast(steps.count { it.done }) + 1} of ${steps.size}", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

/** The line through a finished title is drawn from left to right, one row of text after another. */
@Composable
private fun Title(task: Task) {
    val colors = MaterialTheme.colorScheme
    val line by animateFloatAsState(if (task.done) 1f else 0f, if (LocalStill.current) snap() else tween(360, delayMillis = if (task.done) 90 else 0))
    var text by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        task.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
        color = if (task.done) colors.onSurfaceVariant else colors.onSurface,
        maxLines = 3, overflow = TextOverflow.Ellipsis, onTextLayout = { text = it },
        modifier = Modifier.drawWithContent {
            drawContent()
            val rows = text ?: return@drawWithContent
            var left = line * (0 until rows.lineCount).sumOf { rows.getLineRight(it).toDouble() }.toFloat()
            for (row in 0 until rows.lineCount) {
                if (left <= 0f) break
                val y = (rows.getLineTop(row) + rows.getLineBottom(row)) / 2 + 1.dp.toPx()
                drawLine(colors.onSurfaceVariant, Offset(0f, y), Offset(minOf(left, rows.getLineRight(row)), y), 1.6.dp.toPx(), StrokeCap.Round)
                left -= rows.getLineRight(row)
            }
        },
    )
}

@Composable
fun Tick(done: Boolean, name: String, enabled: Boolean = true, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val still = LocalStill.current
    val fill by animateFloatAsState(if (done) 1f else 0f, if (still) snap() else spring(dampingRatio = 0.5f, stiffness = 480f))
    val stroke by animateFloatAsState(if (done) 1f else 0f, if (still) snap() else tween(240, delayMillis = if (done) 70 else 0))
    val burst = remember { Animatable(1f) }
    var was by remember { mutableStateOf(done) }
    LaunchedEffect(done) {
        val finished = done && !was
        was = done
        if (finished && !still) { burst.snapTo(0f); burst.animateTo(1f, tween(520, easing = LinearOutSlowInEasing)) }
    }
    Box(
        Modifier.size(40.dp).alpha(if (enabled) 1f else 0.5f)
            .toggleable(done, null, touch(CircleShape), enabled = enabled, role = Role.Checkbox) { onToggle() }
            .semantics { contentDescription = "Done: $name" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp)) {
            if (fill < 1f) drawCircle(colors.outline, radius = size.width / 2 - 1.dp.toPx(), style = Stroke(1.8.dp.toPx()))
            if (fill > 0f) drawCircle(colors.primary, radius = size.width / 2 * fill)
            if (stroke > 0f) check(stroke) { from, to -> drawLine(colors.onPrimary, from, to, 2.2.dp.toPx(), StrokeCap.Round) }
            if (burst.value < 1f) repeat(7) { n ->
                val angle = 2 * PI.toFloat() * n / 7 - 0.4f
                val away = size.width * (0.5f + 0.62f * burst.value)
                val fall = 7.dp.toPx() * burst.value * burst.value
                drawCircle(colors.primary, (if (n % 2 == 0) 2.6f else 1.8f).dp.toPx() * (1 - burst.value * 0.7f),
                    Offset(center.x + cos(angle) * away, center.y + sin(angle) * away + fall))
            }
        }
    }
}

/** Draws the first [part] of a tick mark. */
private fun DrawScope.check(part: Float, line: (Offset, Offset) -> Unit) {
    val start = Offset(size.width * .29f, size.height * .52f)
    val turn = Offset(size.width * .44f, size.height * .67f)
    val end = Offset(size.width * .71f, size.height * .36f)
    line(start, start + (turn - start) * (part / 0.35f).coerceAtMost(1f))
    if (part > 0.35f) line(turn, turn + (end - turn) * ((part - 0.35f) / 0.65f).coerceAtMost(1f))
}
