package tidewise.app

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import tidewise.core.Island
import kotlin.math.cos
import kotlin.math.sin

private val SAND = Color(0xFFEAD3A2)
private val SAND_DARK = Color(0xFFCDB07A)
private val GRASS = Color(0xFF86B36B)
private val LEAF = Color(0xFF4F8757)
private val LEAF_DARK = Color(0xFF35664A)
private val STONE = Color(0xFFA9B3B5)
private val STONE_DARK = Color(0xFF7F8C90)
private val WOOD = Color(0xFF8A6547)
private val WHITE = Color(0xFFFBF8F0)
private val RED = Color(0xFFCF5B4C)
private val GOLD = Color(0xFFF2C14E)
private val DARK = Color(0xFF2B3D42)

/** An island about 110 units wide. The shore is at y = 0. Not found yet: only its shape, in the colour of [fog]. */
fun DrawScope.island(island: Island, fog: Color?) {
    if (fog == null) return land(island)
    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(-70f, -90f, 70f, 24f), Paint().apply { colorFilter = ColorFilter.tint(fog); alpha = fog.alpha })
        land(island)
        canvas.restore()
    }
}

private fun DrawScope.land(island: Island) {
    ground()
    when (island) {
        Island.PEBBLE_COVE -> { stone(-20f, 0f, 34f, 26f); stone(12f, 1f, 44f, 36f, STONE_DARK); stone(34f, 3f, 24f, 16f); stone(-38f, 4f, 16f, 11f, STONE_DARK) }
        Island.GULL_ROCK -> {
            drawPath(path(-26f to 2f, -16f to -38f, -4f to -58f, 10f to -44f, 20f to -20f, 30f to 2f), STONE)
            drawPath(path(-4f to -58f, 10f to -44f, 20f to -20f, 30f to 2f, 6f to 2f), STONE_DARK)
            for (at in listOf(Offset(-34f, -58f), Offset(30f, -68f))) {
                for (side in listOf(-1f, 1f)) drawPath(Path().apply { moveTo(at.x, at.y); quadraticTo(at.x + 5f * side, at.y - 8f, at.x + 12f * side, at.y - 2f) }, STONE_DARK, style = Stroke(3f, cap = StrokeCap.Round))
            }
        }
        Island.CLOVER_ISLE -> {
            hill(0f, 76f, 38f, GRASS); hill(20f, 44f, 26f, LEAF)
            for ((x, y) in listOf(-22f to -14f, -8f to -27f, -2f to -9f, 16f to -16f, 28f to -8f)) {
                for (n in 0..3) drawCircle(WHITE, 2.4f, Offset(x + 2.6f * cos(n * 1.571f), y + 2.6f * sin(n * 1.571f)))
                drawCircle(GOLD, 1.8f, Offset(x, y))
            }
        }
        Island.LAMPLIGHT_POINT -> {
            hill(-8f, 70f, 16f, GRASS)
            drawCircle(GOLD, 17f, Offset(8f, -64f), alpha = 0.3f)
            drawPath(path(-2f to -56f, 18f to -56f, 23f to 0f, -7f to 0f), WHITE)
            for (n in 0..1) drawPath(path(-3.4f - 2.2f * n to -42f + 22f * n, 19.4f + 2f * n to -42f + 22f * n, 20.4f + 2f * n to -31f + 22f * n, -4.4f - 2.2f * n to -31f + 22f * n), RED)
            drawRect(GOLD, Offset(1f, -69f), Size(14f, 13f))
            drawRect(DARK, Offset(-4f, -58f), Size(24f, 3.4f))
            drawPath(path(-2f to -69f, 8f to -80f, 18f to -69f), RED)
        }
        Island.DRIFTWOOD_BAY -> { palm(6f, 0f, 1f); palm(-20f, 2f, 0.7f); drawLine(WOOD, Offset(20f, 4f), Offset(44f, 0f), 6f, StrokeCap.Round); drawLine(WOOD, Offset(34f, 1f), Offset(39f, -7f), 3f, StrokeCap.Round) }
        Island.SHELL_SANDS -> {
            val pink = Color(0xFFEFAE9B)
            drawPath(Path().apply { moveTo(0f, 4f); cubicTo(-44f, -8f, -34f, -50f, 0f, -52f); cubicTo(34f, -50f, 44f, -8f, 0f, 4f) }, pink)
            for (n in -2..2) drawLine(WHITE, Offset(2f * n, 0f), Offset(13.5f * n, -46f + 4.4f * n * n), 2.6f, StrokeCap.Round)
            drawRoundRect(pink, Offset(-11f, -3f), Size(22f, 9f), CornerRadius(4f))
            star(Offset(-40f, 2f), 7f, RED)
        }
        Island.STRIPE_HARBOUR -> for ((n, x) in listOf(-38f, -12f, 14f).withIndex()) {
            val high = 24f + 5f * (n % 2)
            drawRect(WHITE, Offset(x, -high), Size(22f, high + 2f))
            for (k in 0..2) drawRect(listOf(RED, Color(0xFF4F88A8), LEAF)[n], Offset(x + 1.5f + 7.4f * k, -high), Size(4f, high + 2f))
            drawPath(path(x - 3f to -high, x + 11f to -high - 15f, x + 25f to -high), DARK)
        }
        Island.PINE_HOLM -> { hill(0f, 84f, 12f, WHITE); pine(-24f, 0f, 0.8f); pine(24f, 1f, 0.75f); pine(1f, 2f, 1.15f) }
        Island.SINGING_ARCH -> drawPath(Path().apply {
            moveTo(-42f, 3f); cubicTo(-42f, -40f, -20f, -62f, 6f, -58f); cubicTo(34f, -56f, 44f, -28f, 42f, 3f); lineTo(20f, 3f)
            cubicTo(20f, -20f, 14f, -34f, 0f, -34f); cubicTo(-12f, -34f, -18f, -18f, -18f, 3f); close()
        }, STONE).also { drawLine(STONE_DARK, Offset(-30f, -24f), Offset(-22f, -30f), 3f, StrokeCap.Round); drawLine(STONE_DARK, Offset(26f, -36f), Offset(33f, -26f), 3f, StrokeCap.Round) }
        Island.FIREFLY_KEY -> {
            hill(-16f, 48f, 32f, LEAF_DARK); hill(18f, 52f, 42f, LEAF); hill(2f, 40f, 24f, LEAF_DARK)
            for ((x, y) in listOf(-30f to -34f, -14f to -46f, 4f to -30f, 12f to -58f, 34f to -44f, 24f to -20f, -10f to -14f)) { drawCircle(GOLD, 5.5f, Offset(x, y), alpha = 0.35f); drawCircle(GOLD, 2.4f, Offset(x, y)) }
        }
        Island.CAPTAINS_REST -> {
            hill(4f, 80f, 18f, GRASS); palm(-30f, 0f, 0.75f)
            drawRect(WOOD, Offset(-8f, -30f), Size(38f, 26f)); drawRect(GOLD, Offset(14f, -22f), Size(9f, 9f)); drawRect(DARK, Offset(-1f, -20f), Size(10f, 16f))
            drawPath(path(-14f to -29f, 11f to -50f, 36f to -29f), RED)
            drawLine(DARK, Offset(30f, -34f), Offset(30f, -66f), 2f, StrokeCap.Round); drawPath(path(30f to -66f, 48f to -60f, 30f to -53f), Color(0xFF4F88A8))
        }
        Island.STAR_ATOLL -> {
            palm(-30f, 1f, 0.8f); rotate(4f, Offset(32f, 0f)) { palm(32f, 1f, 0.65f) }
            drawCircle(GOLD, 25f, Offset(2f, -40f), alpha = 0.25f); star(Offset(2f, -40f), 19f, GOLD)
        }
    }
}

