package tidewise.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.datetime.LocalDateTime
import tidewise.core.Ambience
import tidewise.core.Care
import tidewise.core.Corners
import tidewise.core.DayPart
import tidewise.core.Design
import tidewise.core.HomePart
import tidewise.core.Letters
import tidewise.core.Place
import tidewise.core.REMIND_CHOICES
import tidewise.core.TextSize
import tidewise.core.ThemeChoice
import tidewise.core.Water
import tidewise.core.showsMedicine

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

    /** True on phones and tablets. */
    val touch: Boolean get() = false

    /** Asks for what is missing when [canRemind] is false,. */
    fun allowReminders() = Unit

    /** The words of the device lie over the app, so they need the same [top] and [bottom] ink. */
    @Composable
    fun Bars(top: Color, bottom: Color) = Unit

    /** Does [go] instead of leaving, when the device has a way to go back. */
    @Composable
    fun Back(on: Boolean, go: () -> Unit) = Unit

    /** False while the window is closed or put away. */
    fun isSeen(): Boolean = true

    /** Null when starting at login is not possible here. */
    val startsAtLogin: Boolean? get() = null
    fun startAtLogin(on: Boolean) = Unit
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(model: AppModel, computer: Computer, dark: Boolean) {
    val settings = model.state.settings
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageTitle("Settings")
        val left = @Composable {
            Panel("Look", Icon.DROP) {
                BoxWithConstraints {
                    // Five in a row, or three when there is less room.
                    val width = if (maxWidth < 640.dp) minOf(112.dp, (maxWidth - 20.dp) / 3 - 9.dp) else 112.dp
                    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), maxItemsInEachRow = if (maxWidth < 640.dp) 3 else 5) {
                        Water.entries.forEach { water -> Swatch(water, settings.water == water, dark, width) { model.settings { it.copy(water = water) } } }
                    }
                }
                Segments(
                    listOf(ThemeChoice.SYSTEM to "Match system", ThemeChoice.LIGHT to "Light", ThemeChoice.DARK to "Dark"),
                    settings.theme, { choice -> model.settings { it.copy(theme = choice) } },
                )
                BoxWithConstraints {
                    // Always beside each other, so they are easy to compare.
                    val gap = if (maxWidth < 560.dp) 2.dp else 14.dp
                    val width = minOf(172.dp, (maxWidth - gap * 2) / 3 - 12.dp)
                    Row(Modifier.selectableGroup(), Arrangement.spacedBy(gap)) {
                        Design.entries.forEach { design -> Sample(design, settings.corners, settings.design == design, width) { model.settings { it.copy(design = design) } } }
                    }
                }
                Text("Corners")
                Segments(
                    listOf(Corners.MATCH to "Match the design", Corners.SLIGHT to "Slightly round", Corners.ROUND to "Round", Corners.FULL to "Fully round"),
                    settings.corners, { choice -> model.settings { it.copy(corners = choice) } },
                )
                Option("Sky follows the clock", "Sunrise, day, sunset and stars on Today. Off keeps it at midday.", settings.skyFollowsClock) { on -> model.settings { it.copy(skyFollowsClock = on) } }
                Option("Reduce motion", if (model.desktopStill) if (computer.touch) "On, because your device asks for it." else "On, because your desktop asks for it." else "Stops the water, the rings and the gliding cards.", model.still, enabled = !model.desktopStill) { on -> model.settings { it.copy(reducedMotion = on) } }
            }
            Panel("Letters", Icon.LETTERS) {
                FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Letters.entries.forEach { letters -> LetterSample(letters, settings.letters == letters) { model.settings { it.copy(letters = letters) } } }
                }
                Text("Size")
                Segments(
                    listOf(TextSize.SMALL to "Small", TextSize.NORMAL to "Normal", TextSize.LARGE to "Large", TextSize.HUGE to "Extra large"),
                    settings.textSize, { choice -> model.settings { it.copy(textSize = choice) } },
                )
            }
            Panel("How much fits in a day", Icon.CUP) {
                Budget("Mid tide", settings.mediumBudget) { value -> model.settings { it.copy(mediumBudget = value) } }
                Budget("Low tide", settings.lowBudget) { value -> model.settings { it.copy(lowBudget = value) } }
                Text("Appointments always stay, even when they go over.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Panel("Reminders", Icon.BELL) {
                if (computer.canRemind) {
                    Option("Remind me before timed tasks", if (computer.touch) "Also while Tidewise is closed." else "Closing the window keeps Tidewise in the tray, so it can still remind you.", settings.reminders) { on ->
                        model.settings { it.copy(reminders = on) }
                    }
                    if (settings.reminders) Segments(
                        REMIND_CHOICES.map { it to if (it == 0) "At the start" else "$it min" },
                        settings.remindBefore, { choice -> model.settings { it.copy(remindBefore = choice) } },
                    )
                    if (settings.reminders && model.state.showsMedicine) Option("Hide the names of medicines", "Reminders then say \"Time for your medicine\".", settings.hideMedicine) { on -> model.settings { it.copy(hideMedicine = on) } }
                } else if (computer.touch) {
                    Text("Reminders come as notifications, and Android has not allowed those yet.", style = MaterialTheme.typography.bodyMedium)
                    Action("Allow notifications", computer::allowReminders)
                } else Text("This desktop does not accept notifications, so Tidewise cannot remind you.", style = MaterialTheme.typography.bodyMedium)
                computer.startsAtLogin?.let { on ->
                    Option("Start at login", "Tidewise waits in the tray.", on, onChange = computer::startAtLogin)
                }
            }
            Panel("Your data", Icon.BOX) {
                Text(if (computer.touch) "Everything stays on this device. Removing the app removes your planner too, so save a backup now and then." else "Everything stays on this computer, in ${computer.place}.", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Action("Save a backup", computer::export)
                    Action("Open a backup", computer::import)
                }
                if (!computer.touch) Text("Ctrl+N adds a task. Ctrl+F searches everything. Ctrl+1 to Ctrl+8 switch screens.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val right = @Composable {
            Panel("On Today", Icon.TODAY) {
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
            Panel("Parts of My day", Icon.MY_DAY) {
                listOf(
                    Triple(DayPart.TIME_LEFT, "Time left", "Of the year, the month, the week and the day."),
                    Triple(DayPart.WEEK, "Week", "Choose a day, to look back or plan ahead."), Triple(DayPart.HABITS, "Habits", "Again and again, and smaller on low days."),
                    Triple(DayPart.SELF_CARE, "Self-care", "A morning and an evening routine."), Triple(DayPart.MEDICINE, "Medicine", "What you take and when, with reminders."),
                    Triple(DayPart.FITNESS, "Fitness", "Workouts and movement, week by week."),
                    Triple(DayPart.TRACKERS, "Trackers", "Water, sleep, mood and your own."), Triple(DayPart.COMING_UP, "Coming up", "Appointments, important tasks and birthdays of the next 30 days."),
                    Triple(DayPart.TASKS, "Tasks and reminders", "The tasks of the day."),
                ).forEach { (part, name, help) ->
                    Option(name, help, part in settings.parts, Place.MY_DAY in settings.places) { on -> model.settings { it.copy(parts = if (on) it.parts + part else it.parts - part) } }
                }
                Text("Turning a part off keeps everything in it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Panel("Screens", Icon.WINDOW) {
                listOf(
                    Triple(Place.MY_DAY, "My day", "Habits, routines, fitness and trackers."), Triple(Place.WEEK, "Calendar", "A week or a month at a glance."),
                    Triple(Place.NOTES, "Notes", "Words that are not a task."),
                    Triple(Place.VOYAGE, "Voyage", "The islands, and letters to yourself."), Triple(Place.LOGBOOK, "Logbook", "Your tides over weeks and months."),
                    Triple(Place.HOME, "Home", "The shopping list, bills and spending."),
                ).forEach { (place, name, help) ->
                    Option(name, help, place in settings.places) { on -> model.settings { it.copy(places = if (on) it.places + place else it.places - place) } }
                }
                if (Place.HOME in settings.places) {
                    Text("Parts of Home")
                    listOf(Triple(HomePart.SHOPPING, "Shopping", "A list that remembers what you buy."), Triple(HomePart.MONEY, "Bills and spending", "Only written down. Nothing is ever paid from here.")).forEach { (part, name, help) ->
                        Option(name, help, part in settings.home) { on -> model.settings { it.copy(home = if (on) it.home + part else it.home - part) } }
                    }
                }
            }
        }
        BoxWithConstraints {
            val gap = Arrangement.spacedBy(16.dp)
            if (maxWidth < 1160.dp) Column(Modifier.widthIn(max = 760.dp), gap) { left(); right() }
            else Row(horizontalArrangement = gap) { Column(Modifier.weight(1.5f), gap) { left() }; Column(Modifier.weight(1f), gap) { right() } }
        }
    }
}

/** The name of the letters, written in them. */
@Composable
private fun LetterSample(letters: Letters, on: Boolean, onClick: () -> Unit) {
    val fonts = remember(letters) { fontsOf(letters) }
    val colors = MaterialTheme.colorScheme
    val ink = if (on) colors.onPrimary else colors.onSurface
    Column(
        Modifier.selectable(on, null, touch(MaterialTheme.shapes.medium, if (on) colors.onPrimary else colors.primary), role = Role.RadioButton, onClick = onClick)
            .material(if (on) Part.STRONG else Part.CARD, MaterialTheme.shapes.medium).padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val title = MaterialTheme.typography.titleLarge
        Text("Aa", color = ink, style = title.copy(fontFamily = fonts.title, fontSize = 25.sp * fonts.scale))
        Text(letters.label(), color = ink, fontFamily = fonts.text, fontSize = 15.5.sp * fonts.scale, maxLines = 1, softWrap = false)
    }
}

/** A small panel with a box and a button, made of what it stands for. */
@Composable
private fun Sample(design: Design, corners: Corners, on: Boolean, width: Dp, onClick: () -> Unit) {
    val rounding = roundingOf(design, corners)
    // Everything in it shrinks together.
    val part = width / 172.dp
    val shapes = remember(rounding) { rounding.shapes() }
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.selectable(on, null, touch(MaterialTheme.shapes.medium), role = Role.RadioButton, onClick = onClick).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CompositionLocalProvider(LocalDesign provides design, LocalRounding provides rounding) {
            MaterialTheme(shapes = shapes) {
                Box(Modifier.size(width, 104.dp * part).clip(MaterialTheme.shapes.medium).border(if (on) 3.dp else 1.dp, if (on) colors.onSurface else colors.outlineVariant, MaterialTheme.shapes.medium)) {
                    Canvas(Modifier.matchParentSize()) {
                        drawRect(colors.background)
                        wave(size.height * 0.42f, 5.dp.toPx(), 1f, colors.primary.copy(alpha = 0.55f))
                    }
                    Column(Modifier.matchParentSize().padding(14.dp * part).material(Part.PANEL).padding(12.dp * part), Arrangement.spacedBy(8.dp * part)) {
                        Box(Modifier.fillMaxWidth().height(22.dp * part).material(Part.FIELD))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp * part)) {
                            Box(Modifier.size(54.dp * part, 22.dp * part).material(Part.STRONG))
                            Box(Modifier.size(54.dp * part, 22.dp * part).material(Part.CONTROL))
                        }
                    }
                }
            }
        }
        Text(design.label(), style = MaterialTheme.typography.bodySmall, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
    }
}

/** A small pool showing the theme's low, middle and high water. */
@Composable
private fun Swatch(water: Water, on: Boolean, dark: Boolean, width: Dp, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    val looks = remember(water, dark) { listOf(100f, 50f, 0f).map { lookFor(water, it, dark) } }
    Column(
        Modifier.selectable(on, null, touch(shape), role = Role.RadioButton, onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(
            Modifier.size(width, 72.dp).clip(shape)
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
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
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
