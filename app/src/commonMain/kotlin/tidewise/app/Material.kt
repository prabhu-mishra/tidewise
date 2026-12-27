package tidewise.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import tidewise.core.Corners
import tidewise.core.Design
import kotlin.math.sin

val LocalDesign = staticCompositionLocalOf { Design.GLASS }

/** The corners of everything. [control] is for all that can be pressed or typed in. */
@Immutable
data class Rounding(val small: Dp, val control: Dp, val card: Dp, val panel: Dp) {
    fun shapes(): Shapes {
        fun round(size: Dp) = RoundedCornerShape(size)
        // Material takes extraSmall for its own fields, so they fit in too.
        return Shapes(extraSmall = round(control), small = round(small), medium = round(card), large = round(panel), extraLarge = round(panel))
    }
}

val Shapes.control: Shape get() = extraSmall

val LocalRounding = staticCompositionLocalOf { roundingOf(Design.GLASS, Corners.MATCH) }

/** More than half of any button, so its ends become round. */
private val HALF = 60.dp

fun roundingOf(design: Design, corners: Corners): Rounding = when (corners) {
    Corners.SLIGHT -> Rounding(6.dp, 8.dp, 8.dp, 12.dp)
    Corners.ROUND -> Rounding(10.dp, 16.dp, 16.dp, 26.dp)
    Corners.FULL -> Rounding(14.dp, HALF, 24.dp, 32.dp)
    Corners.MATCH -> when (design) {
        Design.GLASS -> Rounding(12.dp, HALF, 22.dp, 28.dp)
        Design.CLAY -> Rounding(12.dp, 18.dp, 22.dp, 30.dp)
        Design.PAPER -> roundingOf(design, Corners.ROUND)
    }
}

/** What the glass reflects. Places are measured from the corner of the window. */
@Stable
class Light {
    var pointer by mutableStateOf(Offset.Unspecified)
    var room by mutableStateOf(Size.Zero)
    /** Small, and stretched over the window. */
    var beams by mutableStateOf<Brush?>(null)
    fun sway(drift: Float): Float = room.width * 0.01f * sin(drift)
}

val LocalLight = staticCompositionLocalOf { Light() }

/** How far the water has moved. It stands still where there is no living water. */
val LocalDrift = staticCompositionLocalOf<FloatState> { mutableFloatStateOf(0f) }

/** The water a card on Today lies in. */
@Immutable
data class Depth(val index: Int, val color: Color) { val light: Float get() = lightAt(index) }

/** Less light gets to the deeper layers. */
fun lightAt(layer: Int): Float = (1f - layer / (LAYERS - 0.5f)).coerceAtLeast(0f)

val LocalDepth = staticCompositionLocalOf<Depth?> { null }

enum class Part {
    PANEL, CARD, CONTROL, STRONG,
    /** To type in. */
    FIELD,
    /** What a highlight slides in. */
    TRACK,
}

/** Gives a surface the look of the chosen design. Panels and cards are never see-through, because things glide over each other. */
@Composable
fun Modifier.material(part: Part, shape: Shape = MaterialTheme.shapes.shapeOf(part), color: Color = colorOf(part)): Modifier {
    val colors = MaterialTheme.colorScheme
    val sea = LocalSea.current
    val behind = if (LocalWet.current && LocalDepth.current == null) LocalLooks.current.depths.first() else colors.surfaceContainer
    val solid = if (part == Part.STRONG) color else color.compositeOver(behind)
    return when (LocalDesign.current) {
        Design.GLASS -> glassy(part, shape, color)
        Design.CLAY -> clay(part, shape, solid)
        Design.PAPER -> background(if (part == Part.CARD) solid else color, shape).then(when (part) {
            Part.PANEL -> Modifier.border(1.dp, if (LocalWet.current) sea.edge else colors.outlineVariant, shape)
            Part.CONTROL, Part.TRACK -> Modifier.border(1.dp, colors.outlineVariant, shape)
            Part.FIELD -> Modifier.border(1.dp, colors.outline, shape)
            Part.CARD, Part.STRONG -> Modifier
        })
    }
}

private fun Shapes.shapeOf(part: Part): Shape = when (part) { Part.PANEL -> large; Part.CARD -> medium; else -> control }

@Composable
private fun colorOf(part: Part): Color = when {
    part == Part.STRONG -> MaterialTheme.colorScheme.primary
    part == Part.PANEL && !LocalWet.current -> if (LocalDesign.current == Design.GLASS) LocalSea.current.tint else MaterialTheme.colorScheme.surfaceContainer
    else -> LocalSea.current.card
}

