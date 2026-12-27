package tidewise.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.delay
import tidewise.core.Design
import tidewise.core.Found
import tidewise.core.FoundKind
import tidewise.core.Place
import tidewise.core.Task
import tidewise.core.ThemeChoice
import tidewise.core.Water
import tidewise.core.find
import tidewise.core.gifts
import tidewise.core.newId

/** A screen with a [place] can be turned off in Settings. */
enum class Screen(val title: String, val key: Key, val icon: Icon, val place: Place? = null) {
    TODAY("Today", Key.One, Icon.TODAY), MY_DAY("My day", Key.Two, Icon.MY_DAY, Place.MY_DAY), CALENDAR("Calendar", Key.Three, Icon.CALENDAR, Place.WEEK), NOTES("Notes", Key.Four, Icon.NOTES, Place.NOTES),
    VOYAGE("Voyage", Key.Five, Icon.VOYAGE, Place.VOYAGE), LOGBOOK("Logbook", Key.Six, Icon.LOGBOOK, Place.LOGBOOK), HOME("Home", Key.Seven, Icon.HOUSE, Place.HOME),
    SETTINGS("Settings", Key.Eight, Icon.SETTINGS)
}

private data class Change(val from: Pair<Water, Boolean>, val to: Pair<Water, Boolean>, val part: Float)

/** Text and cards never get wider than this in total. */
private val WIDEST = 1480.dp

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

/** Tells the glass where the pointer is. */
private fun Modifier.follow(light: Light, on: Boolean): Modifier = pointerInput(on) {
    light.pointer = Offset.Unspecified
    if (on) awaitPointerEventScope {
        // A finger leaves no glint behind.
        var last = 0L
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.first()
            // A mouse can report far more often than the glint has to move.
            if (event.type == PointerEventType.Exit || change.type == PointerType.Touch) light.pointer = Offset.Unspecified
            else if (change.uptimeMillis - last >= 30) { last = change.uptimeMillis; light.pointer = change.position }
        }
    }
}

