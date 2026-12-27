package tidewise.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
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
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.time.TimeSource

private const val TOP = 0.37f
private const val BOTTOM = 0.90f
private const val BOAT = 0.7f

/**
 * A pool of water. Drag anywhere in it to raise or lower the tide.
 * [shown] is the level being drawn, which may still be gliding to its new value.
 */
@Composable
fun TideControl(
    shown: Float, energy: Int, finished: Int, added: Int, gesture: Gesture,
    onPoke: () -> Unit, onChange: (Int) -> Unit, modifier: Modifier = Modifier,
) {
    val moving = !LocalStill.current
    val gifts = LocalGifts.current
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val focus = remember { FocusRequester() }
    val change by rememberUpdatedState(onChange)
    val poke by rememberUpdatedState(onPoke)
    val current by rememberUpdatedState(energy)

    var phase by remember { mutableFloatStateOf(0f) }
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
    LaunchedEffect(flowing) {
        var last = TimeSource.Monotonic.markNow()
        var before = level
        while (flowing) {
            // Calm water needs few frames. Moving water gets all of them.
            if (slosh < 0.02f && before == level && pose == Pose.SAIL) delay(CALM) else withFrameNanos { }
            val seconds = last.seconds()
            last = TimeSource.Monotonic.markNow()
            slosh = (slosh * exp(-1.7f * seconds) + abs(level - before) * 0.03f).coerceAtMost(1f)
            if (slosh < 0.001f) slosh = 0f
            before = level
            phase = (phase + seconds * (0.7f + 3f * slosh)) % FULL_TURN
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
                fun onCrew(at: Offset): Boolean {
                    val water = size.height * (BOTTOM - (BOTTOM - TOP) * level / 100f)
                    return abs(at.x - size.width * BOAT) < 50.dp.toPx() && at.y in water - 76.dp.toPx()..water + 8.dp.toPx()
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    focus.requestFocus()
                    if (onCrew(down.position)) {
                        // A click greets the otter. Dragging from there still moves the tide.
                        val dragged = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                        if (dragged == null) { poke(); return@awaitEachGesture }
                        send(dragged.position.y)
                        drag(dragged.id) { it.consume(); send(it.position.y) }
                        return@awaitEachGesture
                    }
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
        val x = size.width * BOAT
        val turn = phase
        translate(x, front.y(x) - 14.dp.toPx() * sin(PI.toFloat() * hop.value)) {
            rotate(front.tilt(x) * 1.3f - 7f * sin(FULL_TURN * hop.value), Offset.Zero) {
                val stance = stanceOf(from, turn).to(stanceOf(pose, turn), mix.value)
                crew(pose, stance, 0.86.dp.toPx(), blink = turn in 1.2f..1.29f || turn in 3.9f..3.99f, gifts = gifts)
            }
        }
        water(front, colors.primary)
        if (drop.value < 1f) droplet(front, size.width * 0.3f, drop.value, colors.primary, colors.onPrimary)
        water(level + 26.dp.toPx(), 5.dp.toPx(), phase + 4f, 1.6f, colors.onPrimary.copy(alpha = 0.10f))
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