/** How much white lies on the upper edge of glass, and where the pointer is. */
const val SHEEN = 0.08f
const val GLOW = 0.04f

@Composable
private fun Modifier.glassy(part: Part, shape: Shape, color: Color): Modifier {
    val solid = part == Part.PANEL || part == Part.CARD
    val depth = LocalDepth.current.takeIf { solid }
    val wet = LocalWet.current
    val frost = LocalFrost.current.takeIf { solid && !wet }
    val base = MaterialTheme.colorScheme.surfaceContainer.takeIf { solid && !wet && frost == null }
    val sea = LocalSea.current
    val outline = MaterialTheme.colorScheme.outline
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant
    val light = LocalLight.current
    val drift = LocalDrift.current
    var at by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(Size.Zero) }
    // Only surfaces close to the pointer are drawn again when it moves.
    val glint by remember(light) {
        derivedStateOf {
            val near = light.pointer - at
            if (light.pointer.isSpecified && near.x > -REACH && near.y > -REACH && near.x < size.width + REACH && near.y < size.height + REACH) near else Offset.Unspecified
        }
    }
    val bright = color.compositeOver(sea.sky).luminance() > 0.5f && !(wet && depth == null)
    return onGloballyPositioned { at = it.positionInRoot(); size = it.size.toSize() }.drawWithCache {
        val area = this.size
        val round = (shape.createOutline(area, layoutDirection, this) as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
        val corner = CornerRadius(round)
        val sheen = Brush.verticalGradient(listOf(Color.White.copy(alpha = if (bright) 0.32f else SHEEN), Color.Transparent), endY = minOf(56.dp.toPx(), area.height * 0.6f))
        val rim = when {
            part == Part.FIELD -> SolidColor(outline)
            bright -> Brush.verticalGradient(listOf(Color.White, outlineVariant))
            else -> Brush.verticalGradient(0f to Color.White.copy(alpha = 0.46f), 0.55f to Color.White.copy(alpha = 0.12f), 1f to Color.White.copy(alpha = 0.26f))
        }
        val line = 1.2.dp.toPx()
        // Every part is drawn in the round shape itself. Cutting it out of something bigger would be much slower.
        fun DrawScope.fill(brush: Brush) = drawRoundRect(brush, cornerRadius = corner)
        fun DrawScope.fill(color: Color) = drawRoundRect(color, cornerRadius = corner)
        fun DrawScope.edge(brush: Brush, width: Float) = drawRoundRect(brush, Offset(width / 2, width / 2), Size(area.width - width, area.height - width), CornerRadius((round - width / 2).coerceAtLeast(0f)), style = Stroke(width))
        /** The part of a small [picture] of the whole window that lies behind. */
        fun DrawScope.through(picture: Brush, smaller: Float, alpha: Float = 1f, shift: Float = 0f) = translate(shift - at.x, -at.y) {
            scale(smaller, Offset.Zero) { drawRoundRect(picture, Offset(at.x - shift, at.y) / smaller, area / smaller, CornerRadius(round / smaller), alpha = alpha) }
        }
        onDrawBehind {
            // Far down in a long list nothing is seen.
            if (at.y > light.room.height || at.y + area.height < 0f) return@onDrawBehind
            if (base != null) fill(base)
            if (depth != null) {
                fill(depth.color)
                // The light bends a little in the glass.
                if (depth.light > 0f) light.beams?.let { through(it, BEAMS_SMALLER, depth.light, light.sway(drift.floatValue) - 7.dp.toPx()) }
            }
            if (frost != null) { frost.picture.value?.let { through(it, FROST_SMALLER) } ?: fill(sea.sky); if (part == Part.CARD) fill(sea.tint) }
            fill(color)
            if (part != Part.FIELD) fill(sheen)
            edge(rim, line)
            val near = glint
            if (near.isSpecified) {
                fill(Brush.radialGradient(listOf(Color.White.copy(alpha = GLOW), Color.Transparent), near, REACH))
                edge(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.95f), Color.Transparent), near, REACH), line * 1.3f)
            }
        }
    }
}

/** How far from the pointer glass still glints, in pixels. */
private const val REACH = 170f