private fun DrawScope.ground() {
    drawOval(SAND_DARK, Offset(-56f, -7f), Size(112f, 25f))
    drawOval(SAND, Offset(-54f, -9f), Size(108f, 22f))
}

private fun DrawScope.stone(x: Float, base: Float, width: Float, height: Float, color: Color = STONE) =
    drawPath(Path().apply { moveTo(x - width / 2, base); cubicTo(x - width / 2, base - height * 1.2f, x + width / 2, base - height * 1.35f, x + width / 2, base); quadraticTo(x, base + 4f, x - width / 2, base) }, color)

private fun DrawScope.hill(x: Float, width: Float, height: Float, color: Color) =
    drawPath(Path().apply { moveTo(x - width / 2, 3f); cubicTo(x - width * 0.4f, -height * 1.3f, x + width * 0.4f, -height * 1.3f, x + width / 2, 3f); quadraticTo(x, 7f, x - width / 2, 3f) }, color)

private fun DrawScope.palm(x: Float, y: Float, size: Float) {
    val top = Offset(x + 9f * size, y - 50f * size)
    drawPath(Path().apply { moveTo(x, y + 2f); quadraticTo(x - 2f * size, y - 26f * size, top.x, top.y) }, WOOD, style = Stroke(5f * size, cap = StrokeCap.Round))
    for ((n, tip) in listOf(Offset(-27f, 6f), Offset(-19f, -13f), Offset(5f, -19f), Offset(25f, -9f), Offset(27f, 9f)).withIndex()) {
        val end = top + tip * size
        drawPath(Path().apply {
            moveTo(top.x, top.y); quadraticTo(top.x + tip.x * size * 0.5f, top.y + (tip.y - 15f) * size, end.x, end.y)
            quadraticTo(top.x + tip.x * size * 0.5f, top.y + (tip.y - 3f) * size, top.x, top.y)
        }, if (n % 2 == 0) LEAF else LEAF_DARK)
    }
}

private fun DrawScope.pine(x: Float, y: Float, size: Float) {
    drawRect(WOOD, Offset(x - 2.5f * size, y - 8f * size), Size(5f * size, 10f * size))
    for (n in 0..2) {
        val low = y - (6f + 15f * n) * size
        val half = (19f - 4f * n) * size
        drawPath(path(x - half to low, x + half to low, x to low - 24f * size), LEAF_DARK)
        drawPath(path(x - half * 0.42f to low - 14f * size, x + half * 0.42f to low - 14f * size, x to low - 24f * size), WHITE)
    }
}
