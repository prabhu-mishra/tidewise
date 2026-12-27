package tidewise.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tidewise.core.DayLog
import tidewise.core.firstWeek
import tidewise.core.lookBack
import tidewise.core.plusDays
import tidewise.core.weekOf
import tidewise.core.writeWeek

/** One week in words, from Monday to Sunday. */
@Composable
fun LookBackPart(model: AppModel, dark: Boolean) {
    var ago by rememberSaveable { mutableStateOf(0) }
    val monday = weekOf(model.today).first().plusDays(-7 * ago)
    val first = remember(model.state, model.today) { model.state.firstWeek(model.today) }
    DayPanel("Looking back", Icon.LOGBOOK, {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action("Earlier", { ago++ }, Modifier.semantics { contentDescription = "Earlier week" }, enabled = monday > first, small = true)
            Action("Later", { ago-- }, Modifier.semantics { contentDescription = "Later week" }, enabled = ago > 0, small = true)
        }
    }) {
        val week = remember(model.state, monday) { model.state.lookBack(monday) }
        Text(when (ago) { 0 -> "This week"; 1 -> "Last week"; else -> "${monday.short()} to ${monday.plusDays(6).short()}" + if (monday.year != model.today.year) " ${monday.year}" else "" }, style = MaterialTheme.typography.titleSmall)
        if (week.empty) Text("Nothing is written down for this week.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else key(monday) {
            BoxWithConstraints {
                if (maxWidth >= 860.dp * LocalDensity.current.fontScale) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                    week.days.forEach { Day(it, model, dark, Modifier.weight(1f).fillMaxHeight()) }
                } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Days without anything would only be empty boxes below each other.
                    week.days.filter { it.done.isNotEmpty() }.forEach { Day(it, model, dark, Modifier.fillMaxWidth()) }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { week.sentences().forEach { Text(it) } }
        }
        key(monday) {
            var words by remember { mutableStateOf(model.state.weeks[monday].orEmpty()) }
            Field(words, { new -> words = new; model.change { it.writeWeek(monday, new) } }, name = "Worth keeping", hint = "A good talk, soup in the rain, anything.", tall = 104.dp)
        }
    }
}

private const val NAMES = 5

@Composable
private fun Day(day: DayLog, model: AppModel, dark: Boolean, modifier: Modifier) {
    var all by remember { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.small
    val tide = day.tide
    val water = lookFor(model.state.settings.water, (tide ?: 0).toFloat(), dark).scheme.primary
    val shown = if (all || day.done.size <= NAMES + 1) day.done else day.done.take(NAMES)
    Column(
        modifier.material(Part.CARD, shape).clip(shape)
            .drawBehind { if (tide != null) wave(size.height * (1f - 0.9f * tide / 100f), 2.dp.toPx(), day.date.day * 0.8f, water.copy(alpha = PAST_WATER)) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        Arrangement.spacedBy(5.dp),
    ) {
        Text("${day.date.weekday().take(3)} ${day.date.day}", style = MaterialTheme.typography.titleSmall)
        shown.forEach { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis) }
        if (shown.size < day.done.size) Action("${day.done.size - shown.size} more", { all = true }, Modifier.semantics { contentDescription = "Show everything of ${day.date.weekday()}" }, small = true)
    }
}
