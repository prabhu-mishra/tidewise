package tidewise.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import tidewise.core.Sleep
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val SHELL = Color(0xFFF3D9C4)
private val SHELL_DARK = Color(0xFFB9826B)

/** Press the shell to drink a cup. It dips into the sea and comes up fuller. */
@Composable
fun Shell(cups: Int, onDrink: () -> Unit) {
    val still = LocalStill.current
    val dip = remember { Animatable(1f) }
    var before by remember { mutableIntStateOf(cups) }
    LaunchedEffect(cups) {
        val more = cups > before
        before = cups
        if (more && !still) { dip.snapTo(0f); dip.animateTo(1f, tween(780, easing = LinearEasing)) } else dip.snapTo(1f)
    }
    // It fills while it is under water, and is full from the eighth cup.
    val full by animateFloatAsState((cups / 8f).coerceAtMost(1f), if (still) snap() else tween(260, delayMillis = 260))
    Row(
        Modifier.clickable(null, touch(MaterialTheme.shapes.control), role = Role.Button, onClickLabel = "Drink a cup", onClick = onDrink)
            .material(Part.CONTROL).clip(MaterialTheme.shapes.control)
            .padding(end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(62.dp, 44.dp)) {
            val down = sin(PI.toFloat() * dip.value)
            translate(34.dp.toPx(), 35.dp.toPx() + 17.dp.toPx() * down) {
                rotate(-24f * sin(FULL_TURN * dip.value), Offset(0f, -12.dp.toPx())) { shell(1.dp.toPx(), full) }
            }
            val sea = Swell(33.dp.toPx() - 2.dp.toPx() * down, 1.8.dp.toPx(), 0.9f + 5f * dip.value, 0.9f, size.width)
            water(sea, Brush.horizontalGradient(0f to WATER.copy(alpha = 0.75f), 0.7f to WATER.copy(alpha = 0.55f), 1f to Color.Transparent), Color.Transparent)
        }
        Text(when (cups) { 0 -> "Drink"; 1 -> "1 cup"; else -> "$cups cups" }, style = MaterialTheme.typography.labelLarge)
    }
}

/** A scallop shell that stands on its hinge, like a cup. The hinge is at 0, 0. */
private fun DrawScope.shell(unit: Float, full: Float) = scale(unit, Offset.Zero) {
    fun rim(part: Float, far: Float): Offset {
        val angle = PI.toFloat() * (1.12f + 0.76f * part)
        return Offset(cos(angle) * far * 0.82f, sin(angle) * far - 1f)
    }
    val ribs = 5
    val shape = Path().apply {
        moveTo(-3.5f, 0f)
        rim(0f, 21f).let { lineTo(it.x, it.y) }
        for (n in 0 until ribs) {
            val top = rim((n + 0.5f) / ribs, 29f)
            val end = rim((n + 1f) / ribs, 23f.takeIf { n < ribs - 1 } ?: 21f)
            quadraticTo(top.x, top.y, end.x, end.y)
        }
        lineTo(3.5f, 0f)
        close()
    }
    drawPath(shape, SHELL)
    if (full > 0f) clipPath(shape) { drawRect(WATER, Offset(-24f, -3f - 21f * full), Size(48f, 30f)) }
    for (n in 1 until ribs) drawLine(SHELL_DARK, Offset((n - ribs / 2f) * 1.2f, -2f), rim(n / ribs.toFloat(), 20f), 1.1f, StrokeCap.Round, alpha = 0.75f)
    drawPath(shape, SHELL_DARK, style = Stroke(1.5f, join = StrokeJoin.Round))
}

/** How far up the kelp can lie, in units of the otter. The first one is not said yet. */
private val PLACES = listOf<Pair<Sleep?, Float>>(null to 51f, Sleep.BAD to 33f, Sleep.OKAY to 12f, Sleep.GOOD to -25f)
private const val UNIT = 0.86f
private const val MIDDLE = 62f

/** Pull the kelp over the otter. It breathes with [turn]. The further up it goes, the better the night was. */
@Composable
fun Blanket(sleep: Sleep?, turn: FloatState, onSleep: (Sleep?) -> Unit) {
    val still = LocalStill.current
    val step = PLACES.indexOfFirst { it.first == sleep }
    val now by rememberUpdatedState(step)
    val say by rememberUpdatedState(onSleep)
    val edge = remember { Animatable(PLACES[step].second) }
    var held by remember { mutableStateOf(false) }
    var pulled by remember { mutableFloatStateOf(0f) }
    // Also runs after letting go, so the kelp settles in its place even when nothing changed.
    LaunchedEffect(step, held) {
        if (held) return@LaunchedEffect
        if (still) edge.snapTo(PLACES[step].second) else edge.animateTo(PLACES[step].second, spring(dampingRatio = 0.7f, stiffness = 320f))
    }
    LaunchedEffect(pulled) { if (held) edge.snapTo(pulled) }
    val interactions = remember { MutableInteractionSource() }
    val words = when (sleep) { null -> "Slept? Pull the kelp up"; Sleep.BAD -> "Slept badly"; Sleep.OKAY -> "Slept okay"; Sleep.GOOD -> "Slept well" }
    fun go(to: Int) { if (to in PLACES.indices && to != now) say(PLACES[to].first) }
    Row(
        Modifier
            .semantics(mergeDescendants = true) {
                contentDescription = "How you slept"
                stateDescription = when (sleep) { null -> "Not said yet"; Sleep.BAD -> "Bad"; Sleep.OKAY -> "Okay"; Sleep.GOOD -> "Good" }
                progressBarRangeInfo = ProgressBarRangeInfo(step.toFloat(), 0f..3f, steps = 2)
                setProgress { go(it.roundToInt().coerceIn(0, 3)); true }
            }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionUp, Key.DirectionRight -> go(now + 1)
                    Key.DirectionDown, Key.DirectionLeft -> go(now - 1)
                    else -> return@onKeyEvent false
                }
                true
            }
            .indication(interactions, touch(MaterialTheme.shapes.control)).focusable(interactionSource = interactions)
            .material(Part.CONTROL).clip(MaterialTheme.shapes.control)
            .padding(end = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(Modifier.size(150.dp, 44.dp).pointerInput(Unit) {
            fun place(x: Float) = (x.toDp().value - MIDDLE) / UNIT
            awaitEachGesture {
                val down = awaitFirstDown()
                var from = down.position.x
                if (down.type == PointerType.Touch) {
                    // Up or down belongs to the page. Sideways pulls, and a tap puts the kelp there.
                    val pull = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                    if (pull == null && currentEvent.changes.none { it.id == down.id && it.changedToUp() }) return@awaitEachGesture
                    if (pull != null) from = pull.position.x
                } else down.consume()
                pulled = place(from).coerceIn(-28f, 56f)
                held = true
                drag(down.id) { it.consume(); pulled = place(it.position.x).coerceIn(-28f, 56f) }
                go(PLACES.indices.minBy { abs(PLACES[it].second - pulled) })
                held = false
            }
        }) {
            translate(MIDDLE.dp.toPx(), 28.dp.toPx()) { sleepingOtter(UNIT.dp.toPx(), turn.floatValue, edge.value) }
            water(Swell(36.dp.toPx(), 1.6.dp.toPx(), turn.floatValue, 1f, size.width), Brush.horizontalGradient(0f to WATER.copy(alpha = 0.6f), 0.85f to WATER.copy(alpha = 0.45f), 1f to Color.Transparent), Color.Transparent)
        }
        Text(words, Modifier.widthIn(min = 76.dp), style = MaterialTheme.typography.labelLarge)
    }
}
