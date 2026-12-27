package tidewise.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import tidewise.core.Daylight
import kotlin.math.PI
import kotlin.math.sin

/** [ink] is for words written straight on the sky. */
class SkyLook(val top: Color, val low: Color, val ink: Color, val light: Daylight)

private fun mixOf(vararg parts: Pair<Float, Color>) = Color(
    parts.sumOf { (it.first * it.second.red).toDouble() }.toFloat().coerceIn(0f, 1f),
    parts.sumOf { (it.first * it.second.green).toDouble() }.toFloat().coerceIn(0f, 1f),
    parts.sumOf { (it.first * it.second.blue).toDouble() }.toFloat().coerceIn(0f, 1f),
)

/** The dark theme gets the same sky, only dimmer. */
fun skyOf(light: Daylight, dark: Boolean): SkyLook {
    fun mix(dawn: Long, day: Long, dusk: Long, night: Long) = mixOf(light.dawn to Color(dawn), light.day to Color(day), light.dusk to Color(dusk), light.night to Color(night))
    val top = if (dark) mix(0xFF2A3F63, 0xFF1D4862, 0xFF2B2752, 0xFF070E1E) else mix(0xFFA9C6E6, 0xFF9FD3F2, 0xFF55568F, 0xFF0E1A36)
    val low = if (dark) mix(0xFF9C6B62, 0xFF437E92, 0xFFA5574A, 0xFF192E49) else mix(0xFFFFD9BC, 0xFFE4F6FA, 0xFFFFB88A, 0xFF2C4470)
    return SkyLook(top, low, if (top.luminance() > 0.18f) Color(0xFF020405) else Color.White, light)
}

fun DrawScope.stars(turn: Float, strength: Float = 1f, height: Float = size.height) {
    for (n in 0 until 34) {
        val at = Offset(size.width * ((n * 0.6180f) % 1f), height * ((n * 0.7549f) % 1f))
        drawCircle(Color.White, (0.8f + n % 3 * 0.4f).dp.toPx(), at, alpha = (0.22f + 0.16f * sin(turn * (1 + n % 3) + n)) * strength)
    }
}

/** The sky down to [line], where the water starts. */
fun DrawScope.sky(look: SkyLook, line: Float, turn: Float) {
    val light = look.light
    drawRect(Brush.verticalGradient(listOf(look.top, look.low), endY = line), size = Size(size.width, line + 24.dp.toPx()))
    if (light.night > 0f) stars(turn, light.night * 1.6f, line)
    val highest = 104.dp.toPx()
    fun place(part: Float) = Offset(size.width * (0.10f + 0.78f * part), line + 20.dp.toPx() - (line + 20.dp.toPx() - highest).coerceAtLeast(0f) * sin(PI.toFloat() * part))
    light.sun?.let { part ->
        val at = place(part)
        val color = lerp(Color(0xFFFFE08A), Color(0xFFFF9E66), (light.dawn * 0.6f + light.dusk).coerceIn(0f, 1f))
        for ((size, alpha) in listOf(74f to 0.16f, 50f to 0.24f)) drawCircle(color, size.dp.toPx(), at, alpha = alpha)
        drawCircle(color, 31.dp.toPx(), at)
    }
    light.moon?.let { part ->
        val at = place(part)
        drawCircle(Color(0xFFF3EFD9), 46.dp.toPx(), at, alpha = 0.10f)
        drawCircle(Color(0xFFF3EFD9), 24.dp.toPx(), at)
        for ((x, y, r) in listOf(Triple(-8f, -5f, 5f), Triple(7f, 6f, 6.5f), Triple(5f, -10f, 3f))) drawCircle(Color(0xFFDDD6BA), r.dp.toPx(), at + Offset(x.dp.toPx(), y.dp.toPx()))
    }
    val cloud = lerp(look.low, Color.White, 0.45f)
    for ((x, y, scale) in listOf(Triple(0.30f, 0.42f, 1f), Triple(0.84f, 0.60f, 1.25f), Triple(0.55f, 0.30f, 0.7f))) {
        val at = Offset(size.width * x + 16.dp.toPx() * scale * sin(turn + x * 9), line * y + 26.dp.toPx())
        for ((dx, dy, r) in CLOUD) drawOval(cloud, at + Offset((dx - r) * scale, (dy - r * 0.72f) * scale).let { Offset(it.x.dp.toPx(), it.y.dp.toPx()) },
            Size((2 * r * scale).dp.toPx(), (1.44f * r * scale).dp.toPx()), alpha = 0.5f + 0.25f * light.day)
    }
}

private val CLOUD = listOf(Triple(-30f, 3f, 15f), Triple(-9f, -5f, 21f), Triple(17f, -1f, 18f), Triple(37f, 5f, 12f))
