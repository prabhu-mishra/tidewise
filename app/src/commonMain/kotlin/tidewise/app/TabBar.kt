package tidewise.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** True where a finger is what usually points at things. */
val LocalTouch = staticCompositionLocalOf { false }

/** At least as high as a finger needs. */
@Composable
fun finger(size: Dp): Dp = if (LocalTouch.current) maxOf(size, 40.dp) else size

/** How far the content has to end above the lower edge, without what the device itself needs there. */
val TAB_BAR = 62.dp
private val CREST = 6.dp

/** The tabs of a narrow screen, on water along the lower edge. */
@Composable
fun TabBar(screens: List<Screen>, selected: Screen, below: Dp, modifier: Modifier = Modifier, onSelect: (Screen) -> Unit) = OnWater {
    val colors = MaterialTheme.colorScheme
    val looks = LocalLooks.current
    val still = LocalStill.current
    val style = MaterialTheme.typography.labelSmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth().height(TAB_BAR + CREST + below)) {
        val each = maxWidth / screens.size
        // Either all have their name or none, so nothing jumps when another one is chosen.
        val named = remember(screens, style, density, each) { with(density) { screens.all { measurer.measure(it.title, style).size.width.toDp() <= each - 2.dp } } }
        val back = looks.depths[1]
        Canvas(Modifier.matchParentSize()) {
            water(Swell(CREST.toPx(), 3.5.dp.toPx(), 0.6f, 1.5f, size.width), SolidColor(back), lerp(back, Color.White, 0.35f))
        }
        Row(Modifier.fillMaxWidth().padding(top = CREST).height(TAB_BAR).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
            screens.forEach { screen ->
                val on = screen == selected
                val up by animateFloatAsState(if (on) 1f else 0f, if (still) snap() else spring(dampingRatio = 0.55f, stiffness = 420f))
                Column(
                    Modifier.weight(1f).height(TAB_BAR).selectable(on, null, touch(MaterialTheme.shapes.small, colors.primary), role = Role.Tab) { onSelect(screen) }
                        .semantics { if (!named) contentDescription = screen.title },
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.graphicsLayer { translationY = -2.dp.toPx() * up }.drawBehind {
                            val grown = up.coerceIn(0f, 1.15f)
                            val room = Size(size.width * (0.55f + 0.45f * grown), size.height)
                            if (up > 0.01f) drawRoundRect(colors.primary, Offset((size.width - room.width) / 2, 0f), room, CornerRadius(size.height / 2), alpha = up.coerceIn(0f, 1f))
                        }.padding(horizontal = 11.dp, vertical = 5.dp),
                    ) { Glyph(screen.icon, on, ink = lerp(colors.onSurface, colors.onPrimary, up.coerceIn(0f, 1f))) }
                    if (named) Text(screen.title, color = if (on) colors.onSurface else colors.onSurfaceVariant, style = style, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
