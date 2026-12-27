package tidewise.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tidewise.core.levelOf
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.time.TimeSource

private const val BOTTOM = 0.90f
private const val BOAT = 0.55f
private const val BUOY = 0.09f

/**
 * The sky and the surface of the sea. Drag anywhere in it to raise or lower the tide.
 * [highest] is where the water is at 100 percent. [breath] lifts the sea and the otter. [clock] is moved on by the water, so others can move with it. [shown] is the level being drawn, which may still be gliding to its new value.
 */
@Composable
fun TideControl(
    shown: Float, energy: Int, finished: Int, added: Int, gesture: Gesture, sky: SkyLook, sea: Color, surface: Color, buoy: Color, highest: Dp, breath: Lungs?, clock: MutableFloatState,
    onPoke: () -> Unit, onChange: (Int) -> Unit, modifier: Modifier = Modifier,
) {
    val moving = !LocalStill.current
    val gifts = LocalGifts.current
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val focus = remember { FocusRequester() }
    val change by rememberUpdatedState(onChange)
    val poke by rememberUpdatedState(onPoke)
    val current by rememberUpdatedState(energy)

    var phase by clock
    var slosh by remember { mutableFloatStateOf(0f) }
    // Counts from the model tell what just happened.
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
    var from by remember { mutableStateOf(Pose.SAIL) }
    var pose by remember { mutableStateOf(Pose.SAIL) }
    val mix = remember { Animatable(1f) }
    suspend fun strike(next: Pose) {
        if (next == pose) return
        from = pose
        pose = next
        if (moving) { mix.snapTo(0f); mix.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 260f)) } else mix.snapTo(1f)
    }
    var answered by remember { mutableIntStateOf(gesture.number) }
    LaunchedEffect(gesture) {
        if (gesture.number != answered) {
            answered = gesture.number
            strike(gesture.pose)
            delay(1500)
        }
        strike(Pose.SAIL)
    }
    val flowing = moving && LocalWindowInfo.current.isWindowFocused
    val calm = if (LocalTouch.current) CALM_ON_BATTERY else CALM
    LaunchedEffect(flowing) {
        var last = TimeSource.Monotonic.markNow()
        var before = level
        while (flowing) {
            // Calm water needs few frames. Moving water gets all of them.
            if (slosh < 0.02f && before == level && pose == Pose.SAIL) delay(calm) else withFrameNanos { }
            val seconds = last.seconds()
            last = TimeSource.Monotonic.markNow()
            slosh = (slosh * exp(-1.7f * seconds) + abs(level - before) * 0.03f).coerceAtMost(1f)
            if (slosh < 0.001f) slosh = 0f
            before = level
            phase = (phase + seconds * (0.7f + 3f * slosh)) % FULL_TURN
        }
    }

    val number = rememberTextMeasurer()
    val label = MaterialTheme.typography.titleLarge
    Canvas(
        modifier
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
            .pointerInput(highest) {
                val top = highest.toPx() / size.height
                fun send(y: Float) {
                    val part = 1 - (y / size.height - top) / (BOTTOM - top)
                    change((part * 100).roundToInt().coerceIn(0, 100))
                }
                fun onCrew(at: Offset): Boolean {
                    val water = size.height * (BOTTOM - (BOTTOM - top) * level / 100f)
                    return abs(at.x - size.width * BOAT) < 66.dp.toPx() && at.y in water - 100.dp.toPx()..water + 10.dp.toPx()
                }
                fun onBuoy(at: Offset): Boolean {
                    val water = size.height * (BOTTOM - (BOTTOM - top) * level / 100f)
                    return abs(at.x - size.width * BUOY - 28.dp.toPx()) < 46.dp.toPx() && at.y in water - 72.dp.toPx()..water + 34.dp.toPx()
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // A finger that swipes over the sea scrolls the page, so it moves the tide only by its buoy.
                    if (down.type == PointerType.Touch && !onBuoy(down.position)) {
                        if (onCrew(down.position) && waitForUpOrCancellation() != null) poke()
                        return@awaitEachGesture
                    }
                    // The ring around the buoy is for keys.
                    if (down.type != PointerType.Touch) focus.requestFocus()
                    if (onCrew(down.position)) {
                        // A click greets the otter. Dragging from there still moves the tide.
                        val dragged = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                        if (dragged == null) { poke(); return@awaitEachGesture }
                        send(dragged.position.y)
                        drag(dragged.id) { it.consume(); send(it.position.y) }
                        return@awaitEachGesture
                    }
                    if (down.type != PointerType.Touch) send(down.position.y)
                    drag(down.id) { it.consume(); send(it.position.y) }
                }
            },
    ) {
        val top = highest.toPx() / size.height
        val level = size.height * (BOTTOM - (BOTTOM - top) * shown / 100f) - 16.dp.toPx() * (breath?.air ?: 0f)
        val turn = phase
        sky(sky, level, turn)
        water(level - 9.dp.toPx(), (7 + 8 * slosh).dp.toPx(), phase + 2f, 1.3f, lerp(surface, sky.low, 0.45f))
        val front = Swell(level, (6 + 10 * slosh).dp.toPx(), phase, 1f, size.width)
        val x = size.width * BOAT
        translate(x, front.y(x) - 14.dp.toPx() * sin(PI.toFloat() * hop.value)) {
            rotate((front.tilt(x) * 1.3f).coerceIn(-8f, 8f) - 7f * sin(FULL_TURN * hop.value), Offset.Zero) {
                val stance = stanceOf(from, turn).to(stanceOf(pose, turn), mix.value).let { if (breath == null || pose != Pose.SAIL) it else it.copy(eyes = 0f, breath = breath.air, lean = 0f) }
                crew(pose, stance, 1.12.dp.toPx(), blink = turn in 1.2f..1.29f || turn in 3.9f..3.99f, gifts = gifts)
            }
        }
        val at = size.width * BUOY + 28.dp.toPx()
        // How far the buoy can go
        for (n in 0..12) drawCircle(sky.ink, 1.5.dp.toPx(), Offset(at, size.height * (top + (BOTTOM - top) * n / 12f)), alpha = 0.45f)
        translate(at, front.y(at)) {
            rotate((front.tilt(at) * 1.6f).coerceIn(-10f, 10f), Offset.Zero) { buoy(number.measure("${shown.roundToInt()}", label), buoy, focused) }
        }
        water(front, Brush.verticalGradient(listOf(surface, sea), level, size.height), Color.White.copy(alpha = 0.55f))
        if (drop.value < 1f) droplet(front, size.width * 0.36f, drop.value, lerp(surface, Color.White, 0.3f), Color.White)
        water(Swell(level + 30.dp.toPx(), 5.dp.toPx(), phase + 4f, 1.6f, size.width), Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.07f), Color.Transparent), level + 24.dp.toPx(), size.height), Color.Transparent)
    }
}

