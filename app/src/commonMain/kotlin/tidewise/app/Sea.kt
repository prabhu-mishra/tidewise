package tidewise.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlin.math.PI
import kotlin.math.sin

/** The blurred scene is kept this many times smaller, which makes the glass cheap to draw. */
private const val SMALLER = 6f

private class Frost(val picture: State<ImageBitmap?>, val colors: SeaColors)

private val LocalFrost = staticCompositionLocalOf<Frost?> { null }

/** A quiet sea and sun behind everything. They stand still until the tide changes. */
@Composable
fun Sea(energy: Float, glass: Boolean, content: @Composable BoxScope.() -> Unit) {
    val colors = LocalSea.current
    val sharp = rememberGraphicsLayer()
    val blurred = rememberGraphicsLayer()
    val picture = remember { mutableStateOf<ImageBitmap?>(null) }
    var room by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    // Blurring is slow, so it happens once for each tide and not again for every frame of the water.
    LaunchedEffect(room, energy, colors, glass) {
        if (!glass || room == IntSize.Zero) return@LaunchedEffect
        val small = IntSize((room.width / SMALLER).toInt() + 1, (room.height / SMALLER).toInt() + 1)
        sharp.record(density, direction, small) { scale(1 / SMALLER, Offset.Zero) { scene(room.toSize(), energy, colors) } }
        sharp.renderEffect = BlurEffect(5f, 5f, TileMode.Clamp)
        blurred.record(density, direction, small) { drawLayer(sharp) }
        picture.value = blurred.toImageBitmap()
    }
    Box(Modifier.fillMaxSize().onSizeChanged { room = it }) {
        Canvas(Modifier.fillMaxSize()) { if (glass) scene(size, energy, colors) else drawRect(colors.sky) }
        val frost = remember(glass, colors) { if (glass) Frost(picture, colors) else null }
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

/** A frosted panel, or a solid one when glass is off. */
@Composable
fun Modifier.glass(shape: Shape = MaterialTheme.shapes.large): Modifier {
    val frost = LocalFrost.current
    if (LocalWet.current && frost != null) return background(LocalSea.current.card, shape).border(1.dp, LocalSea.current.edge, shape).clip(shape)
    if (frost == null) return background(MaterialTheme.colorScheme.surfaceContainer, shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape).clip(shape)
    var at by remember { mutableStateOf(Offset.Zero) }
    val edge = frost.colors.edge
    return onGloballyPositioned { at = it.positionInRoot() }
        .border(1.dp, Brush.verticalGradient(listOf(edge, edge.copy(alpha = edge.alpha * 0.25f))), shape)
        .clip(shape)
        .drawBehind {
            val picture = frost.picture.value
            if (picture == null) drawRect(frost.colors.sky)
            else translate(-at.x, -at.y) { scale(SMALLER, Offset.Zero) { drawImage(picture, filterQuality = FilterQuality.Medium) } }
            drawRect(frost.colors.tint)
            drawRect(Brush.verticalGradient(listOf(edge.copy(alpha = edge.alpha * 0.30f), edge.copy(alpha = 0f)), endY = 56.dp.toPx()))
        }
}
