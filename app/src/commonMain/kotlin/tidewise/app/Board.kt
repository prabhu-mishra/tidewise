package tidewise.app

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateBounds
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import tidewise.core.Task

data class Column(val date: LocalDate, val tasks: List<Task>)

private sealed interface Slot {
    data class Panel(val column: Int) : Slot
    data class Header(val column: Int) : Slot
    data class Footer(val column: Int) : Slot
    data class Card(val column: Int) : Slot
}

/**
 * Days side by side. All cards share one parent, so a card can glide to another day.
 * [rows] gives the columns in each row with their relative widths, for a width in dp.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Board(
    columns: List<Column>,
    rows: (Float) -> List<List<Pair<Int, Float>>>,
    gliding: Boolean,
    header: @Composable (Column) -> Unit,
    footer: @Composable (Column) -> Unit,
    card: @Composable (Column, Task) -> Unit,
    modifier: Modifier = Modifier,
) {
    val panel = MaterialTheme.colorScheme.surfaceContainer
    val shape = MaterialTheme.shapes.large
    LookaheadScope {
        val scope = this
        Layout(
            modifier = modifier,
            content = {
                columns.forEachIndexed { i, _ -> Box(Modifier.layoutId(Slot.Panel(i)).background(panel, shape)) }
                columns.forEachIndexed { i, column ->
                    key("header", i) { Box(Modifier.layoutId(Slot.Header(i))) { header(column) } }
                    column.tasks.forEach { task ->
                        key(task.id) {
                            val glide = if (gliding) Modifier.animateBounds(scope, boundsTransform = { _, _ ->
                                spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
                            }) else Modifier
                            Box(Modifier.layoutId(Slot.Card(i)).then(glide), propagateMinConstraints = true) { card(column, task) }
                        }
                    }
                    key("footer", i) { Box(Modifier.layoutId(Slot.Footer(i)), propagateMinConstraints = true) { footer(column) } }
                }
            },
        ) { measurables, constraints ->
            val gap = 12.dp.roundToPx()
            val inset = 12.dp.roundToPx()
            val between = 8.dp.roundToPx()
            val width = constraints.maxWidth
            val bySlot = measurables.groupBy { it.layoutId as Slot }
            val placed = mutableListOf<Triple<Placeable, Int, Int>>()
            var top = 0
            for (row in rows(width.toDp().value)) {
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
    }
}