/** Shows the energy, and that the surface can be moved. The water line is at y = 0. */
private fun DrawScope.buoy(number: TextLayoutResult, color: Color, focused: Boolean) {
    fun at(x: Float, y: Float) = Offset(x.dp.toPx(), y.dp.toPx())
    val body = Path().apply {
        val (a, b, c, d) = listOf(at(-20f, -26f), at(20f, -26f), at(28f, 12f), at(-28f, 12f))
        moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close()
    }
    val round = Stroke(9.dp.toPx(), join = StrokeJoin.Round)
    if (focused) drawPath(body, Color.White, style = Stroke(17.dp.toPx(), join = StrokeJoin.Round))
    if (focused) drawPath(body, Color(0xFF10191C), style = Stroke(13.dp.toPx(), join = StrokeJoin.Round))
    drawPath(body, color, style = round)
    drawPath(body, color)
    // Two small arrows: it goes up and down
    for (way in listOf(-1f, 1f)) drawPath(Path().apply {
        val y = if (way < 0) -49f else -38f
        val (a, b, c) = listOf(at(-5f, y - 2.5f * way), at(0f, y + 2.5f * way), at(5f, y - 2.5f * way))
        moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y)
    }, color, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawText(number, Color(0xFF10191C), Offset(-number.size.width / 2f, -13.dp.toPx() - number.size.height / 2f))
}

/** Runs [answer] when [count] goes up, but not when the pool first appears. */
@Composable
private fun OnRise(count: Int, moving: Boolean, answer: suspend CoroutineScope.() -> Unit) {
    var seen by remember { mutableIntStateOf(count) }
    LaunchedEffect(count) {
        if (count > seen && moving) { seen = count; answer() } else seen = count
    }
}
