package tidewise.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDateTime
import tidewise.core.Care
import tidewise.core.Mood
import tidewise.core.Sleep
import tidewise.core.careOn
import tidewise.core.movedOn

/** Small things worth noticing today. Nothing here has a target. */
@Composable
fun CareRow(model: AppModel, turn: FloatState, now: () -> LocalDateTime) = Column(Modifier.fillMaxWidth()) {
    val shown = model.state.settings.care
    val day = model.state.careOn(model.today)
    FlowRow(
        Modifier.fillMaxWidth(), itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (Care.WATER in shown) Row(verticalAlignment = Alignment.CenterVertically) {
            Shell(day.cups) { model.drink(1) }
            if (day.cups > 0) Action("−", { model.drink(-1) }, Modifier.padding(start = 4.dp).semantics { contentDescription = "One cup less" }, weight = Weight.QUIET, small = true)
        }
        if (Care.SLEEP in shown) Blanket(day.sleep, turn, model::slept)
        if (Care.MOOD in shown) Named("Mood") {
            Segments(listOf(Mood.DOWN to "Down", Mood.EVEN to "Even", Mood.BRIGHT to "Bright"), day.mood, { it?.let(model::mood) }, small = true)
        }
        val moved = model.state.movedOn(model.today)
        if (Care.MOVEMENT in shown) Named(if (moved == 0) "Moved" else "Moved ${minutesLabel(moved)}") {
            Action("+10", { model.move(10) }, Modifier.semantics { contentDescription = "Moved 10 minutes more" }, small = true)
            if (day.moved > 0) Action("−", { model.move(-10) }, Modifier.semantics { contentDescription = "Moved 10 minutes less" }, weight = Weight.QUIET, small = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action(if (model.breathing) "Stop" else "Breathe", { model.breathing = !model.breathing })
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
private fun Named(name: String, content: @Composable () -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
