package tidewise.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import tidewise.core.Design
import kotlin.math.hypot

/** True when the user asked for less motion. */
val LocalStill = staticCompositionLocalOf { false }

/** The answer to a press: a small dip, and rings that spread from the pointer like on water. Clay is squeezed instead. */
@Composable
fun touch(shape: Shape, color: Color = MaterialTheme.colorScheme.primary): IndicationNodeFactory =
    Touch(shape, color, MaterialTheme.colorScheme.onSurface, LocalStill.current, LocalDesign.current == Design.CLAY)

private data class Touch(val shape: Shape, val color: Color, val focus: Color, val still: Boolean, val soft: Boolean) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = TouchNode(interactionSource, this)
}

private class Ring(val from: Offset) { val spread = Animatable(0f) }

private class TouchNode(private val source: InteractionSource, private val look: Touch) : Modifier.Node(), DrawModifierNode {
    private val dip = Animatable(0f)
    private val rings = mutableStateListOf<Ring>()
    private var hovered by mutableStateOf(false)
    private var focused by mutableStateOf(false)

    /** True when the focus came from a pointer. Then the outline would only be noise. */
    private var pointed by mutableStateOf(false)

    override fun onAttach() {
        coroutineScope.launch {
            var pressing: Job? = null
            var down = false
            source.interactions.collect { change ->
                when (change) {
                    is PressInteraction.Press -> {
                        down = true
                        pointed = change.pressPosition.isSpecified && change.pressPosition != middle()
                        pressing = launch { if (look.still) dip.snapTo(1f) else dip.animateTo(1f, tween(80)) }
                        if (!look.still && !look.soft) launch {
                            val ring = Ring(change.pressPosition)
                            rings += ring
                            ring.spread.animateTo(1f, tween(620, easing = LinearOutSlowInEasing))
                            rings -= ring
                        }
                    }
                    // Waits for the dip, so even a very quick click is felt.
                    is PressInteraction.Release, is PressInteraction.Cancel -> pressing.let { started ->
                        down = false
                        launch {
                            started?.join()
                            if (look.still) dip.snapTo(0f) else dip.animateTo(0f, if (look.soft) spring(dampingRatio = 0.3f, stiffness = 380f) else spring(dampingRatio = 0.42f, stiffness = 520f))
                        }
                    }
                    is HoverInteraction.Enter -> hovered = true
                    is HoverInteraction.Exit -> hovered = false
                    is FocusInteraction.Focus -> { focused = true; if (!down) pointed = false }
                    is FocusInteraction.Unfocus -> focused = false
                }
            }
        }
    }

    /** Where a press from the keyboard is reported. */
    private fun middle() = requireLayoutCoordinates().size.let { Offset((it.width / 2).toFloat(), (it.height / 2).toFloat()) }

    override fun ContentDrawScope.draw() {
        val shrink = if (look.still) 0f else (6.dp.toPx() / maxOf(size.width, 1f)).coerceAtMost(0.07f) * dip.value
        // Clay is pressed flat: it loses height and gets a little wider.
        val flat = if (look.still || !look.soft) 0f else (7.dp.toPx() / maxOf(size.height, 1f)).coerceAtMost(0.14f) * dip.value
        scale(if (flat == 0f) 1f - shrink else 1f + shrink * 0.4f, 1f - maxOf(flat, shrink)) {
            this@draw.drawContent()
            val outline = Path().apply { addOutline(look.shape.createOutline(size, layoutDirection, this@draw)) }
            val tint = (if (hovered) 0.06f else 0f) + (if (look.still) 0.12f * dip.value else 0f)
            if (tint > 0f) drawPath(outline, look.color, alpha = tint)
            if (flat > 0f) drawPath(outline, Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.22f * dip.value), Color.Transparent), endY = size.height * 0.7f))
            if (rings.isNotEmpty()) clipPath(outline) {
                for (ring in rings) {
                    val from = if (ring.from.isSpecified) ring.from else center
                    val reach = maxOf(hypot(maxOf(from.x, size.width - from.x), maxOf(from.y, size.height - from.y)), 1f).coerceAtMost(260.dp.toPx())
                    val fade = 1f - ring.spread.value
                    drawCircle(look.color, reach * ring.spread.value, from, alpha = 0.14f * fade)
                    for ((lag, width) in listOf(0f to 2.5f, 0.22f to 1.5f)) {
                        val part = ring.spread.value - lag
                        if (part > 0f) drawCircle(look.color, reach * part, from, alpha = 0.55f * fade, style = Stroke(width.dp.toPx()))
                    }
                }
            }
            if (focused && !pointed) drawPath(outline, look.focus, style = Stroke(2.5.dp.toPx()))
        }
    }
}
