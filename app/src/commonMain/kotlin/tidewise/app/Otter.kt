package tidewise.app

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import tidewise.core.Gift

enum class Pose { SAIL, WAVE, CHEER, DRINK, STRETCH, WORK, SLEEP }

/** Something the otter does once. [number] goes up each time. */
data class Gesture(val pose: Pose = Pose.SAIL, val number: Int = 0)

private val FUR = Color(0xFF805A43)
private val FUR_DARK = Color(0xFF65452F)
private val FACE = Color(0xFFE8D3B9)
private val NOSE = Color(0xFF33221B)
private val BLUSH = Color(0xFFDE9A86)
private val PAPER = Color(0xFFFAF7F0)
private val PAPER_SHADE = Color(0xFFD5DEDC)
private val INK = Color(0xFF2B3D42)
internal val WATER = Color(0xFF6CC5E0)
private val KELP = Color(0xFF5E8B4A)
private val KELP_DARK = Color(0xFF41683A)
private val KELP_LIGHT = Color(0xFF8FBF6B)

/** The otter sits left of the middle, so the sail behind it can be seen. */
private const val SEAT = -15f

/** Where the parts of the otter are, in units of the boat. Two of them can be mixed to move from one pose to the next. [breath] is how much air is in the tummy, from 0 to 1. */
data class Stance(val left: Offset, val right: Offset, val rise: Float = 0f, val lean: Float = 0f, val eyes: Float = 1f, val breath: Float = 0f) {
    fun to(other: Stance, part: Float) = Stance(
        lerp(left, other.left, part), lerp(right, other.right, part),
        rise + (other.rise - rise) * part, lean + (other.lean - lean) * part, eyes + (other.eyes - eyes) * part, breath + (other.breath - breath) * part,
    )
}

/** [turn] goes round without end, from 0 to 2 pi. */
fun stanceOf(pose: Pose, turn: Float): Stance {
    val beat = sin(turn * 12)
    return when (pose) {
        Pose.SAIL, Pose.SLEEP -> Stance(Offset(-17f, -27f), Offset(17f, -27f), rise = 0.5f * sin(turn * 2))
        Pose.WAVE -> Stance(Offset(-17f, -27f), Offset(33f + 5f * beat, -61f + abs(beat)), lean = 3f)
        Pose.CHEER -> Stance(Offset(-26f, -66f + 3f * beat), Offset(26f, -66f - 3f * beat), rise = 5f + 2f * abs(beat), eyes = -1f)
        Pose.DRINK -> Stance(Offset(-7f, -40f), Offset(7f, -40f), rise = 1f, lean = -4f, eyes = 0f)
        Pose.STRETCH -> Stance(Offset(-13f, -80f), Offset(13f, -80f), rise = 9f, lean = 5f * sin(turn * 2), eyes = 0f)
        Pose.WORK -> Stance(Offset(-13f, -27f), Offset(8f + 4f * sin(turn * 9), -29f + sin(turn * 18)), eyes = 0.75f)
    }
}

/** The boat with the otter in it. The water line is at y = 0. One unit is [unit] pixels, and the hull is about 116 units wide. */
fun DrawScope.crew(pose: Pose, stance: Stance, unit: Float, blink: Boolean = false, gifts: Set<Gift> = emptySet()) = scale(unit, Offset.Zero) {
    val outline = Stroke(1.6f, join = StrokeJoin.Round)
    val sail = path(17f to -88f, 50f to -20f, -16f to -20f)
    drawPath(sail, PAPER)
    drawPath(path(17f to -88f, 50f to -20f, 17f to -20f), PAPER_SHADE)
    sailGift(sail, gifts)
    drawPath(sail, INK, style = outline)
    if (Gift.FLAG in gifts) flag()

    translate(SEAT) { otter(pose, if (blink && stance.eyes > 0f) stance.copy(eyes = 0f) else stance, gifts) }

    val hull = path(-58f to -28f, -28f to -19f, 28f to -19f, 58f to -28f, 33f to 14f, -33f to 14f)
    drawPath(hull, PAPER)
    drawPath(path(0f to -19f, 28f to -19f, 58f to -28f, 33f to 14f, 0f to 14f), PAPER_SHADE)
    drawPath(hull, INK, style = outline)
    if (Gift.LANTERN in gifts) lantern()
    if (Gift.LIGHTS in gifts) lights()

    // Paws that rest on the edge, or hold something, are in front of the hull.
    translate(SEAT) {
        if (pose == Pose.WORK) notebook()
        if (pose == Pose.DRINK) glass(stance)
        for ((paw, side) in listOf(stance.left to -1f, stance.right to 1f)) if (paw.y > -45f) paw(paw, side)
    }
}

