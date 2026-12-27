package tidewise.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import tidewise.core.Bottle
import tidewise.core.Island
import tidewise.core.Level
import tidewise.core.Voyage
import tidewise.core.levelOf
import tidewise.core.plusDays
import tidewise.core.voyage
import tidewise.core.washedUp
import kotlin.math.sin

@Composable
fun VoyageScreen(model: AppModel) = Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    val state = model.state
    val voyage = remember(state.sailed) { state.voyage() }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(voyage.next?.let { "On the way to ${it.label()}" } ?: "The open sea", style = MaterialTheme.typography.headlineMedium)
        Text(voyage.line() + if (levelOf(state.energyOn(model.today)) == Level.LOW) " It's low tide, so a tailwind carries small tasks further." else "")
    }
    Chart(voyage)
    Panel("What the otter found") {
        if (voyage.found.isEmpty()) Text("Every island has something for the otter.")
        else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            voyage.found.forEach { Pill(it.gift.label().replaceFirstChar(Char::uppercaseChar), it.gift in state.wearing, { model.wear(it.gift) }) }
        }
    }
    Bottles(model)
}

/** The way through all islands. It winds down the chart, one row to the right and the next one back. */
private class Route(width: Float, val rowHeight: Float, columns: Int, dp: Float) {
    val stops: List<Offset> = Island.entries.mapIndexed { i, _ ->
        val row = i / columns
        val along = (i % columns).let { if (row % 2 == 0) it else columns - 1 - it }
        Offset(width * (along + 0.5f) / columns + 14 * dp * sin(i * 2.3f), rowHeight * row + (132 + 13 * sin(i * 1.7f)) * dp)
    }

    /** One piece for each island, from the stop before it. */
    val legs: List<Path> = stops.mapIndexed { i, to ->
        val from = if (i == 0) Offset(-6 * dp, to.y + 8 * dp) else stops[i - 1]
        Path().apply {
            moveTo(from.x, from.y)
            // Level at every stop, so the pieces join without a corner.
            val turns = i > 0 && i % columns == 0
            val out = if (turns) (if ((i / columns) % 2 == 1) 1 else -1) * width / columns * 0.42f else (to.x - from.x) * 0.4f
            cubicTo(from.x + out, from.y, if (turns) to.x + out else to.x - out, to.y, to.x, to.y)
        }
    }
}

@Composable
private fun Chart(voyage: Voyage) = BoxWithConstraints(
    Modifier.fillMaxWidth().glass().semantics {
        contentDescription = "Sea chart. Found: ${voyage.found.joinToString { it.label() }.ifEmpty { "nothing yet" }}. Next: ${voyage.next?.label() ?: "the open sea"}"
    },
) {
    val colors = MaterialTheme.colorScheme
    val gifts = LocalGifts.current
    val columns = when { maxWidth > 860.dp -> 4; maxWidth > 560.dp -> 3; else -> 2 }
    val rowHeight = 176.dp
    val rows = (Island.entries.size + columns - 1) / columns
    val turn by rememberTurn()
    val text = rememberTextMeasurer()
    val name = MaterialTheme.typography.labelLarge.copy(color = colors.onSurface)
    val nextName = name.copy(fontWeight = FontWeight.SemiBold)
    Box(Modifier.fillMaxWidth().height(rowHeight * rows + 16.dp)) {
        Canvas(Modifier.matchParentSize()) {
            val dp = 1.dp.toPx()
            val route = Route(size.width, rowHeight.toPx(), columns, dp)
            ripples(colors.primary.copy(alpha = 0.22f))
            val ahead = Stroke(2.4f * dp, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * dp, 9 * dp)))
            val sailed = Stroke(3 * dp, cap = StrokeCap.Round)
            route.legs.forEachIndexed { i, leg ->
                if (i < voyage.found.size) drawPath(leg, colors.primary, style = sailed)
                else {
                    drawPath(leg, colors.outline, style = ahead)
                    if (i == voyage.found.size && voyage.part > 0f) {
                        val measure = PathMeasure().apply { setPath(leg, false) }
                        val done = Path().also { measure.getSegment(0f, measure.length * voyage.part, it) }
                        drawPath(done, colors.primary, style = sailed)
                    }
                }
            }
            Island.entries.forEachIndexed { i, island ->
                val stop = route.stops[i]
                val found = i < voyage.found.size
                translate(stop.x, stop.y - 44 * dp) { scale(0.86f * dp, Offset.Zero) { island(island, if (found) null else colors.outline.copy(alpha = if (island == voyage.next) 0.75f else 0.35f)) } }
                if (found || island == voyage.next) {
                    val label = text.measure(island.label(), if (found) name else nextName, softWrap = false)
                    drawText(label, topLeft = Offset((stop.x - label.size.width / 2).coerceIn(6 * dp, size.width - label.size.width - 6 * dp), stop.y + 15 * dp))
                }
            }
        }
        // Drawn apart from the chart, so that only the boat is drawn again when it rocks.
        Canvas(Modifier.matchParentSize()) {
            val dp = 1.dp.toPx()
            val route = Route(size.width, rowHeight.toPx(), columns, dp)
            val at = voyage.found.size.let { i ->
                val leg = route.legs.getOrNull(i)
                if (leg == null || voyage.part == 0f && i > 0) route.stops[i - 1]
                else PathMeasure().apply { setPath(leg, false) }.let { it.getPosition(it.length * voyage.part) }
            }
            // The whole boat stays on the chart, also before it has set off.
            translate(at.x.coerceIn(40 * dp, size.width - 40 * dp), at.y + 1.5f * dp * sin(turn * 2)) { rotate(3f * sin(turn), Offset.Zero) { crew(Pose.SAIL, stanceOf(Pose.SAIL, turn), 0.52f * dp, blink = turn in 1.2f..1.29f, gifts = gifts) } }
        }
    }
}

