package tidewise.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tidewise.core.Task

/** [waiting] marks a task from today that is only suggested for this day. */
@Composable
fun TaskCard(task: Task, waiting: Boolean, onToggle: () -> Unit, onOpen: () -> Unit, onKeep: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.medium,
        color = when {
            waiting -> colors.surfaceContainer
            task.important && !task.done -> colors.primaryContainer
            else -> colors.surfaceContainerHigh
        },
        border = if (waiting) BorderStroke(1.5.dp, colors.primary) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp)) {
            Tick(task, onToggle)
            Column(Modifier.padding(top = 5.dp, bottom = 5.dp).weight(1f)) {
                Text(
                    task.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                    textDecoration = TextDecoration.LineThrough.takeIf { task.done },
                    color = if (task.done) colors.onSurfaceVariant else colors.onSurface,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
                Text(if (waiting) "from today · ${minutesLabel(task.minutes)}" else task.details(),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                if (waiting) TextButton(onKeep, Modifier.heightIn(min = 32.dp), contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)) {
                    Text("Keep today")
                }
            }
        }
    }
}

@Composable
private fun Tick(task: Task, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(40.dp).clip(CircleShape)
            .toggleable(task.done, role = Role.Checkbox) { onToggle() }
            .semantics { contentDescription = "Done: ${task.title}" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp)) {
            if (task.done) {
                drawCircle(colors.primary)
                val line = 2.2.dp.toPx()
                val turn = Offset(size.width * .44f, size.height * .67f)
                drawLine(colors.onPrimary, Offset(size.width * .29f, size.height * .52f), turn, line, StrokeCap.Round)
                drawLine(colors.onPrimary, turn, Offset(size.width * .71f, size.height * .36f), line, StrokeCap.Round)
            } else drawCircle(colors.outline, radius = size.width / 2 - 1.dp.toPx(), style = Stroke(1.8.dp.toPx()))
        }
    }
}
