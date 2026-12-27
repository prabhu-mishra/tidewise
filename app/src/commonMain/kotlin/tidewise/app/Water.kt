package tidewise.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.TimeSource

/** Milliseconds between two steps of calm water. */
const val CALM = 60L

/** On a battery. Calm waves are so slow that this still moves them by about one pixel at a time. */
const val CALM_ON_BATTERY = 100L
const val FULL_TURN = 2 * PI.toFloat()

/** Goes round from 0 to a full turn while the window is in use. Slow water needs few frames, so it rests between them. */
@Composable
fun rememberTurn(speed: Float = 0.7f, restMillis: Long = CALM): FloatState {
    val turn = remember { mutableFloatStateOf(0.6f) }
    val flowing = !LocalStill.current && LocalWindowInfo.current.isWindowFocused
    val rest = if (LocalTouch.current) maxOf(restMillis, CALM_ON_BATTERY) else restMillis
    LaunchedEffect(flowing) {
        var last = TimeSource.Monotonic.markNow()
        while (flowing) {
            // Waiting for a frame here would draw everything twice for each step.
            delay(rest)
            turn.floatValue = (turn.floatValue + last.seconds() * speed) % FULL_TURN
            last = TimeSource.Monotonic.markNow()
        }
    }
    return turn
}

/** Seconds since then, but never a jump after the computer was busy. */
fun TimeSource.Monotonic.ValueTimeMark.seconds(): Float = (elapsedNow().inWholeMicroseconds / 1e6f).coerceAtMost(0.2f)

/** One wave. Every part repeats after a full turn of [phase], so it never jumps. */
class Swell(val level: Float, val height: Float, val phase: Float, val speed: Float, width: Float) {
    private val length = (2 * PI / width.coerceAtLeast(1f)).toFloat()
    fun y(x: Float) = level + height * (0.65f * sin(x * length * 2.2f * speed + phase) + 0.35f * sin(x * length * 4.1f * speed - 2 * phase))
    /** In degrees, for something that floats there. */
    fun tilt(x: Float) = atan(slope(x)) * 180f / PI.toFloat()
    private fun slope(x: Float) = height * length * speed *
        (0.65f * 2.2f * cos(x * length * 2.2f * speed + phase) + 0.35f * 4.1f * cos(x * length * 4.1f * speed - 2 * phase))
}

/** A plain wave across the whole area, filled down to the bottom. */
fun DrawScope.wave(level: Float, height: Float, phase: Float, color: Color) = water(level, height, phase, 1f, color)

fun DrawScope.water(level: Float, height: Float, phase: Float, speed: Float, color: Color) =
    water(Swell(level, height, phase, speed, size.width), color)

fun DrawScope.water(swell: Swell, color: Color) = drawPath(body(swell), color)

/** Water with a line of [foam] on top. */
fun DrawScope.water(swell: Swell, brush: Brush, foam: Color) {
    val path = body(swell)
    drawPath(path, brush)
    // The sides and the bottom of this line are outside the picture.
    drawPath(path, foam, style = Stroke(1.6.dp.toPx()))
}

private fun DrawScope.body(swell: Swell) = Path().apply {
    val out = 4.dp.toPx()
    moveTo(-out, size.height + out)
    var x = -out
    while (x < size.width + out) { lineTo(x, swell.y(x)); x += 6f }
    lineTo(size.width + out, swell.y(size.width + out))
    lineTo(size.width + out, size.height + out)
    close()
}

/** Falls for the first third, then leaves rings on the surface. */
fun DrawScope.droplet(swell: Swell, x: Float, part: Float, color: Color, foam: Color) {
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
                Size(reach * 2, reach * 0.24f), style = Stroke(2.dp.toPx()))
        }
    }
}
