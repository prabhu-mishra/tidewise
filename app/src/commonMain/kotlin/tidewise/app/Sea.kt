package tidewise.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import tidewise.core.Design
import kotlin.math.PI
import kotlin.math.sin

class Frost(val picture: State<Brush?>)

val LocalFrost = staticCompositionLocalOf<Frost?> { null }

/** A quiet sea and sun behind everything. They stand still until the tide changes. */
@Composable
fun Sea(energy: Float, shining: Boolean, content: @Composable BoxScope.() -> Unit) {
    val colors = LocalSea.current
    val glass = LocalDesign.current == Design.GLASS
    val light = LocalLight.current
    val sharp = rememberGraphicsLayer()
    val blurred = rememberGraphicsLayer()
    val picture = remember { mutableStateOf<Brush?>(null) }
    var room by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    // Blurring is slow, so it happens once for each tide and not again for every frame of the water.
    LaunchedEffect(room, energy, colors, glass, light.beams) {
        if (!glass || room == IntSize.Zero) return@LaunchedEffect
        val small = IntSize((room.width / FROST_SMALLER).toInt() + 1, (room.height / FROST_SMALLER).toInt() + 1)
        sharp.record(density, direction, small) { scale(1 / FROST_SMALLER, Offset.Zero) { scene(room.toSize(), energy, colors); underwater(light, 0f, DRY_LIGHT, Offset.Zero, room.toSize()) } }
        sharp.renderEffect = BlurEffect(5f, 5f, TileMode.Clamp)
        blurred.record(density, direction, small) { drawLayer(sharp) }
        picture.value = stretched(blurred.toImageBitmap())
    }
    Box(Modifier.fillMaxSize().onSizeChanged { room = it }) {
        Canvas(Modifier.fillMaxSize()) { scene(size, energy, colors) }
        if (glass && shining) Shine()
        val frost = remember(glass) { if (glass) Frost(picture) else null }
        CompositionLocalProvider(LocalFrost provides frost) { content() }
    }
}

private fun DrawScope.scene(whole: Size, energy: Float, colors: SeaColors) {
    drawRect(colors.sky, size = whole)
    val line = whole.height * (0.94f - 0.62f * energy / 100f)
    drawCircle(colors.sun, 118.dp.toPx(), Offset(whole.width * 0.80f, line - whole.height * (0.02f + 0.16f * energy / 100f)))
    val turn = (2 * PI / whole.width.coerceAtLeast(1f)).toFloat()
    val water = Path().apply {
        moveTo(0f, whole.height)
        var x = 0f
        while (x < whole.width + 12f) {
            lineTo(x, line + 16.dp.toPx() * (0.7f * sin(x * turn * 1.4f + energy * 0.05f) + 0.3f * sin(x * turn * 3.1f - energy * 0.08f)))
            x += 12f
        }
        lineTo(whole.width, whole.height)
        close()
    }
    drawPath(water, colors.sea)
}

/** Light and bubbles in front of the scene. On its own, so the scene is not drawn again for them. */
@Composable
private fun Shine() {
    val turn = rememberTurn()
    val light = LocalLight.current
    Canvas(Modifier.fillMaxSize()) { underwater(light, turn.floatValue, DRY_LIGHT, Offset.Zero, size) }
}
