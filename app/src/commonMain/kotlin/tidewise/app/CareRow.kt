package tidewise.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDateTime
import tidewise.core.Care
import tidewise.core.Mood
import tidewise.core.Sleep
import tidewise.core.careOn

/** Small things worth noticing today. Nothing here has a target. */
@Composable
fun CareRow(model: AppModel, now: () -> LocalDateTime) = Column(Modifier.fillMaxWidth().glass().padding(horizontal = 16.dp, vertical = 10.dp)) {
    val shown = model.state.settings.care
    val day = model.state.careOn(model.today)
    FlowRow(
        Modifier.fillMaxWidth(), itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (Care.WATER in shown) Row(verticalAlignment = Alignment.CenterVertically) {
            Cup(day.cups) { model.drink(1) }
            if (day.cups > 0) Action("−", { model.drink(-1) }, Modifier.padding(start = 4.dp).semantics { contentDescription = "One cup less" }, weight = Weight.QUIET, small = true)
        }
        if (Care.SLEEP in shown) Part("Slept") {
            Segments(listOf(Sleep.BAD to "Bad", Sleep.OKAY to "Okay", Sleep.GOOD to "Good"), day.sleep, { it?.let(model::slept) }, small = true)
        }
        if (Care.MOOD in shown) Part("Mood") {
            Segments(listOf(Mood.DOWN to "Down", Mood.EVEN to "Even", Mood.BRIGHT to "Bright"), day.mood, { it?.let(model::mood) }, small = true)
        }
        if (Care.MOVEMENT in shown) Part(if (day.moved == 0) "Moved" else "Moved ${minutesLabel(day.moved)}") {
            Action("+10", { model.move(10) }, Modifier.semantics { contentDescription = "Moved 10 minutes more" }, small = true)
            if (day.moved > 0) Action("−", { model.move(-10) }, Modifier.semantics { contentDescription = "Moved 10 minutes less" }, weight = Weight.QUIET, small = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action("Focus", { model.focusOpen = true })
            Action("Good night", { model.goodNight(now()) })
        }
    }
    model.tideOffer?.let { tide ->
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                when (day.sleep) {
                    Sleep.BAD -> "That was a rough night. Take it easy with a lower tide?"
                    Sleep.OKAY -> "Would a middle tide suit today?"
                    else -> "You slept well. Raise the tide?"
                },
                Modifier.weight(1f, fill = false),
            )
            Action("Set to $tide%", { model.answerOffer(true) }, weight = Weight.STRONG)
            Action("Keep it", { model.answerOffer(false) }, weight = Weight.QUIET)
        }
    }
}

@Composable
private fun Part(name: String, content: @Composable () -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }

@Composable
private fun Cup(cups: Int, onDrink: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.clickable(null, touch(CircleShape), role = Role.Button, onClickLabel = "Drink a cup", onClick = onDrink)
            .background(LocalSea.current.card, CircleShape).border(1.dp, colors.outlineVariant, CircleShape)
            .padding(start = 12.dp, end = 16.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Canvas(Modifier.size(18.dp, 22.dp)) {
            val glass = Path().apply {
                moveTo(1.dp.toPx(), 1.dp.toPx()); lineTo(size.width - 1.dp.toPx(), 1.dp.toPx())
                lineTo(size.width * 0.82f, size.height - 1.dp.toPx()); lineTo(size.width * 0.18f, size.height - 1.dp.toPx()); close()
            }
            // Fills a little more with each cup, and is full from the eighth.
            val top = size.height * (1f - 0.85f * (cups / 8f).coerceAtMost(1f))
            if (cups > 0) clipPath(glass) { drawRect(colors.primary, Offset(0f, top), Size(size.width, size.height)) }
            drawPath(glass, colors.onSurface, style = Stroke(1.6.dp.toPx(), join = StrokeJoin.Round))
        }
        Text(when (cups) { 0 -> "Drink"; 1 -> "1 cup"; else -> "$cups cups" }, style = MaterialTheme.typography.labelLarge)
    }
}
