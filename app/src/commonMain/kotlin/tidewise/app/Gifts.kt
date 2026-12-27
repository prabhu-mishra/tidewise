package tidewise.app

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import tidewise.core.Gift
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What the otter wears and what is on the boat. */
val LocalGifts = staticCompositionLocalOf { emptySet<Gift>() }

private val RED = Color(0xFFCF5B4C)
private val RED_DARK = Color(0xFFA5443A)
private val GOLD = Color(0xFFF2C14E)
private val STRAW = Color(0xFFE6C679)
private val STRAW_DARK = Color(0xFFC29C4C)
private val NAVY = Color(0xFF2F4A6D)
private val WOOL = Color(0xFF5C86B8)
private val WHITE = Color(0xFFFDFBF5)
private val LINE = Color(0xFF2B3D42)

/** All of these use the units of the boat, like the otter itself. */
internal fun DrawScope.sailGift(sail: Path, gifts: Set<Gift>) = when {
    Gift.STRIPES in gifts -> clipPath(sail) { for (n in 0..3) drawRect(RED.copy(alpha = 0.85f), Offset(-20f, -78f + 17f * n), Size(80f, 8f)) }
    Gift.STARS in gifts -> clipPath(sail) {
        drawRect(NAVY, Offset(-20f, -90f), Size(80f, 75f))
        for ((x, y, r) in listOf(Triple(18f, -66f, 4.5f), Triple(9f, -46f, 3f), Triple(28f, -48f, 3.6f), Triple(18f, -32f, 4f), Triple(36f, -30f, 3f), Triple(2f, -28f, 2.6f))) star(Offset(x, y), r, GOLD)
    }
    else -> Unit
}

