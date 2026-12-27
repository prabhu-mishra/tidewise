package tidewise.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDateTime
import tidewise.core.DayPart
import tidewise.core.Stretch
import tidewise.core.TimeLeft
import tidewise.core.timeLeft

/** What is left of the year, the month, the week and the day. */
@Composable
fun TimeLeftPart(computer: Computer) = DayPanel("Time left", DayPart.TIME_LEFT.icon) {
    val now = remember { mutableStateOf(computer.time()) }
    LaunchedEffect(computer) {
        while (true) {
            // Nobody sees the seconds of a closed window.
            if (computer.isSeen()) now.value = computer.time()
            // A little after the next full second, so none is left out.
            delay(1010L - computer.time().nanosecond / 1_000_000)
        }
    }
    BoxWithConstraints {
        val scale = LocalDensity.current.fontScale
        val perRow = when { maxWidth >= 660.dp * scale -> 4; maxWidth >= 330.dp * scale -> 2; else -> 1 }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Stretch.entries.chunked(perRow).forEach { row ->
                Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { Vessel(it, now, perRow != 2, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
    }
}

/** Holds as much water as there is time left. */
@Composable
private fun Vessel(stretch: Stretch, now: State<LocalDateTime>, roomy: Boolean, modifier: Modifier) {
    val left = timeLeft(stretch, now.value)
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val name = stretch.name.lowercase().replaceFirstChar(Char::uppercase)
    val (large, small) = left.words()
    Column(
        modifier.clearAndSetSemantics { contentDescription = "$name: ${left.spoken()} left" }.material(Part.CARD, shape).clip(shape)
            .drawBehind { wave(size.height * (1f - 0.94f * left.part), 2.5.dp.toPx(), stretch.ordinal * 1.7f, colors.primary.copy(alpha = PAST_WATER)) }
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        Text(name, style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
        Text(
            large.joinToString("  ") { (n, unit) -> "$n $unit" }, color = colors.onSurface, softWrap = false, maxLines = 1,
            style = if (large.size > 1 && !roomy) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { small.forEach { (n, unit) -> Amount(n, unit, MaterialTheme.typography.bodyMedium) } }
    }
}

/** Every digit has the same width, so nothing moves while the seconds change. */
@Composable
private fun Amount(number: String, unit: String, style: TextStyle) = Row {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val digit = remember(style, density) { with(density) { ('0'..'9').maxOf { measurer.measure("$it", style).size.width }.toDp() } }
    val ink = MaterialTheme.colorScheme.onSurface
    number.forEach { Box(Modifier.width(digit).alignByBaseline(), Alignment.TopCenter) { Text("$it", color = ink, style = style, softWrap = false, maxLines = 1) } }
    Text(" $unit", Modifier.alignByBaseline(), color = ink, style = style, softWrap = false, maxLines = 1)
}

private fun two(n: Int) = n.toString().padStart(2, '0')

/** The largest units, and below them the rest. */
internal fun TimeLeft.words(): Pair<List<Pair<String, String>>, List<Pair<String, String>>> {
    val long = buildList {
        if (months > 0) add("$months" to if (months == 1) "month" else "months")
        if (days > 0) add("$days" to if (days == 1) "day" else "days")
    }
    val short = listOf("$hours" to "h", two(minutes) to "min", two(seconds) to "s")
    return if (long.isEmpty()) short.take(1) to short.drop(1) else long to short
}

/** Without the seconds, so a screen reader is not told something new all the time. */
private fun TimeLeft.spoken(): String = listOf(months to "month", days to "day", hours to "hour", minutes to "minute").filter { it.first > 0 }
    .joinToString(", ") { (n, unit) -> if (n == 1) "1 $unit" else "$n ${unit}s" }.ifEmpty { "less than a minute" }
