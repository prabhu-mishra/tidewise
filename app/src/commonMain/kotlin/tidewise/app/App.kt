package tidewise.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import tidewise.core.Task
import tidewise.core.ThemeChoice
import tidewise.core.newId

enum class Screen(val title: String, val key: Key) {
    TODAY("Today", Key.One), WEEK("Week", Key.Two), PATTERNS("Patterns", Key.Three), SETTINGS("Settings", Key.Four)
}

@Composable
fun App(model: AppModel, backups: Backups) {
    var screen by remember { mutableStateOf(Screen.TODAY) }
    var editing by remember { mutableStateOf<Pair<Task, Boolean>?>(null) }
    var addNow by remember { mutableStateOf(0) }
    val quickAdd = remember { FocusRequester() }
    val settings = model.state.settings
    val dark = when (settings.theme) {
        ThemeChoice.SYSTEM -> isSystemInDarkTheme()
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
    }
    val energy by animateFloatAsState(
        model.state.energyOn(model.today).toFloat(), if (settings.reducedMotion) snap() else tween(280),
    )
    LaunchedEffect(addNow) { if (addNow > 0) quickAdd.requestFocus() }

    TideTheme(energy, dark) {
        Surface(
            Modifier.fillMaxSize().onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || !event.isCtrlPressed) return@onPreviewKeyEvent false
                val target = Screen.entries.firstOrNull { it.key == event.key }
                when {
                    target != null -> screen = target
                    event.key == Key.N -> { screen = Screen.TODAY; addNow++ }
                    else -> return@onPreviewKeyEvent false
                }
                true
            },
            color = MaterialTheme.colorScheme.background,
        ) {
            Box {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).fillMaxWidth().padding(horizontal = 32.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(Modifier.widthIn(max = 1480.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Tidewise", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                            Screen.entries.forEach { FilterChip(screen == it, { screen = it }, { Text(it.title) }) }
                        }
                        when (screen) {
                            Screen.TODAY -> TodayScreen(model, energy, quickAdd) { editing = it to false }
                            Screen.WEEK -> WeekScreen(model, { editing = it to false }) { editing = Task(newId(), "", it) to true }
                            Screen.PATTERNS -> PatternsScreen(model, dark)
                            Screen.SETTINGS -> SettingsScreen(model, backups)
                        }
                    }
                }
                model.note?.let { note ->
                    LaunchedEffect(note) { delay(8000); if (model.note === note) model.note = null }
                    Snackbar(
                        Modifier.align(Alignment.BottomCenter).padding(20.dp).widthIn(max = 560.dp),
                        action = { TextButton({ if (note.before != null) model.undo() else model.note = null }) {
                            Text(if (note.before != null) "Undo" else "OK", color = MaterialTheme.colorScheme.inversePrimary)
                        } },
                    ) { Text(note.text) }
                }
            }
        }
        editing?.let { (task, isNew) ->
            TaskEditor(
                task, isNew, model.today,
                onSave = { model.save(it); editing = null },
                onDelete = { model.delete(task); editing = null },
                onSkip = { model.skip(task); editing = null },
                onClose = { editing = null },
            )
        }
    }
}
