package tidewise.app

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateBounds
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.datetime.LocalDate
import tidewise.core.Task

/** One day. [sunk] are the tasks that are only suggested for it. */
data class Column(val date: LocalDate, val tasks: List<Task>, val sunk: Set<String> = emptySet())

private sealed interface Slot {
    data class Panel(val column: Int) : Slot
    data class Header(val column: Int) : Slot
    data class Footer(val column: Int) : Slot
    data class Card(val column: Int) : Slot
}

/**
 * Days side by side. All cards share one parent, so a card can glide to another day.
 * [rows] gives the columns in each row with their relative widths, for a width in dp at the usual size of text.
 */
@Composable
fun Board(
    columns: List<Column>,
    rows: (Float) -> List<List<Pair<Int, Float>>>,
    gliding: Boolean,
    header: @Composable (Column) -> Unit,
    footer: @Composable (Column) -> Unit,
    card: @Composable (Column, Task) -> Unit,
    modifier: Modifier = Modifier,
) = Days(columns, gliding, { Box(Modifier.material(Part.PANEL)) }, header, footer, card, modifier) { bySlot, constraints ->
    val gap = 12.dp.roundToPx()
    val inset = 12.dp.roundToPx()
    val between = 8.dp.roundToPx()
    val width = constraints.maxWidth
    val placed = mutableListOf<Triple<Placeable, Int, Int>>()
    var top = 0
    // Larger text needs wider cards, as if the window were smaller.
    for (row in rows(width.toDp().value / fontScale)) {
        val free = width - gap * (row.size - 1)
        val total = row.sumOf { it.second.toDouble() }.toFloat()
        var left = 0
        val panels = mutableListOf<Triple<Int, Int, Int>>()
        var bottom = top
        for ((index, weight) in row) {
            val columnWidth = (free * weight / total).toInt()
            val inner = Constraints.fixedWidth((columnWidth - inset * 2).coerceAtLeast(0))
            var y = top + inset
            for (slot in listOf(Slot.Header(index), Slot.Card(index), Slot.Footer(index))) {
                for (measurable in bySlot[slot].orEmpty()) {
                    val item = measurable.measure(inner)
                    if (item.height == 0) continue
                    placed += Triple(item, left + inset, y)
                    y += item.height + between
                }
            }
            bottom = maxOf(bottom, y - between + inset, top + 150.dp.roundToPx())
            panels += Triple(index, left, columnWidth)
            left += columnWidth + gap
        }
        panels.forEach { (index, x, w) ->
            placed.add(0, Triple(bySlot.getValue(Slot.Panel(index)).single().measure(Constraints.fixed(w, bottom - top)), x, top))
        }
        top = bottom + gap
    }
    layout(width, (top - gap).coerceAtLeast(0)) { placed.forEach { (item, x, y) -> item.place(x, y) } }
}

/** Days below each other, each across the whole width. Cards lie in rows and keep [side] free on the left and right. */
@Composable
fun Layers(
    columns: List<Column>,
    side: Dp,
    gliding: Boolean,
    panel: @Composable (Int) -> Unit,
    header: @Composable (Column) -> Unit,
    footer: @Composable (Column) -> Unit,
    card: @Composable (Column, Task) -> Unit,
    modifier: Modifier = Modifier,
) = Days(columns, gliding, panel, header, footer, card, modifier) { bySlot, constraints ->
    val width = constraints.maxWidth
    val inner = (width - side.roundToPx() * 2).coerceAtLeast(0)
    val beside = inner >= (720.dp * fontScale).roundToPx()
    val gap = 10.dp.roundToPx()
    val padding = 18.dp.roundToPx()
    val name = if (beside) (150.dp * fontScale).roundToPx() else 0
    val left = side.roundToPx() + name
    val room = inner - name
    val across = ((room + gap) / ((232.dp * fontScale).roundToPx() + gap)).coerceAtLeast(1)
    val cardWidth = (room - gap * (across - 1)) / across
    val panels = mutableListOf<Triple<Placeable, Int, Int>>()
    val placed = mutableListOf<Triple<Placeable, Int, Int>>()
    var top = 0
    for (index in columns.indices) {
        var y = top + padding
        val title = bySlot.getValue(Slot.Header(index)).single().measure(Constraints.fixedWidth(if (beside) name - gap else inner))
        placed += Triple(title, side.roundToPx(), y)
        val least = y + title.height
        if (!beside) y = least + gap
        for (row in bySlot[Slot.Card(index)].orEmpty().chunked(across)) {
            // Cards beside each other are as high as the highest one.
            val tall = row.maxOf { it.maxIntrinsicHeight(cardWidth) }
            val items = row.map { it.measure(Constraints(cardWidth, cardWidth, tall, Constraints.Infinity)) }
            items.forEachIndexed { n, item -> placed += Triple(item, left + n * (cardWidth + gap), y) }
            y += items.maxOf { it.height } + gap
        }
        val end = bySlot[Slot.Footer(index)].orEmpty().singleOrNull()?.measure(Constraints.fixedWidth(room))
        // Also placed while it is empty. Otherwise its gliding stands still, and it stays invisible when it has words again.
        if (end != null) placed += Triple(end, left, y)
        if (end != null && end.height > 0) y += end.height + gap
        val bottom = maxOf(y - gap, least) + padding
        panels += Triple(bySlot.getValue(Slot.Panel(index)).single().measure(Constraints.fixed(width, bottom - top)), 0, top)
        top = bottom
    }
    layout(width, top) { (panels + placed).forEach { (item, x, y) -> item.place(x, y) } }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Days(
    columns: List<Column>,
    gliding: Boolean,
    panel: @Composable (Int) -> Unit,
    header: @Composable (Column) -> Unit,
    footer: @Composable (Column) -> Unit,
    card: @Composable (Column, Task) -> Unit,
    modifier: Modifier,
    measure: MeasureScope.(Map<Slot, List<Measurable>>, Constraints) -> MeasureResult,
) = LookaheadScope {
    val scope = this
    Layout(
        modifier = modifier,
        content = {
            // Everything glides in the same way, so a day and its cards stay together.
            val glide = if (gliding) Modifier.animateBounds(scope, boundsTransform = { _, _ -> spring(dampingRatio = 1f, stiffness = 380f) }) else Modifier
            columns.forEachIndexed { i, _ -> Box(Modifier.layoutId(Slot.Panel(i)).then(glide), propagateMinConstraints = true) { panel(i) } }
            columns.forEachIndexed { i, column -> Box(Modifier.layoutId(Slot.Header(i)).then(glide)) { header(column) } }
            columns.forEachIndexed { i, column -> Box(Modifier.layoutId(Slot.Footer(i)).then(glide), propagateMinConstraints = true) { footer(column) } }
            // One loop for all days. Only then is a card on its new day still the same card, and glides there.
            for ((i, task) in columns.flatMapIndexed { i, column -> column.tasks.map { i to it } }) key(task.id) {
                // What sinks passes behind the cards that stay.
                Box(Modifier.layoutId(Slot.Card(i)).zIndex(when { task.done -> 2f; task.id in columns[i].sunk -> 0f; else -> 1f }).then(glide), propagateMinConstraints = true) { card(columns[i], task) }
            }
        },
    ) { measurables, constraints -> measure(measurables.groupBy { it.layoutId as Slot }, constraints) }
}