private fun DrawScope.otter(pose: Pose, stance: Stance, gifts: Set<Gift>) = translate(0f, -stance.rise) {
    rotate(stance.lean, Offset(0f, -10f)) {
        // Body, with a lighter chest
        val air = 6f * stance.breath
        drawRoundRect(FUR, Offset(-17f - air, -40f), Size(34f + 2 * air, 52f), CornerRadius(17f, 17f))
        drawOval(FACE, Offset(-10f - air, -35f), Size(20f + 2 * air, 34f))
        for ((paw, side) in listOf(stance.left to -1f, stance.right to 1f)) {
            val hand = paw + Offset(0f, stance.rise)
            drawLine(FUR_DARK, Offset(14f * side, -30f), hand, 8.5f, StrokeCap.Round)
            if (paw.y <= -45f) paw(hand, side)
        }
        neckGift(gifts)
        head(stance.eyes, glasses = pose == Pose.WORK)
        headGift(gifts)
    }
}

/** [eyes]: 1 is open, 0 is closed, below 0 is a laugh. */
private fun DrawScope.head(eyes: Float, glasses: Boolean) {
    for (side in listOf(-1f, 1f)) {
        drawCircle(FUR_DARK, 5f, Offset(18f * side, -60f))
        drawCircle(BLUSH, 2.4f, Offset(18f * side, -60f))
    }
    drawOval(FUR, Offset(-22f, -70f), Size(44f, 34f))
    drawPath(Path().apply {
        moveTo(0f, -59f)
        cubicTo(5f, -67f, 19f, -65f, 19f, -52f)
        cubicTo(19f, -42f, 10f, -37.5f, 0f, -37.5f)
        cubicTo(-10f, -37.5f, -19f, -42f, -19f, -52f)
        cubicTo(-19f, -65f, -5f, -67f, 0f, -59f)
    }, FACE)
    for (side in listOf(-1f, 1f)) {
        val eye = Offset(9.5f * side, -54.5f)
        drawCircle(BLUSH.copy(alpha = 0.55f), 3.2f, Offset(14f * side, -47.5f))
        if (eyes > 0.1f) {
            drawOval(NOSE, Offset(eye.x - 2.5f, eye.y - 3f * eyes), Size(5f, 6f * eyes))
            drawCircle(Color.White, 0.95f, eye + Offset(0.9f, -1.2f * eyes))
        } else drawArc(
            NOSE, if (eyes < -0.1f) 180f else 0f, 180f, false,
            Offset(eye.x - 3f, eye.y - if (eyes < -0.1f) 1.2f else 2f), Size(6f, 4f), style = Stroke(1.6f, cap = StrokeCap.Round),
        )
        if (glasses) drawCircle(INK, 6f, eye, style = Stroke(1.4f))
        for (n in 0..1) drawLine(FUR_DARK, Offset(8f * side, -45f + 2.4f * n), Offset(21f * side, -46.5f + 5f * n), 0.7f, StrokeCap.Round)
    }
    if (glasses) drawLine(INK, Offset(-3.6f, -55f), Offset(3.6f, -55f), 1.4f)
    drawPath(Path().apply {
        moveTo(-4f, -51f); quadraticTo(0f, -53.5f, 4f, -51f); quadraticTo(3f, -47f, 0f, -46.3f); quadraticTo(-3f, -47f, -4f, -51f)
    }, NOSE)
    val mouth = Stroke(1.3f, cap = StrokeCap.Round)
    if (eyes < -0.1f) drawPath(Path().apply { moveTo(-4f, -44.5f); quadraticTo(0f, -45f, 4f, -44.5f); quadraticTo(3f, -39f, 0f, -39f); quadraticTo(-3f, -39f, -4f, -44.5f) }, NOSE)
    else {
        drawArc(NOSE, 10f, 160f, false, Offset(-5f, -47f), Size(5f, 4f), style = mouth)
        drawArc(NOSE, 10f, 160f, false, Offset(0f, -47f), Size(5f, 4f), style = mouth)
    }
}

private fun DrawScope.paw(at: Offset, side: Float) {
    drawOval(FUR_DARK, at - Offset(5.5f, 5f), Size(11f, 10f))
    for (n in -1..1) drawCircle(FUR, 1.2f, at + Offset(3f * n - 0.4f * side, 2.4f))
}

private fun DrawScope.glass(stance: Stance) {
    val top = (stance.left + stance.right) / 2f + Offset(0f, -9f)
    val cup = path(top.x - 6.5f to top.y, top.x + 6.5f to top.y, top.x + 5f to top.y + 15f, top.x - 5f to top.y + 15f)
    drawPath(cup, Color.White.copy(alpha = 0.75f))
    drawPath(path(top.x - 6f to top.y + 4f, top.x + 6f to top.y + 4f, top.x + 5f to top.y + 15f, top.x - 5f to top.y + 15f), WATER)
    drawPath(cup, INK, style = Stroke(1.2f, join = StrokeJoin.Round))
}