/** The colours of the current tide and theme. */
@Composable
private fun Themed(model: AppModel, touch: Boolean = false, content: @Composable (energy: Float, dark: Boolean) -> Unit) {
    val settings = model.state.settings
    val dark = when (settings.theme) {
        ThemeChoice.SYSTEM -> isSystemInDarkTheme()
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
    } || model.night != null
    val energy by animateFloatAsState(
        model.state.energyOn(model.today).toFloat(), if (model.still) snap() else tween(280),
    )
    // The night always has the calm colours of low tide.
    val tide = if (model.night == null) energy else 0f
    val plain = rememberLook(settings.water, dark, tide, model.still)
    val page = remember(plain, settings.design) { plain.madeOf(settings.design, settings.water, dark) }
    val looks = Looks(page, (if (dark) plain else rememberLook(settings.water, true, tide, model.still)).onWater(), remember(settings.water, dark) { depths(settings.water, dark) }, surfaceOf(settings.water, dark), dark)
    val light = remember { Light() }
    val density = LocalDensity.current.let { Density(it.density, it.fontScale * settings.textSize.percent / 100f) }
    if (settings.design == Design.GLASS) LaunchedEffect(light.room, density) { light.beams = beams(light.room, density) }
    TideTheme(page, model.still, settings.design, settings.corners, settings.letters) {
        val gifts = remember(model.state.sailed, model.state.wearing) { model.state.gifts() }
        CompositionLocalProvider(LocalGifts provides gifts, LocalLooks provides looks, LocalLight provides light, LocalTouch provides touch, LocalDensity provides density) {
            Box(Modifier.fillMaxSize().onSizeChanged { light.room = it.toSize() }.follow(light, settings.design == Design.GLASS && !model.still), propagateMinConstraints = true) { content(energy, dark) }
        }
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

private val TAB_SIDE = 13.dp

/** The space at the sides of each tab, and whether all names fit. In a narrow window only the chosen one shows its name. */
private class TabRoom(val named: Boolean, val side: Dp)

@Composable
private fun roomForTabs(screens: List<Screen>, width: Dp): TabRoom {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    val names = remember(screens, style, density) { with(density) { screens.map { measurer.measure(it.title, style).size.width.toDp() + ICON_GAP } } }
    val icons = with(density) { 20.sp.toDp() } * screens.size + 9.dp
    val named = width >= names.fold(icons + TAB_SIDE * 2 * screens.size) { all, one -> all + one }
    // The widest name counts, so the tabs keep their size when another one is chosen.
    // A little is left over, so rounding never sends the last tab to a second line.
    return TabRoom(named, if (named) TAB_SIDE else ((width - icons - names.max() - 14.dp) / (2 * screens.size)).coerceIn(3.dp, 11.dp))
}

@Composable
fun App(model: AppModel, computer: Computer, start: Screen = Screen.TODAY) {
    var screen by remember { mutableStateOf(start) }
    var editing by remember { mutableStateOf<Pair<Task, Boolean>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<Found?>(null) }
    var emptying by remember { mutableStateOf(false) }
    var addNow by remember { mutableStateOf(0) }
    val quickAdd = remember { FocusRequester() }
    // Without this, keys such as Ctrl+2 do nothing until something has been pressed.
    val whole = remember { FocusRequester() }
    LaunchedEffect(screen, model.night == null, model.focusOpen || model.focus != null) { runCatching { whole.requestFocus() } }
    LaunchedEffect(addNow) { if (addNow > 0) quickAdd.requestFocus() }

    LaunchedEffect(model.settling) {
        if (model.settling.isNotEmpty()) { delay(750); model.settle() }
    }
    LaunchedEffect(model.finished) { if (model.finished > 0 && model.state.settings.dropSound) computer.drop() }
    val settings = model.state.settings
    val screens = Screen.entries.filter { it.place == null || it.place in settings.places }
    val night = model.night != null
    val focusing = model.focusOpen || model.focus != null
    // Later ones go first.
    computer.Back(screen != Screen.TODAY) { screen = Screen.TODAY }
    computer.Back(screen == Screen.NOTES && model.memo != null) { model.openMemo(null) }
    computer.Back(model.breathing) { model.breathing = false }
    computer.Back(model.focusOpen && model.focus == null) { model.focusOpen = false }
    computer.Back(night) { model.wake() }
    Themed(model, computer.touch) { energy, dark ->
        model.night?.let { since ->
            val keys = remember { FocusRequester() }
            LaunchedEffect(Unit) { keys.requestFocus() }
            Surface(Modifier.fillMaxSize().onPreviewKeyEvent { event -> (event.type == KeyEventType.KeyDown).also { if (it) model.wake() } }.focusRequester(keys).focusable()) {
                computer.Bars(Color.White, Color.White)
                NightScreen(model, since)
            }
            return@Themed
        }
        if (focusing) {
            computer.Bars(MaterialTheme.colorScheme.onBackground, MaterialTheme.colorScheme.onPrimary)
            Surface(Modifier.fillMaxSize()) { FocusScreen(model, computer) }
            return@Themed
        }
        Surface(
            Modifier.fillMaxSize().onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape && model.breathing) { model.breathing = false; return@onPreviewKeyEvent true }
                if (event.type != KeyEventType.KeyDown || !event.isCtrlPressed) return@onPreviewKeyEvent false
                val target = screens.firstOrNull { it.key == event.key }
                when {
                    target != null -> screen = target
                    event.key == Key.F -> searching = true
                    event.key == Key.N -> { screen = Screen.TODAY; addNow++ }
                    else -> return@onPreviewKeyEvent false
                }
                true
            }.focusRequester(whole).focusTarget(),
            color = MaterialTheme.colorScheme.background,
        ) {
            BoxWithConstraints {
                val density = LocalDensity.current
                val space = WindowInsets.safeDrawing.asPaddingValues()
                val typing = WindowInsets.ime.getBottom(density) > 0
                val above = space.calculateTopPadding()
                // On a narrow screen for fingers the tabs are at the lower edge, and make room for the keyboard.
                val bar = computer.touch && maxWidth < 600.dp
                val below = if (bar && !typing) space.calculateBottomPadding() + TAB_BAR else space.calculateBottomPadding()
                val beside = Modifier.padding(start = space.calculateStartPadding(LocalLayoutDirection.current), end = space.calculateEndPadding(LocalLayoutDirection.current))
                // The name and the tabs. In a narrow window the tabs go below the name.
                val todayScroll = remember(screen) { ScrollState(0) }
                val gone by remember(todayScroll, density) { derivedStateOf { todayScroll.value > with(density) { 180.dp.toPx() } } }
                val wetInk = LocalLooks.current.water.scheme.onSurface
                val top: @Composable (Color) -> Unit = { ink ->
                    computer.Bars(if (gone && screen == Screen.TODAY) wetInk else ink, if (bar || screen == Screen.TODAY) wetInk else MaterialTheme.colorScheme.onBackground)
                    BoxWithConstraints {
                        val room = roomForTabs(screens, maxWidth)
                        val named = room.named
                        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                            Row(if (bar) Modifier.fillMaxWidth() else Modifier, if (bar) Arrangement.SpaceBetween else Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                                Text("Tidewise", style = MaterialTheme.typography.titleLarge, color = ink, softWrap = false)
                                Box(Modifier.clickable(null, touch(MaterialTheme.shapes.control), role = Role.Button) { searching = true }.semantics { contentDescription = "Search" }.padding(if (computer.touch) 10.dp else 7.dp)) { Glyph(Icon.SEARCH, ink = ink) }
                            }
                            if (bar) return@FlowRow
                            val tabs = @Composable { back: Modifier -> Segments(screens.map { it to it.title }, screen, { screen = it }, back, role = Role.Tab, side = room.side, icon = { it.icon }, onlyIcon = { !named && it != screen }) }
                            if (screen == Screen.TODAY) OnWater { tabs(Modifier.background(LocalLooks.current.depths.first(), MaterialTheme.shapes.control)) } else tabs(Modifier)
                        }
                    }
                }
                Sea(energy, shining = screen != Screen.TODAY) {
                    if (screen == Screen.TODAY) BoxWithConstraints {
                        val room = maxHeight
                        val side = maxOf(if (maxWidth < 640.dp) 16.dp else 32.dp, (maxWidth - WIDEST) / 2)
                        val scroll = todayScroll
                        Box(Modifier.fillMaxSize().background(LocalLooks.current.depths.last()).imePadding().verticalScroll(scroll).then(beside)) {
                            TodayScreen(model, energy, quickAdd, computer::time, room, side, above, if (typing) 0.dp else below, !bar, { emptying = true }, { editing = it to false }, { model.day = model.today; screen = Screen.MY_DAY }, top)
                        }
                        // Once the sky is gone, words must not run through the clock of the device.
                        if (above > 0.dp) {
                            val water = LocalLooks.current.depths.first()
                            Canvas(Modifier.fillMaxWidth().height(above)) { drawRect(water, alpha = ((scroll.value - 150.dp.toPx()) / 60.dp.toPx()).coerceIn(0f, 0.94f)) }
                        }
                    } else BoxWithConstraints(Modifier.padding(top = above).imePadding().then(beside)) {
                        val side = if (maxWidth < 640.dp) 16.dp else 32.dp
                        val under = if (typing) 0.dp else below
                        val room = maxHeight - under
                        val scroll = rememberScrollState()
                        Column(
                            Modifier.verticalScroll(scroll).fillMaxWidth().padding(horizontal = side, vertical = if (bar) 8.dp else 20.dp).padding(bottom = under),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Column(Modifier.widthIn(max = WIDEST).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (bar) 12.dp else 20.dp)) {
                                top(MaterialTheme.colorScheme.onBackground)
                                when (screen) {
                                    Screen.TODAY -> Unit
                                    Screen.MY_DAY -> MyDayScreen(model, computer, { editing = it to false }) { editing = Task(newId(), "", it) to true }
                                    Screen.CALENDAR -> CalendarScreen(model, { editing = it to false }) { editing = Task(newId(), "", it) to true }
                                    Screen.NOTES -> NotesScreen(model, computer::time, room - 20.dp, scroll)
                                    Screen.VOYAGE -> VoyageScreen(model)
                                    Screen.LOGBOOK -> PatternsScreen(model, dark)
                                    Screen.HOME -> HomeScreen(model)
                                    Screen.SETTINGS -> SettingsScreen(model, computer, dark)
                                }
                            }
                        }
                    }
                    if (bar && !typing) TabBar(screens, screen, space.calculateBottomPadding(), Modifier.align(Alignment.BottomCenter)) { screen = it }
                    model.note?.let { note ->
                        LaunchedEffect(note) { delay(8000); if (model.note === note) model.note = null }
                        Snackbar(
                            Modifier.align(Alignment.BottomCenter).padding(bottom = below).padding(if (bar) 12.dp else 20.dp).widthIn(max = 560.dp), shape = MaterialTheme.shapes.medium,
                            action = {
                                val undo = note.before != null
                                Text(if (undo) "Undo" else "OK", color = MaterialTheme.colorScheme.inversePrimary, style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.clickable(null, touch(MaterialTheme.shapes.control, MaterialTheme.colorScheme.inversePrimary), role = Role.Button) {
                                        if (undo) model.undo() else model.note = null
                                    }.padding(horizontal = 16.dp, vertical = 10.dp))
                            },
                        ) { Text(note.text) }
                    }
                }
            }
        }
        if (searching) SearchSheet(model, { searching = false }) { one ->
            searching = false
            when (one.kind) {
                FoundKind.TASK, FoundKind.FINISHED -> editing = model.state.find(one.id)?.let { it to false }
                FoundKind.NOTE -> { model.openMemo(one.id); screen = Screen.NOTES }
                FoundKind.SHOPPING -> screen = Screen.HOME
                else -> found = one
            }
        }
        found?.let { (kind, id) ->
            val close = { found = null }
            val state = model.state
            when (kind) {
                FoundKind.BIRTHDAY -> state.birthdays.firstOrNull { it.id == id }?.let { BirthdaySheet(it, model, isNew = false, close) }
                FoundKind.BILL -> state.bills.firstOrNull { it.id == id }?.let { BillSheet(it, model, isNew = false, close) }
                FoundKind.SPENDING -> state.spending.firstOrNull { it.id == id }?.let { SpendSheet(it, model, close) }
                FoundKind.HABIT -> state.habits.firstOrNull { it.id == id }?.let { HabitSheet(it, model, isNew = false, close) }
                FoundKind.MEDICINE -> state.medicines.firstOrNull { it.id == id }?.let { MedicineSheet(it, model, isNew = false, close) }
                else -> Unit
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
