package tidewise.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tidewise.core.levelOf
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TOP = 0.31f
private const val BOTTOM = 0.90f

/**
 * A pool of water. Drag anywhere in it to raise or lower the tide.
 * [shown] is the level being drawn, which may still be gliding to its new value.
 */
@Composable
fun TideControl(shown: Float, energy: Int, finished: Int, added: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val moving = !LocalStill.current
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val focus = remember { FocusRequester() }
    val change by rememberUpdatedState(onChange)
    val current by rememberUpdatedState(energy)

    var phase by remember { mutableFloatStateOf(0f) }
    var slosh by remember { mutableFloatStateOf(0f) }
    val hop = remember { Animatable(1f) }
    val drop = remember { Animatable(1f) }
    val level by rememberUpdatedState(shown)
    OnRise(finished, moving) {
        hop.snapTo(0f)
        hop.animateTo(1f, tween(620, easing = LinearEasing))
        slosh = (slosh + 0.7f).coerceAtMost(1f)
    }
    OnRise(added, moving) {
        drop.snapTo(0f)
        launch { delay(300); slosh = (slosh + 0.5f).coerceAtMost(1f) }
        drop.animateTo(1f, tween(1000, easing = LinearEasing))
    }
    val flowing = moving && LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(flowing) {
        var last = -1L
        var before = level
        while (flowing) {
            // Calm water needs few frames. Moving water gets all of them.
            if (slosh < 0.02f && before == level) delay(40)
            withFrameNanos { now ->
                val seconds = if (last < 0) 0f else ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
                slosh = (slosh * exp(-1.7f * seconds) + abs(level - before) * 0.03f).coerceAtMost(1f)
                before = level
                phase = (phase + seconds * (0.7f + 3f * slosh)) % (2 * PI.toFloat())
            }
        }
    }

    Canvas(
        modifier.clip(MaterialTheme.shapes.large)
            .border(if (focused) 3.dp else 1.dp, if (focused) colors.primary else colors.outlineVariant, MaterialTheme.shapes.large)
            .semantics {
                contentDescription = "Tide, your energy today"
                stateDescription = "$energy percent. ${levelOf(energy).line()}"
                progressBarRangeInfo = ProgressBarRangeInfo(energy.toFloat(), 0f..100f)
                setProgress { change(it.roundToInt().coerceIn(0, 100)); true }
            }
            .focusRequester(focus)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val next = when (event.key) {
                    Key.DirectionUp, Key.DirectionRight -> current + 5
                    Key.DirectionDown, Key.DirectionLeft -> current - 5
                    Key.PageUp -> current + 25
                    Key.PageDown -> current - 25
                    Key.MoveHome -> 0
                    Key.MoveEnd -> 100
                    else -> return@onKeyEvent false
                }
                change(next.coerceIn(0, 100))
                true
            }
            .focusable(interactionSource = interactions)
            .pointerInput(Unit) {
                fun send(y: Float) {
                    val part = 1 - (y / size.height - TOP) / (BOTTOM - TOP)
                    change((part * 100).roundToInt().coerceIn(0, 100))
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    focus.requestFocus()
                    send(down.position.y)
                    drag(down.id) { it.consume(); send(it.position.y) }
                }
            },
    ) {
        drawRect(colors.surfaceContainer)
        val level = size.height * (BOTTOM - (BOTTOM - TOP) * shown / 100f)
        for (mark in listOf(35, 70)) {
            val y = size.height * (BOTTOM - (BOTTOM - TOP) * mark / 100f)
            var x = 24.dp.toPx()
            while (x < size.width - 24.dp.toPx()) {
                drawCircle(colors.outlineVariant, 1.2.dp.toPx(), Offset(x, y))
                x += 12.dp.toPx()
            }
        }
        water(level - 5.dp.toPx(), (6 + 7 * slosh).dp.toPx(), phase + 2f, 1.3f, colors.primary.copy(alpha = 0.35f))
        val front = Swell(level, (5 + 9 * slosh).dp.toPx(), phase, 1f, size.width)
        boat(front, size.width * 0.72f, hop.value, colors.onSurface, lerp(colors.surfaceContainerHigh, colors.primary, 0.12f))
        water(front, colors.primary)
        if (drop.value < 1f) droplet(front, size.width * 0.3f, drop.value, colors.primary, colors.onPrimary)
        water(level + 26.dp.toPx(), 5.dp.toPx(), phase + 4f, 1.6f, colors.onPrimary.copy(alpha = 0.10f))
    }
}