private fun DrawScope.notebook() {
    val page = path(-21f to -20f, 0f to -23f, 21f to -20f, 23f to -9f, 0f to -12f, -23f to -9f)
    drawPath(page, Color.White)
    for (n in 0..1) for (side in listOf(-1f, 1f)) drawLine(PAPER_SHADE, Offset(5f * side, -18.6f + 3.4f * n), Offset(17f * side, -17f + 3.4f * n), 1f)
    drawLine(INK, Offset(0f, -23f), Offset(0f, -12f), 1.2f)
    drawPath(page, INK, style = Stroke(1.4f, join = StrokeJoin.Round))
}

/**
 * Asleep on its back, held in place by kelp. The water line is at y = 0.
 * With a [blanket] the kelp covers it from the feet up to there: about 33 is the feet, 12 the tummy and -25 the chin.
 */
fun DrawScope.sleepingOtter(unit: Float, turn: Float, blanket: Float? = null) = scale(unit, Offset.Zero) {
    val breath = 1.2f * sin(turn * 2)
    // Tail and feet
    drawPath(Path().apply { moveTo(52f, -2f); cubicTo(72f, -8f, 84f, -4f, 92f, -10f); cubicTo(90f, 4f, 70f, 8f, 50f, 8f); close() }, FUR_DARK)
    for (n in 0..1) rotate(-18f + 10f * n, Offset(54f, -4f)) { drawOval(FUR_DARK, Offset(48f + 7f * n, -21f), Size(11f, 20f)) }
    // Body and belly
    drawPath(Path().apply {
        moveTo(-34f, 6f); cubicTo(-30f, -20f - breath, 38f, -22f - breath, 60f, -2f); cubicTo(50f, 16f, -20f, 18f, -34f, 6f); close()
    }, FUR)
    drawPath(Path().apply {
        moveTo(-22f, -7f); cubicTo(-10f, -17f - breath, 30f, -18f - breath, 46f, -6f); cubicTo(30f, -1f, -8f, -1f, -22f, -7f); close()
    }, FACE)
    if (blanket != null) kelpBlanket(blanket, breath)
    // Head, lying back
    translate(-42f, 40f) { rotate(-14f, Offset(0f, -52f)) { head(eyes = 0f, glasses = false) } }
    // Paws on the chest
    for (x in listOf(-9f, 3f)) drawOval(FUR_DARK, Offset(x - 6f, -17f - breath), Size(12f, 9f))
    if (blanket != null) return@scale
    // Kelp, over the belly and trailing off on the water
    for ((n, x) in listOf(4f, 22f).withIndex()) {
        val colour = if (n == 0) KELP else KELP_DARK
        val sway = 1.5f * sin(turn + n)
        drawPath(Path().apply {
            moveTo(x, -19f - breath); cubicTo(x + 10f, -14f, x + 4f, -4f, x + 14f, 6f); cubicTo(x + 26f, 14f, x + 44f, 4f + sway, x + 66f, 9f + sway)
        }, colour, style = Stroke(4f, cap = StrokeCap.Round))
        for ((at, angle) in listOf(Offset(x + 7f, -11f) to -40f, Offset(x + 8f, -3f) to 30f, Offset(x + 30f, 9f) to -35f, Offset(x + 46f, 7f + sway) to 25f, Offset(x + 60f, 8f + sway) to -25f)) {
            rotate(angle, at) { drawOval(colour, at - Offset(1f, 2.6f), Size(13f, 5.2f)) }
        }
    }
}

/** Leaves side by side, from the feet up to [edge]. What is not used lies in a roll at the edge. */
private fun DrawScope.kelpBlanket(edge: Float, breath: Float) {
    val cover = Path().apply {
        moveTo(-38f, 8f); cubicTo(-32f, -24f - breath, 40f, -26f - breath, 64f, -4f); cubicTo(54f, 20f, -20f, 22f, -38f, 8f); close()
    }
    clipPath(cover) { clipRect(left = edge, top = -40f, right = 80f, bottom = 40f) {
        drawRect(KELP, Offset(-40f, -40f), Size(120f, 80f))
        for (n in 0..11) {
            val x = -36f + 9f * n
            drawPath(Path().apply { moveTo(x, -30f); cubicTo(x + 7f, -16f, x - 3f, -4f, x + 5f, 22f) }, KELP_DARK, style = Stroke(2.6f, cap = StrokeCap.Round))
        }
    } }
    clipPath(cover) { drawPath(Path().apply { moveTo(edge, -30f); cubicTo(edge + 3f, -14f, edge - 3f, -2f, edge + 2f, 24f) }, KELP_LIGHT, style = Stroke(5.5f, cap = StrokeCap.Round)) }
}

internal fun path(vararg points: Pair<Float, Float>) = Path().apply {
    points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) }
    close()
}
