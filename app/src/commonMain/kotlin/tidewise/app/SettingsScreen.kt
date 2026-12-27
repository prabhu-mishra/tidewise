package tidewise.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDateTime
import tidewise.core.Ambience
import tidewise.core.Care
import tidewise.core.REMIND_CHOICES
import tidewise.core.ThemeChoice
import tidewise.core.Water

/** What only the operating system can do. */
interface Computer {
    val place: String
    fun export()
    fun import()

    /** False when reminders have no way to reach the user. */
    val canRemind: Boolean get() = true
    fun tell(title: String, text: String) = Unit

    fun time(): LocalDateTime
    fun millis(): Long
    fun play(ambience: Ambience) = Unit
    fun drop() = Unit

    /** Null when starting at login is not possible here. */
    val startsAtLogin: Boolean? get() = null
    fun startAtLogin(on: Boolean) = Unit
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(model: AppModel, computer: Computer, dark: Boolean) {
    val settings = model.state.settings
    Column(Modifier.widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        Panel("Look") {
            FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Water.entries.forEach { water -> Swatch(water, settings.water == water, dark) { model.settings { it.copy(water = water) } } }
            }
            Segments(
                listOf(ThemeChoice.SYSTEM to "Match system", ThemeChoice.LIGHT to "Light", ThemeChoice.DARK to "Dark"),
                settings.theme, { choice -> model.settings { it.copy(theme = choice) } },
            )
            Option("Glass", "Frosted panels with the sea behind them.", settings.glass) { on -> model.settings { it.copy(glass = on) } }
            Option("Sky follows the clock", "Sunrise, day, sunset and stars on Today. Off keeps it at midday.", settings.skyFollowsClock) { on -> model.settings { it.copy(skyFollowsClock = on) } }
            Option("Reduce motion", if (model.desktopStill) "On, because your desktop asks for it." else "Stops the water, the rings and the gliding cards.", model.still, enabled = !model.desktopStill) { on -> model.settings { it.copy(reducedMotion = on) } }
        }
        Panel("How much fits in a day") {
            Budget("Mid tide", settings.mediumBudget) { value -> model.settings { it.copy(mediumBudget = value) } }
            Budget("Low tide", settings.lowBudget) { value -> model.settings { it.copy(lowBudget = value) } }
            Text("Appointments always stay, even when they go over.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Panel("On your day") {
            listOf(
                Triple(Care.WATER, "Water", "Count cups. The otter drinks with you."), Triple(Care.SLEEP, "Sleep", "Offers a tide that suits the night you had."),
                Triple(Care.MOOD, "Mood", "Shown next to your energy in Logbook."), Triple(Care.MOVEMENT, "Movement", "Minutes walked, stretched or trained."),
            ).forEach { (care, name, help) ->
                Option(name, help, care in settings.care) { on -> model.settings { it.copy(care = if (on) it.care + care else it.care - care) } }
            }
            Option("Drop sound", "A small splash when you finish a task.", settings.dropSound) { on ->
                model.settings { it.copy(dropSound = on) }
                if (on) computer.drop()
            }
        }
        Panel("Reminders") {
            if (computer.canRemind) {
                Option("Remind me before timed tasks", "Closing the window keeps Tidewise in the tray, so it can still remind you.", settings.reminders) { on ->
                    model.settings { it.copy(reminders = on) }
                }
                if (settings.reminders) Segments(
                    REMIND_CHOICES.map { it to if (it == 0) "At the start" else "$it min" },
                    settings.remindBefore, { choice -> model.settings { it.copy(remindBefore = choice) } },
                )
            } else Text("This desktop does not accept notifications, so Tidewise cannot remind you.", style = MaterialTheme.typography.bodyMedium)
            computer.startsAtLogin?.let { on ->
                Option("Start at login", "Tidewise waits in the tray.", on, onChange = computer::startAtLogin)
            }
        }
        Panel("Your data") {
            Text("Everything stays on this computer, in ${computer.place}.", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Action("Save a backup", computer::export)
                Action("Open a backup", computer::import)
            }
            Text("Ctrl+N adds a task. Ctrl+1 to Ctrl+5 switch screens.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A small pool showing the theme's low, middle and high water. */
@Composable
private fun Swatch(water: Water, on: Boolean, dark: Boolean, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    val looks = remember(water, dark) { listOf(100f, 50f, 0f).map { lookFor(water, it, dark) } }
    Column(
        Modifier.selectable(on, null, touch(shape), role = Role.RadioButton, onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(
            Modifier.size(112.dp, 72.dp).clip(shape)
                .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, shape),
        ) {
            drawRect(looks.first().scheme.background)
            looks.forEachIndexed { i, look -> wave(size.height * (0.26f + 0.25f * i), 4.dp.toPx(), 1.2f * i, look.scheme.primary) }
        }
        Text(water.label(), style = MaterialTheme.typography.bodySmall, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun Option(name: String, help: String, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, null, touch(MaterialTheme.shapes.small), enabled, role = Role.Switch, onValueChange = onChange).padding(8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(name)
        Text(help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(on, onCheckedChange = null, enabled = enabled)
}

@Composable
private fun Budget(name: String, minutes: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f))
        Action("−", { onChange(minutes - 15) }, Modifier.semantics { contentDescription = "$name: less" }, enabled = minutes > 15)
        Text(minutesLabel(minutes), Modifier.width(96.dp), textAlign = TextAlign.Center)
        Action("+", { onChange(minutes + 15) }, Modifier.semantics { contentDescription = "$name: more" }, enabled = minutes < 600)
    }
}
