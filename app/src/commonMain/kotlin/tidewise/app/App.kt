package tidewise.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import tidewise.core.Task
import tidewise.core.ThemeChoice
import tidewise.core.Water
import tidewise.core.gifts
import tidewise.core.newId

enum class Screen(val title: String, val key: Key) {
    TODAY("Today", Key.One), WEEK("Week", Key.Two), VOYAGE("Voyage", Key.Three), PATTERNS("Patterns", Key.Four), SETTINGS("Settings", Key.Five)
}

private data class Change(val from: Pair<Water, Boolean>, val to: Pair<Water, Boolean>, val part: Float)

/** The current colours, blending when the theme changes. */
@Composable
private fun rememberLook(water: Water, dark: Boolean, energy: Float, still: Boolean): Look {
    val target = water to dark
    var change by remember { mutableStateOf(Change(target, target, 1f)) }
    LaunchedEffect(target) {
        val from = change.to
        if (from == target) return@LaunchedEffect
        if (still) change = Change(target, target, 1f)
        else Animatable(0f).animateTo(1f, tween(420)) { change = Change(from, target, value) }
    }
    val (from, to, part) = change
    val now = lookFor(to.first, energy, to.second)
    return if (part >= 1f) now else blend(lookFor(from.first, energy, from.second), now, part)
}

/** The colours of the current tide and theme. */
@Composable
private fun Themed(model: AppModel, content: @Composable (energy: Float, dark: Boolean) -> Unit) {
    val settings = model.state.settings
    val dark = when (settings.theme) {
        ThemeChoice.SYSTEM -> isSystemInDarkTheme()
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
    } || model.night != null
    val energy by animateFloatAsState(
        model.state.energyOn(model.today).toFloat(), if (settings.reducedMotion) snap() else tween(280),
    )
    // The night always has the calm colours of low tide.
    TideTheme(rememberLook(settings.water, dark, if (model.night == null) energy else 0f, settings.reducedMotion), settings.reducedMotion) {
        val gifts = remember(model.state.sailed, model.state.wearing) { model.state.gifts() }
        CompositionLocalProvider(LocalGifts provides gifts) { content(energy, dark) }
    }
}

/** A small window with only the quick add field. */
@Composable
fun QuickAddWindow(model: AppModel, onClose: () -> Unit) = Themed(model) { _, _ ->
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Surface(
        Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            (event.type == KeyEventType.KeyDown && event.key == Key.Escape).also { if (it) onClose() }
        },
        color = MaterialTheme.colorScheme.background,
    ) { Box(Modifier.padding(12.dp), Alignment.Center) { QuickAdd(model, focus, onAdded = onClose) } }
}

@Composable
fun App(model: AppModel, computer: Computer) {
    var screen by remember { mutableStateOf(Screen.TODAY) }
    var editing by remember { mutableStateOf<Pair<Task, Boolean>?>(null) }
    var emptying by remember { mutableStateOf(false) }
    var addNow by remember { mutableStateOf(0) }
    val quickAdd = remember { FocusRequester() }
    LaunchedEffect(addNow) { if (addNow > 0) quickAdd.requestFocus() }

    LaunchedEffect(model.settling) {
        if (model.settling.isNotEmpty()) { delay(750); model.settle() }
    }
    LaunchedEffect(model.finished) { if (model.finished > 0 && model.state.settings.dropSound) computer.drop() }
    val settings = model.state.settings
    Themed(model) { energy, dark ->
        model.night?.let { since ->
            val keys = remember { FocusRequester() }
            LaunchedEffect(Unit) { keys.requestFocus() }
            Surface(Modifier.fillMaxSize().onPreviewKeyEvent { event -> (event.type == KeyEventType.KeyDown).also { if (it) model.wake() } }.focusRequester(keys).focusable()) {
                NightScreen(model, since)
            }
            return@Themed
        }
        if (model.focusOpen || model.focus != null) {
            Surface(Modifier.fillMaxSize()) { FocusScreen(model, computer) }
            return@Themed
        }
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
            Sea(energy, settings.glass) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).fillMaxWidth().padding(horizontal = 32.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(Modifier.widthIn(max = 1480.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        // In a narrow window the tabs go below the name.
                        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                            Text("Tidewise", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, softWrap = false)
                            Segments(Screen.entries.map { it to it.title }, screen, { screen = it }, role = Role.Tab)
                        }
                        when (screen) {
                            Screen.TODAY -> TodayScreen(model, energy, quickAdd, computer::time, { emptying = true }) { editing = it to false }
                            Screen.WEEK -> WeekScreen(model, { editing = it to false }) { editing = Task(newId(), "", it) to true }
                            Screen.VOYAGE -> VoyageScreen(model)
                            Screen.PATTERNS -> PatternsScreen(model, dark)
                            Screen.SETTINGS -> SettingsScreen(model, computer, dark)
                        }
                    }
                }
                model.note?.let { note ->
                    LaunchedEffect(note) { delay(8000); if (model.note === note) model.note = null }
                    Snackbar(
                        Modifier.align(Alignment.BottomCenter).padding(20.dp).widthIn(max = 560.dp),
                        action = {
                            val undo = note.before != null
                            Text(if (undo) "Undo" else "OK", color = MaterialTheme.colorScheme.inversePrimary, style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.clickable(null, touch(CircleShape, MaterialTheme.colorScheme.inversePrimary), role = Role.Button) {
                                    if (undo) model.undo() else model.note = null
                                }.padding(horizontal = 16.dp, vertical = 10.dp))
                        },
                    ) { Text(note.text) }
                }
            }
        }
        if (emptying) EmptyHead(model.today, { model.addAll(it); emptying = false }) { emptying = false }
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