/** Beams of light in a window of this size. Drawn once and small, which also makes them soft. */
fun beams(room: Size, density: Density): Brush? {
    if (room.width < 1f || room.height < 1f) return null
    val small = Size(room.width / BEAMS_SMALLER + 1, room.height / BEAMS_SMALLER + 1)
    val picture = ImageBitmap(small.width.toInt(), small.height.toInt())
    val low = small.height * 0.95f
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(picture), small) {
        for (n in 0 until 5) {
            val x = small.width * (0.02f + 0.215f * n)
            val wide = small.width * (0.045f + 0.02f * (n % 3))
            val lean = small.width * (0.10f + 0.015f * n)
            // Three of them on top of each other, so the edge is not hard.
            for (part in listOf(1.2f, 0.9f, 0.6f)) {
                val beam = Path().apply {
                    moveTo(x - wide * 0.3f * part, 0f); lineTo(x + wide * 0.3f * part, 0f)
                    lineTo(x + lean + wide * 1.5f * part, low); lineTo(x + lean - wide * 1.5f * part, low)
                    close()
                }
                drawPath(beam, Brush.verticalGradient(listOf(Color.White.copy(alpha = RAY / 3), Color.Transparent), 0f, low))
            }
        }
    }
    return stretched(picture)
}

/** For drawing a small picture of the window bigger again. */
fun stretched(picture: ImageBitmap): Brush = object : ShaderBrush() {
    private val shader = ImageShader(picture)
    override fun createShader(size: Size): Shader = shader
}

private const val BEAMS_SMALLER = 6f

/** The blurred scene is kept this many times smaller, which makes the glass cheap to draw. */
const val FROST_SMALLER = 6f

/** Light from the surface, and bubbles. Only what is within [size] at [at] matters. */
fun DrawScope.underwater(light: Light, drift: Float, strength: Float, at: Offset, size: Size) {
    val room = light.room
    if (strength <= 0f || at.y > room.height || at.y + size.height < 0f) return
    light.beams?.let { picture ->
        translate(light.sway(drift), 0f) { scale(BEAMS_SMALLER, Offset.Zero) { drawRect(picture, at / BEAMS_SMALLER, size / BEAMS_SMALLER, alpha = strength) } }
    }
    for (n in 0 until 16) {
        val part = (drift / FULL_TURN + n * 0.618f) % 1f
        val x = room.width * ((n * 0.377f + 0.03f) % 1f) + 9.dp.toPx() * sin(drift * 2 + n)
        val y = room.height * ((n * 0.241f) % 0.75f + 0.45f - 0.4f * part)
        val r = (3f + (n * 5 % 7)).dp.toPx()
        if (x + r < at.x || y + r < at.y || x - r > at.x + size.width || y - r > at.y + size.height) continue
        val alpha = strength * sin(part * FULL_TURN / 2)
        val spot = Offset(x, y)
        drawCircle(Color.White, r, spot, alpha = 0.30f * alpha, style = Stroke(1.2.dp.toPx()))
        drawCircle(Color.White, r * 0.22f, spot - Offset(r * 0.35f, r * 0.35f), alpha = 0.55f * alpha)
    }
}

/** The brightest a beam gets. */
const val RAY = 0.11f

/** On the other screens the page is paler, so the light is weaker. */
const val DRY_LIGHT = 0.6f

@Composable
private fun Modifier.clay(part: Part, shape: Shape, color: Color): Modifier {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.4f
    val shade = lerp(LocalSea.current.sea, Color.Black, if (dark || LocalWet.current) 0.9f else 0.62f)
    val lit = if (color.luminance() > 0.4f) 0.85f else 0.24f
    fun inside(color: Color, alpha: Float, blur: Dp, by: Dp) = Shadow(blur, color.copy(alpha = alpha), offset = DpOffset(by, by))
    if (part == Part.FIELD || part == Part.TRACK) return background(color, shape)
        .innerShadow(shape, inside(shade, if (dark) 0.55f else 0.34f, 6.dp, 2.5.dp)).innerShadow(shape, inside(Color.White, lit * 0.6f, 3.dp, (-1.5).dp))
    val (blur, fall) = when (part) { Part.PANEL -> 20.dp to 8.dp; Part.CARD -> 11.dp to 5.dp; else -> 7.dp to 3.5.dp }
    val puffy = if (part == Part.PANEL) 9.dp else 6.dp
    return dropShadow(shape, Shadow(blur, shade.copy(alpha = if (dark || LocalWet.current) 0.5f else 0.30f), offset = DpOffset(0.dp, fall)))
        .background(color, shape)
        .innerShadow(shape, inside(shade, if (dark) 0.42f else 0.24f, puffy, -puffy / 2))
        .innerShadow(shape, inside(Color.White, lit, puffy * 0.7f, puffy / 3))
}
