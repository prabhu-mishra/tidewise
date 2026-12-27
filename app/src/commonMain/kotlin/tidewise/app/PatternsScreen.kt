package tidewise.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tidewise.core.Water
import tidewise.core.careSummary
import tidewise.core.comebacks
import tidewise.core.patterns
import tidewise.core.year

private val LocalWater = staticCompositionLocalOf { Water.LAGOON }

@Composable
fun PatternsScreen(model: AppModel, dark: Boolean) = CompositionLocalProvider(LocalWater provides model.state.settings.water) {
    val found = remember(model.state.energy, model.today) { model.state.patterns(model.today) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            when {
                !found.enoughEntries -> "Set your tide for a week and a pattern shows up here."
                found.lowest == null -> "Your energy is fairly even across the week."
                else -> "${DAY_NAMES[found.lowest!! - 1]}s run low. ${DAY_NAMES[found.highest!! - 1]}s carry the most."
            },
            style = MaterialTheme.typography.headlineMedium,
        )
        Panel("Last five weeks") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                found.days.take(7).forEach { (date, _) ->
                    Text(date.weekday().take(3), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            found.days.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    week.forEach { (date, value) ->
                        Box(
                            Modifier.weight(1f).height(44.dp).clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                                .clearAndSetSemantics { contentDescription = "${date.short()}: ${value?.let { "$it percent" } ?: "not set"}" },
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            if (value != null) Water(value, dark)
                        }
                    }
                }
            }
        }
        Panel("By day of the week") {
            Row(Modifier.fillMaxWidth().height(180.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                (1..7).forEach { day ->
                    val average = found.averages[day]
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(average?.let { "$it%" } ?: "–", style = MaterialTheme.typography.bodySmall)
                        Box(Modifier.weight(1f).width(44.dp).padding(vertical = 6.dp).clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.BottomCenter) {
                            if (average != null) Water(average, dark)
                        }
                        Text(DAY_NAMES[day - 1].take(3), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Year(model, dark)
        val comebacks = remember(model.state.tasks, model.today) { model.state.comebacks(model.today) }
        if (comebacks.isNotEmpty()) Panel("What you come back to") {
            comebacks.take(8).forEach { Text("${it.title}: ${if (it.thisWeek > 0) "${it.thisWeek} this week, " else ""}${it.recently} in the last five weeks") }
        }
        val usual = remember(model.state.care, model.state.energy, model.today) { model.state.careSummary(model.today) }
        if (!usual.empty) Panel("What is usual") { usual.sentences().forEach { Text(it) } }
        Text("Low days are part of the plan. They never count against you.")
    }
}

/** One small square for each day, in the colour of its tide. */
@Composable
private fun Year(model: AppModel, dark: Boolean) = Panel("Your year in tides") {
    val weeks = remember(model.state.energy, model.today) { model.state.year(model.today) }
    val water = LocalWater.current
    val tides = remember(water, dark) { (0..100).map { lookFor(water, it.toFloat(), dark).scheme.primary } }
    val colors = MaterialTheme.colorScheme
    val text = rememberTextMeasurer()
    val small = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant)
    val count = weeks.sumOf { week -> week.count { it.second != null } }
    BoxWithConstraints(Modifier.fillMaxWidth().semantics { contentDescription = "The tide of $count days in the last year" }) {
        // A narrow window shows fewer weeks instead of tiny squares.
        val shown = weeks.takeLast((maxWidth / 13.dp).toInt().coerceIn(8, weeks.size))
        val step = maxWidth / shown.size
        val square = minOf(step - 3.dp, 20.dp)
        Canvas(Modifier.fillMaxWidth().height((square + 3.dp) * 7 + 22.dp)) {
            val top = 22.dp.toPx()
            shown.forEachIndexed { x, week ->
                val left = x * step.toPx()
                week.firstOrNull { it.first.day == 1 }?.let { (date, _) -> if (x < shown.size - 1) drawText(text, date.month(), Offset(left, 0f), small, softWrap = false) }
                week.forEachIndexed { y, (_, value) ->
                    val at = Offset(left, top + y * (square + 3.dp).toPx())
                    val size = Size(square.toPx(), square.toPx())
                    if (value == null) drawRoundRect(colors.surfaceContainerHigh, at, size, CornerRadius(4.dp.toPx()))
                    else drawRoundRect(tides[value], at, size, CornerRadius(4.dp.toPx()))
                }
            }
        }
    }
}

@Composable
private fun Water(value: Int, dark: Boolean) =
    Box(Modifier.fillMaxWidth().fillMaxHeight(value.coerceAtLeast(4) / 100f).background(lookFor(LocalWater.current, value.toFloat(), dark).scheme.primary))

@Composable
fun PanelTitle(title: String, icon: Icon?, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
    if (icon != null) Glyph(icon, ink = MaterialTheme.colorScheme.primary, size = 22.sp)
    Text(title, style = MaterialTheme.typography.titleMedium)
}

@Composable
fun Panel(title: String, icon: Icon? = null, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().material(Part.PANEL).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PanelTitle(title, icon)
        content()
    }
}
