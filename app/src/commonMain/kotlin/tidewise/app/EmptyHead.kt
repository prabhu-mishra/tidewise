package tidewise.app

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import tidewise.core.Task
import tidewise.core.readTasks

/** Many lines at once. Shows what they become before anything is saved. */
@Composable
fun EmptyHead(today: LocalDate, onAdd: (List<Task>) -> Unit, onClose: () -> Unit) = Sheet(onClose) {
    var text by remember { mutableStateOf("") }
    val tasks = remember(text, today) { readTasks(text, today) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    Text("Add a whole list", style = MaterialTheme.typography.headlineMedium)
    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().height(190.dp).focusRequester(first), shape = MaterialTheme.shapes.medium, placeholder = { Text("One thing on each line. Order does not matter.") })
    tasks.forEach { task ->
        Text("${task.title}: ${task.reading(today)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        Action("Cancel", onClose, weight = Weight.QUIET)
        Action(when (tasks.size) { 0 -> "Add"; 1 -> "Add 1 task"; else -> "Add ${tasks.size} tasks" }, { onAdd(tasks) }, enabled = tasks.isNotEmpty(), weight = Weight.STRONG)
    }
}