/** Small marks on the water, like on an old chart. */
private fun DrawScope.ripples(color: Color) {
    val stroke = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round)
    val step = 64.dp.toPx()
    var row = 0
    var y = step * 0.4f
    while (y < size.height) {
        var x = step * (0.3f + (row % 3) * 0.55f)
        while (x < size.width) {
            val w = 7.dp.toPx()
            drawPath(Path().apply { moveTo(x, y); quadraticTo(x + w / 2, y - w / 2, x + w, y); quadraticTo(x + w * 1.5f, y - w / 2, x + w * 2, y) }, color, style = stroke)
            x += step * 2.1f
        }
        y += step * 0.72f; row++
    }
}

@Composable
private fun Bottles(model: AppModel) = Panel("Message in a bottle") {
    val today = model.today
    var text by remember { mutableStateOf("") }
    var days by remember { mutableStateOf(30) }
    Text("Write something to yourself. It washes up on the day you choose.")
    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().height(110.dp), shape = MaterialTheme.shapes.medium, placeholder = { Text("Dear me") })
    FlowRow(itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Segments(listOf(7 to "In a week", 30 to "In a month", 91 to "In 3 months", 365 to "In a year"), days, { days = it }, small = true)
        Action("Throw it in", { model.throwBottle(text, today.plusDays(days)); text = "" }, enabled = text.isNotBlank(), weight = Weight.STRONG)
    }
    model.state.bottles.sortedBy { it.opens }.forEach { bottle ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BottleShape(open = bottle.opened)
            Text(
                when {
                    bottle.opened -> bottle.text
                    bottle.opens <= today -> "Washed up. Open it on Today."
                    else -> "At sea until ${bottle.opens.label(today)}."
                },
                Modifier.weight(1f),
            )
            Action(if (bottle.opened) "Let it go" else "Remove", { model.removeBottle(bottle) }, weight = Weight.QUIET, small = true)
        }
    }
}

/** On Today: a bottle that has come back, and then what is in it. */
@Composable
fun Washed(model: AppModel) {
    val open = model.reading?.let { id -> model.state.bottles.firstOrNull { it.id == id } }
    val bottle = open ?: model.state.washedUp(model.today).firstOrNull() ?: return
    Row(Modifier.fillMaxWidth().glass().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        BottleShape(open = open != null)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (open == null) "A bottle washed up" else "From you, ${bottle.age(model.today)}", style = MaterialTheme.typography.titleMedium)
            if (open != null) Text(bottle.text, style = MaterialTheme.typography.bodyLarge)
        }
        if (open == null) Action("Open it", { model.openBottle(bottle) }, weight = Weight.STRONG)
        else {
            Action("Let it go", { model.removeBottle(bottle) }, weight = Weight.QUIET)
            Action("Keep it", model::closeBottle, weight = Weight.STRONG)
        }
    }
}

private fun Bottle.age(today: LocalDate): String = "${written.day} ${written.month()}" + if (written.year != today.year) " ${written.year}" else ""

@Composable
private fun BottleShape(open: Boolean) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(40.dp, 22.dp)) {
        rotate(-10f) {
            val w = size.width; val h = size.height
            val glass = Color(0xFF7DB9A4)
            drawRoundRect(glass, Offset(0f, h * 0.18f), Size(w * 0.66f, h * 0.64f), CornerRadius(h * 0.22f))
            drawRect(glass, Offset(w * 0.6f, h * 0.34f), Size(w * 0.24f, h * 0.32f))
            if (!open) {
                drawRect(Color(0xFFB98A5B), Offset(w * 0.84f, h * 0.3f), Size(w * 0.12f, h * 0.4f))
                drawRoundRect(Color(0xFFFBF3DC), Offset(w * 0.12f, h * 0.32f), Size(w * 0.4f, h * 0.36f), CornerRadius(h * 0.08f))
            }
            drawRoundRect(ink, Offset(0f, h * 0.18f), Size(w * 0.66f, h * 0.64f), CornerRadius(h * 0.22f), style = Stroke(1.3.dp.toPx()))
        }
    }
}
