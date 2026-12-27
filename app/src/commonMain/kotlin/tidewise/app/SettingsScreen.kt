package tidewise.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import tidewise.core.ThemeChoice

/** What only the operating system can do. */
interface Backups {
    val place: String
    fun export()
    fun import()
}

@Composable
fun SettingsScreen(model: AppModel, backups: Backups) {
    val settings = model.state.settings
    Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        Panel("Look") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ThemeChoice.SYSTEM to "Match system", ThemeChoice.LIGHT to "Light", ThemeChoice.DARK to "Dark").forEach { (choice, name) ->
                    FilterChip(settings.theme == choice, { model.settings { it.copy(theme = choice) } }, { Text(name) })
                }
            }
            Row(
                Modifier.fillMaxWidth().toggleable(settings.reducedMotion, role = Role.Switch) { on -> model.settings { it.copy(reducedMotion = on) } },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Reduce motion")
                    Text("Stops the water and the gliding cards.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(settings.reducedMotion, onCheckedChange = null)
            }
        }
        Panel("How much fits in a day") {
            Budget("Half tide", settings.mediumBudget) { value -> model.settings { it.copy(mediumBudget = value) } }
            Budget("Low tide", settings.lowBudget) { value -> model.settings { it.copy(lowBudget = value) } }
            Text("Appointments always stay, even when they go over.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Panel("Your data") {
            Text("Everything stays on this computer, in ${backups.place}.", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(backups::export) { Text("Save a backup") }
                OutlinedButton(backups::import) { Text("Open a backup") }
            }
        }
        Text("Ctrl+N adds a task. Ctrl+1 to Ctrl+4 switch screens.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Budget(name: String, minutes: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f))
        OutlinedButton({ onChange(minutes - 15) }, Modifier.semantics { contentDescription = "$name: less" }, enabled = minutes > 15) { Text("−") }
        Text(minutesLabel(minutes), Modifier.width(96.dp), textAlign = TextAlign.Center)
        OutlinedButton({ onChange(minutes + 15) }, Modifier.semantics { contentDescription = "$name: more" }, enabled = minutes < 600) { Text("+") }
    }
}
