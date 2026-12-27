package tidewise.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import tidewise.core.Design

enum class Weight { STRONG, PLAIN, QUIET }

@Composable
fun Action(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, weight: Weight = Weight.PLAIN, small: Boolean = false, lines: Int = 1) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.control
    val ink = when (weight) { Weight.STRONG -> colors.onPrimary; Weight.PLAIN -> colors.onSurface; Weight.QUIET -> LocalSea.current.link }
    Box(
        modifier.alpha(if (enabled) 1f else 0.45f)
            .clickable(null, touch(shape, if (weight == Weight.STRONG) colors.onPrimary else colors.primary), enabled, role = Role.Button, onClick = onClick)
            .then(when {
                // A faded button of clay lies flat, without a shade that would be cut off.
                !enabled && LocalDesign.current == Design.CLAY && weight != Weight.QUIET -> Modifier.background(if (weight == Weight.STRONG) colors.primary else LocalSea.current.card, shape)
                weight == Weight.STRONG -> Modifier.material(Part.STRONG, shape)
                weight == Weight.PLAIN -> Modifier.material(Part.CONTROL, shape)
                else -> Modifier
            })
            .defaultMinSize(minHeight = finger(if (small) 30.dp else 38.dp)).padding(horizontal = if (small) 9.dp else if (weight == Weight.QUIET) 12.dp else 18.dp, vertical = if (small) 5.dp else 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = ink, maxLines = lines, softWrap = lines > 1, style = MaterialTheme.typography.labelLarge) }
}

/** One of several things that can be on. */
@Composable
fun Pill(text: String, on: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val back by animateColorAsState(if (on) colors.primary else LocalSea.current.card)
    val ink by animateColorAsState(if (on) colors.onPrimary else colors.onSurface)
    Box(
        Modifier.padding(vertical = 3.dp)
            .selectable(on, null, touch(MaterialTheme.shapes.control, if (on) colors.onPrimary else colors.primary), role = Role.Checkbox, onClick = onClick)
            .material(if (on) Part.STRONG else Part.CONTROL, color = back)
            .defaultMinSize(minHeight = finger(34.dp)).padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = ink, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelLarge) }
}

/** Far outside, because a bounce can go a little below zero. */
private val NOWHERE = Rect(-10_000f, 0f, -10_000f, 0f)

val ICON_GAP = 6.dp

/** A choice of exactly one. The highlight slides to it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, role: Role = Role.RadioButton, small: Boolean = false, side: Dp = if (small) 11.dp else 16.dp, icon: ((T) -> Icon)? = null, onlyIcon: (T) -> Boolean = { false }) {
    val colors = MaterialTheme.colorScheme
    val still = LocalStill.current
    // As much rounder as it is smaller, so both edges run beside each other.
    val round = (LocalRounding.current.control - 4.dp).coerceAtLeast(4.dp)
    val shape = remember(round) { RoundedCornerShape(round) }
    val spots = remember { mutableStateMapOf<T, Rect>() }
    val mark = remember { Animatable(NOWHERE, Rect.VectorConverter) }
    val spot = spots[selected]
    LaunchedEffect(spot) {
        if (spot == null || mark.value == NOWHERE || still) mark.snapTo(spot ?: NOWHERE) else mark.animateTo(spot, spring(0.75f, 420f))
    }
    // Choices that do not fit go to the next line.
    FlowRow(
        // Not rounder than one line needs, or the corners would cut into the words of several.
        modifier.material(Part.TRACK, RoundedCornerShape(minOf(LocalRounding.current.control, 24.dp))).padding(if (small) 3.dp else 4.dp)
            .drawBehind { mark.value.let { if (it != NOWHERE) drawRoundRect(colors.primary, it.topLeft, it.size, CornerRadius(round.toPx())) } }
            .selectableGroup(),
    ) {
        options.forEach { (value, name) ->
            val ink by animateColorAsState(if (value == selected) colors.onPrimary else colors.onSurface)
            Box(
                Modifier.onPlaced { spots[value] = Rect(it.positionInParent(), it.size.toSize()) }
                    .selectable(value == selected, null, touch(shape, if (value == selected) colors.onPrimary else colors.primary), role = role) { onSelect(value) }
                    .defaultMinSize(minHeight = finger(if (small) 26.dp else 32.dp)).padding(horizontal = side, vertical = if (small) 3.dp else 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(ICON_GAP), verticalAlignment = Alignment.CenterVertically) {
                    val bare = icon != null && onlyIcon(value)
                    if (icon != null) Glyph(icon(value), value == selected, if (bare) Modifier.semantics { contentDescription = name } else Modifier, ink = ink)
                    if (!bare) Text(name, color = ink, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
