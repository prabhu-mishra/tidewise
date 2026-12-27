package tidewise.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import tidewise.core.Water
import tidewise.core.careSummary
import tidewise.core.patterns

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
        val usual = remember(model.state.care, model.state.energy, model.today) { model.state.careSummary(model.today) }
        if (!usual.empty) Panel("What is usual") { usual.sentences().forEach { Text(it) } }
        Text("Low days are part of the plan. They never count against you.")
    }
}

@Composable
private fun Water(value: Int, dark: Boolean) =
    Box(Modifier.fillMaxWidth().fillMaxHeight(value.coerceAtLeast(4) / 100f).background(lookFor(LocalWater.current, value.toFloat(), dark).scheme.primary))

@Composable
fun Panel(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().glass().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}