/** One wave. Every part repeats after a full turn of [phase], so it never jumps. */
private class Swell(val level: Float, val height: Float, val phase: Float, val speed: Float, width: Float) {
    private val length = (2 * PI / width.coerceAtLeast(1f)).toFloat()
    fun y(x: Float) = level + height * (0.65f * sin(x * length * 2.2f * speed + phase) + 0.35f * sin(x * length * 4.1f * speed - 2 * phase))
    fun slope(x: Float) = height * length * speed *
        (0.65f * 2.2f * cos(x * length * 2.2f * speed + phase) + 0.35f * 4.1f * cos(x * length * 4.1f * speed - 2 * phase))
}

/** A plain wave across the whole area, filled down to the bottom. */
fun DrawScope.wave(level: Float, height: Float, phase: Float, color: Color) = water(level, height, phase, 1f, color)

private fun DrawScope.water(level: Float, height: Float, phase: Float, speed: Float, color: Color) =
    water(Swell(level, height, phase, speed, size.width), color)

private fun DrawScope.water(swell: Swell, color: Color) {
    val path = Path().apply {
        moveTo(0f, size.height)
        var x = 0f
        while (x < size.width) { lineTo(x, swell.y(x)); x += 6f }
        lineTo(size.width, swell.y(size.width))
        lineTo(size.width, size.height)
        close()
    }
    drawPath(path, color)
}

/** Falls for the first third, then leaves rings on the surface. */
private fun DrawScope.droplet(swell: Swell, x: Float, part: Float, color: Color, foam: Color) {
    val surface = swell.y(x)
    if (part < 0.3f) {
        val fall = part / 0.3f
        val y = surface * fall * fall
        drawCircle(color, 4.dp.toPx(), Offset(x, y))
        drawCircle(color, 2.2.dp.toPx(), Offset(x, y - 5.dp.toPx()))
    } else {
        val spread = (part - 0.3f) / 0.7f
        for (lag in listOf(0f, 0.25f)) {
            val reach = (spread - lag).coerceAtLeast(0f) * 64.dp.toPx()
            drawOval(foam.copy(alpha = 0.7f * (1 - spread)), Offset(x - reach, surface + 6.dp.toPx() - reach * 0.12f),
                androidx.compose.ui.geometry.Size(reach * 2, reach * 0.24f), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
        }
    }
}

/** Runs [answer] when [count] goes up, but not when the pool first appears. */
@Composable
private fun OnRise(count: Int, moving: Boolean, answer: suspend CoroutineScope.() -> Unit) {
    var seen by remember { mutableIntStateOf(count) }
    LaunchedEffect(count) {
        if (count > seen && moving) { seen = count; answer() } else seen = count
    }
}

/** A paper boat that rides the front wave. */
private fun DrawScope.boat(swell: Swell, x: Float, hop: Float, ink: Color, paper: Color) {
    val unit = 1.dp.toPx()
    val tilt = atan(swell.slope(x)) * 180f / PI.toFloat() * 1.6f - 13f * sin(2 * PI.toFloat() * hop)
    translate(x, swell.y(x) + (2 - 24 * sin(PI.toFloat() * hop)) * unit) {
        rotate(tilt, Offset.Zero) {
            fun shape(vararg points: Pair<Float, Float>) = Path().apply {
                points.forEachIndexed { i, (px, py) -> if (i == 0) moveTo(px * unit, py * unit) else lineTo(px * unit, py * unit) }
                close()
            }
            val sail = shape(0f to -27f, 13f to -8f, -13f to -8f)
            val fold = shape(0f to -27f, 13f to -8f, 0f to -8f)
            val hull = shape(-25f to -12f, -12f to -8f, 12f to -8f, 25f to -12f, 14f to 5f, -14f to 5f)
            drawPath(sail, paper)
            drawPath(fold, ink.copy(alpha = 0.16f))
            drawPath(hull, paper)
            val line = androidx.compose.ui.graphics.drawscope.Stroke(1.3f * unit, join = androidx.compose.ui.graphics.StrokeJoin.Round)
            drawPath(sail, ink, style = line)
            drawPath(hull, ink, style = line)
        }
    }
}