internal fun DrawScope.star(at: Offset, radius: Float, color: Color) = drawPath(Path().apply {
    for (n in 0 until 10) {
        val angle = (-PI / 2 + n * PI / 5).toFloat()
        val r = if (n % 2 == 0) radius else radius * 0.45f
        val x = at.x + cos(angle) * r
        val y = at.y + sin(angle) * r
        if (n == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}, color)

internal fun DrawScope.flag() {
    drawLine(LINE, Offset(17f, -87f), Offset(17f, -103f), 1.8f, StrokeCap.Round)
    val cloth = Path().apply { moveTo(17f, -103f); quadraticTo(25f, -107f, 35f, -99f); quadraticTo(26f, -98f, 17f, -92f); close() }
    drawPath(cloth, RED)
    drawPath(cloth, LINE, style = Stroke(1.2f, join = StrokeJoin.Round))
}

internal fun DrawScope.lantern() {
    drawLine(LINE, Offset(52f, -26f), Offset(52f, -45f), 1.8f, StrokeCap.Round)
    drawLine(LINE, Offset(52f, -45f), Offset(60f, -45f), 1.8f, StrokeCap.Round)
    drawCircle(GOLD, 11f, Offset(60f, -36f), alpha = 0.28f)
    drawRoundRect(GOLD, Offset(56f, -41f), Size(8f, 10f), CornerRadius(2.5f))
    drawRoundRect(LINE, Offset(56f, -41f), Size(8f, 10f), CornerRadius(2.5f), style = Stroke(1.3f))
    drawLine(LINE, Offset(60f, -45f), Offset(60f, -41f), 1.2f)
}

internal fun DrawScope.lights() {
    val string = Path().apply { moveTo(-54f, -23f); quadraticTo(-40f, 0f, -26f, -13f); quadraticTo(-12f, 4f, 0f, -13f); quadraticTo(12f, 4f, 26f, -13f); quadraticTo(40f, 0f, 54f, -23f) }
    drawPath(string, LINE, style = Stroke(1.1f))
    for ((n, at) in listOf(Offset(-46f, -13f), Offset(-35f, -8f), Offset(-18f, -7f), Offset(-7f, -7f), Offset(7f, -7f), Offset(18f, -7f), Offset(35f, -8f), Offset(46f, -13f)).withIndex()) {
        val color = listOf(GOLD, RED, Color(0xFF63B8A9))[n % 3]
        drawCircle(color, 4.6f, at + Offset(0f, 2f), alpha = 0.3f)
        drawCircle(color, 2.5f, at + Offset(0f, 2f))
    }
}

internal fun DrawScope.neckGift(gifts: Set<Gift>) = when {
    Gift.SCARF in gifts -> {
        rotate(10f, Offset(8f, -33f)) { drawRoundRect(RED_DARK, Offset(5f, -34f), Size(7f, 19f), CornerRadius(2f)) }
        drawRoundRect(RED, Offset(-15f, -39f), Size(30f, 8f), CornerRadius(4f))
        for (n in 0..2) drawLine(WHITE.copy(alpha = 0.7f), Offset(-8f + 7f * n, -38f), Offset(-9f + 7f * n, -32f), 1.4f)
    }
    Gift.SHELLS in gifts -> for (n in -2..2) {
        val at = Offset(5.2f * n, -29.5f - 0.9f * n * n)
        drawCircle(if (n % 2 == 0) WHITE else Color(0xFFF0B9A6), 3f, at)
        drawCircle(LINE.copy(alpha = 0.5f), 3f, at, style = Stroke(0.7f))
    }
    Gift.BOW_TIE in gifts -> {
        for (side in listOf(-1f, 1f)) drawPath(path(0f to -33f, 11f * side to -38f, 11f * side to -28f), NAVY)
        drawCircle(WOOL, 2.8f, Offset(0f, -33f))
    }
    else -> Unit
}

internal fun DrawScope.headGift(gifts: Set<Gift>) = when {
    Gift.FLOWER in gifts -> {
        for (n in 0..4) { val a = (n * 2 * PI / 5).toFloat(); drawCircle(Color(0xFFF08FA8), 3.4f, Offset(14f + 4f * cos(a), -68f + 4f * sin(a))) }
        drawCircle(GOLD, 2.6f, Offset(14f, -68f))
    }
    Gift.STRAW_HAT in gifts -> {
        drawPath(Path().apply { moveTo(-13f, -66f); cubicTo(-13f, -84f, 13f, -84f, 13f, -66f); close() }, STRAW)
        drawPath(path(-13f to -70f, 13f to -70f, 13.2f to -66f, -13.2f to -66f), RED)
        drawOval(STRAW, Offset(-26f, -69f), Size(52f, 8f))
        drawOval(STRAW_DARK, Offset(-26f, -69f), Size(52f, 8f), style = Stroke(1.1f))
    }
    Gift.WOOL_HAT in gifts -> {
        drawPath(Path().apply { moveTo(-18f, -63f); cubicTo(-17f, -85f, 17f, -85f, 18f, -63f); close() }, WOOL)
        for (n in -1..1) drawLine(WHITE.copy(alpha = 0.45f), Offset(8f * n, -66f), Offset(5f * n, -77f), 1.6f, StrokeCap.Round)
        drawRoundRect(WHITE, Offset(-20f, -67f), Size(40f, 6.5f), CornerRadius(3.2f))
        drawCircle(WHITE, 4.6f, Offset(0f, -81f))
    }
    Gift.CAPTAIN in gifts -> {
        drawPath(Path().apply { moveTo(-15f, -67f); lineTo(-20f, -76f); cubicTo(-12f, -84f, 12f, -84f, 20f, -76f); lineTo(15f, -67f); close() }, WHITE)
        drawPath(Path().apply { moveTo(-15f, -67f); lineTo(-20f, -76f); cubicTo(-12f, -84f, 12f, -84f, 20f, -76f); lineTo(15f, -67f); close() }, LINE, style = Stroke(1f, join = StrokeJoin.Round))
        drawRect(NAVY, Offset(-15.5f, -69.5f), Size(31f, 4.5f))
        drawPath(Path().apply { moveTo(-15f, -65.5f); quadraticTo(0f, -58f, 15f, -65.5f); close() }, NAVY)
        star(Offset(0f, -74f), 3.6f, GOLD)
    }
    else -> Unit
}
