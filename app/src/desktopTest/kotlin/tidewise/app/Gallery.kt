package tidewise.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.FrameRecomposer
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.use
import kotlinx.coroutines.Dispatchers
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.PictureRecorder
import org.jetbrains.skia.Rect
import org.junit.Assume.assumeTrue
import tidewise.core.Bill
import tidewise.core.Birthday
import tidewise.core.Corners
import tidewise.core.DayCare
import tidewise.core.DayPart
import tidewise.core.Design
import tidewise.core.Effort
import tidewise.core.Gift
import tidewise.core.Habit
import tidewise.core.Half
import tidewise.core.Letters
import tidewise.core.Medicine
import tidewise.core.Mood
import tidewise.core.Place
import tidewise.core.PlannerState
import tidewise.core.RoutineStep
import tidewise.core.Settings
import tidewise.core.Sign
import tidewise.core.Sleep
import tidewise.core.Span
import tidewise.core.Spend
import tidewise.core.SpendKind
import tidewise.core.Step
import tidewise.core.TextSize
import tidewise.core.ThemeChoice
import tidewise.core.Tracker
import tidewise.core.TrackerKind
import tidewise.core.Water
import tidewise.core.Workout
import tidewise.core.add
import tidewise.core.addShopping
import tidewise.core.changeCare
import tidewise.core.clearGot
import tidewise.core.finish
import tidewise.core.kindFor
import tidewise.core.newId
import tidewise.core.openBottle
import tidewise.core.pinMemo
import tidewise.core.plusDays
import tidewise.core.readShopping
import tidewise.core.readTask
import tidewise.core.saveBill
import tidewise.core.saveBirthday
import tidewise.core.saveMedicine
import tidewise.core.saveSpend
import tidewise.core.setEnergy
import tidewise.core.throwBottle
import tidewise.core.toggleDose
import tidewise.core.toggleShopping
import tidewise.core.writeWeek
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.io.path.writeBytes
import kotlin.test.Test

/** Draws the app into pictures for review. Runs only when TIDEWISE_PICTURES names a folder. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class Gallery {
    private val today = LocalDate(2026, 12, 27)
    private val folder = System.getenv("TIDEWISE_PICTURES")?.let(Path::of)
    private var clockMillis = 0L
    private var time = LocalDateTime(2026, 12, 27, 11, 0)
    private val computer = object : Computer {
        override val place = "/home/you/.local/share/tidewise"
        override fun export() = Unit
        override fun import() = Unit
        override fun time() = time
        override fun millis() = clockMillis
        override val startsAtLogin = false
    }

    /** Compose tidies up on this thread, so drawing anywhere else can clash with it. The real window draws here too. */
    private fun onWindowThread(work: () -> Unit) {
        var result: Result<Unit>? = null
        SwingUtilities.invokeAndWait { result = runCatching(work) }
        result!!.getOrThrow()
    }

    private fun model(energy: Int, settings: Settings): AppModel {
        val lines = listOf(
            "doctor visit 3pm 1h", "finish the slides 90 min !", "call mum 10 min !", "water the plants every day 10 min", "reply to emails",
            "clean the kitchen 1h", "buy groceries 40 min", "edit the video 2h", "standup every monday 9am 15 min", "read 20 pages tomorrow",
            "dentist tue 9am", "laundry tue 45 min", "gym wed 6pm 1h", "plan the trip thu 40 min",
        )
        val history = (1..33).associate { today.plusDays(-it) to (35 + (it * 37) % 60) }
        val start = PlannerState(lastDay = today, settings = settings, energy = history + (today to energy))
        return AppModel(lines.foldIndexed(start) { i, state, line -> state.add(readTask(line, today, "t$i")!!) }, today)
    }

    private fun draw(name: String, model: AppModel, width: Int = 1240, height: Int = 900, screen: Screen = Screen.TODAY, steps: (ImageComposeScene, (String) -> Unit) -> Unit = { _, _ -> }) =
        draw(name, model, width, height, { App(it, computer, screen) }, steps)

    private fun draw(name: String, model: AppModel, width: Int, height: Int, content: @Composable (AppModel) -> Unit, steps: (ImageComposeScene, (String) -> Unit) -> Unit = { _, _ -> }) {
        ImageComposeScene(width, height, Density(1f)) { content(model) }.use { scene ->
            var now = 0L
            fun save(label: String) = Files.createDirectories(folder!!).resolve("$label.png").writeBytes(scene.render(now).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            repeat(10) { scene.render(now); now += 100_000_000 }
            clock = { millis -> val step = if (millis > 500) 100 else 16; repeat(millis / step) { now += step * 1_000_000L; scene.render(now) } }
            steps(scene, ::save)
            save(name)
        }
    }

    private var clock: (Int) -> Unit = {}

    private fun ImageComposeScene.click(x: Float, y: Float) {
        sendPointerEvent(PointerEventType.Move, Offset(x, y))
        sendPointerEvent(PointerEventType.Press, Offset(x, y))
        clock(48)
        sendPointerEvent(PointerEventType.Release, Offset(x, y))
    }

    /** Today at every time of day, wide and narrow, busy and empty. */
    @Test
    fun today() {
        assumeTrue(folder != null)
        onWindowThread {
            for (dark in listOf(true, false)) {
                val look = Settings(theme = if (dark) ThemeChoice.DARK else ThemeChoice.LIGHT)
                val end = if (dark) "dark" else "light"
                for ((n, hour) in listOf(6, 11, 18, 23).withIndex()) {
                    time = LocalDateTime(2026, 12, 27, hour, 15)
                    draw("today-$hour-$end", model(listOf(85, 55, 20, 55)[n], look), 1240, if (n == 1) 1300 else 860)
                }
                time = LocalDateTime(2026, 12, 27, 11, 0)
                draw("today-empty-$end", AppModel(PlannerState(lastDay = today, settings = look), today), 1240, 1000)
                draw("today-narrow-$end", model(20, look), 460, 1500)
            }
            draw("today-wide", model(55, Settings(theme = ThemeChoice.LIGHT)), 1900, 1000)
            draw("sinking", model(100, Settings(theme = ThemeChoice.LIGHT)), 1240, 1100) { scene, save ->
                scene.click(985f, 325f)
                for (at in 1..5) { clock(130); save("sinking-$at") }
            }
        }
    }

    @Test
    fun themes() {
        assumeTrue(folder != null)
        onWindowThread {
            for (water in Water.entries) for (dark in listOf(true, false)) {
                val look = Settings(theme = if (dark) ThemeChoice.DARK else ThemeChoice.LIGHT, water = water)
                draw("theme-${water.name.lowercase()}-${if (dark) "dark" else "light"}", model(if (dark) 50 else 80, look), 1100, 760)
            }
        }
    }

    /** Every design on the screens that differ most. */
    @Test
    fun designs() {
        assumeTrue(folder != null)
        onWindowThread {
            for (design in Design.entries) for (dark in listOf(true, false)) {
                val look = Settings(theme = if (dark) ThemeChoice.DARK else ThemeChoice.LIGHT, design = design)
                val name = "${design.name.lowercase()}-${if (dark) "dark" else "light"}"
                draw("design-$name", model(55, look), 1240, 900) { scene, _ -> scene.sendPointerEvent(PointerEventType.Move, Offset(420f, 560f)); clock(100) }
                draw("design-week-$name", model(55, look), 1240, 900, Screen.CALENDAR)
                draw("design-settings-$name", model(55, look), 1240, 1100, Screen.SETTINGS)
                draw("design-editor-$name", model(55, look), 1000, 900) { scene, _ -> scene.click(260f, 592f); clock(900) }
            }
        }
    }

    /** All icons, low and full, in the size of the tabs and larger. */
    @Test
    fun icons() {
        assumeTrue(folder != null)
        onWindowThread {
            ImageComposeScene(1200, 560, Density(1f)) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Color.White)
                    Icon.entries.forEachIndexed { i, icon ->
                        val x = 20f + 118f * (i % 10); val y = 14f + 136f * (i / 10)
                        for ((n, level) in listOf(0.46f, 1f).withIndex()) {
                            translate(x + 54f * n, y) { withTransform({ scale(2f, 2f, Offset.Zero) }) { inset(0f, 0f, size.width - 24f, size.height - 24f) { glyph(icon, level, Color(0xFF07665E)) } } }
                            translate(x + 54f * n, y + 62f) { inset(0f, 0f, size.width - 20f, size.height - 20f) { glyph(icon, level, Color(0xFF07665E)) } }
                        }
                    }
                }
            }.use { it.render(0).encodeToData(EncodedImageFormat.PNG)!!.bytes.let(folder!!.resolve("icons.png")::writeBytes) }
        }
    }

    private fun notes(model: AppModel) = model.also { m ->
        val texts = listOf("Trip to the hills\n\npack a torch and warm socks\n- book the bus fri\n- ask Ravi for the tent\n\nThe small path starts behind the temple.", "Gift ideas\nAnna: a scarf\nDad: a better lamp", "Wifi at the library\nask at the desk", "Words I like\nlull, brine, hush", "Recipe: lemon rice\nrice, lemon, peanuts, curry leaves")
        texts.forEachIndexed { i, text -> m.writeMemo("n$i", text, LocalDateTime(2026, 12, 27 - 3 * i, 10, 0)) }
        m.change { it.pinMemo("n1") }
        m.openMemo("n0")
    }

    /** The month, the week and the notes. */
    @Test
    fun calendarAndNotes() {
        assumeTrue(folder != null)
        onWindowThread {
            for (design in Design.entries) for (dark in listOf(true, false)) {
                val look = Settings(theme = if (dark) ThemeChoice.DARK else ThemeChoice.LIGHT, design = design)
                val name = "${design.name.lowercase()}-${if (dark) "dark" else "light"}"
                draw("month-$name", model(55, look), 1240, 940, Screen.CALENDAR)
                draw("notes-$name", notes(model(55, look)), 1240, 760, Screen.NOTES)
            }
            val look = Settings(theme = ThemeChoice.LIGHT)
            draw("month-narrow", model(55, look), 420, 1100, Screen.CALENDAR)
            draw("month-wide", model(80, look), 1900, 1000, Screen.CALENDAR)
            draw("week", model(80, look.copy(span = Span.WEEK)), 1240, 800, Screen.CALENDAR)
            draw("notes-narrow", notes(model(55, look)), 420, 900, Screen.NOTES)
            draw("notes-list", notes(model(55, look)).apply { openMemo(null) }, 420, 900, Screen.NOTES)
        }
    }

    /** Every choice of letters, and the largest and smallest text. */
    @Test
    fun letters() {
        assumeTrue(folder != null)
        onWindowThread {
            for (letters in Letters.entries) for (size in listOf(TextSize.NORMAL, TextSize.HUGE)) {
                val look = Settings(theme = ThemeChoice.LIGHT, letters = letters, textSize = size)
                val name = "${letters.name.lowercase()}-${size.name.lowercase()}"
                draw("letters-today-$name", full(55, look), 1240, 1000)
                draw("letters-myday-$name", full(55, look), 1240, 1500, Screen.MY_DAY)
                draw("letters-month-$name", full(55, look), 1240, 1200, Screen.CALENDAR)
                draw("letters-settings-$name", full(55, look), 1240, 1500, Screen.SETTINGS)
                draw("letters-narrow-$name", full(55, look), 420, 1300)
                draw("letters-myday-narrow-$name", full(55, look), 420, 2600, Screen.MY_DAY)
                draw("letters-month-narrow-$name", full(55, look), 420, 1000, Screen.CALENDAR)
                draw("letters-settings-narrow-$name", full(55, look), 420, 2400, Screen.SETTINGS)
            }
            draw("letters-small", full(55, Settings(theme = ThemeChoice.LIGHT, textSize = TextSize.SMALL)), 1240, 900)
        }
    }

    private fun full(energy: Int, look: Settings) = model(energy, look).also { m ->
        val days = (0..40).map { today.plusDays(-it) }
        m.change { state ->
            state.copy(
                habits = listOf(Habit("h1", "Read a chapter", small = "One page", done = days.filterIndexed { n, _ -> n % 3 != 1 }.toSet(), sign = Sign.BOOK), Habit("h2", "Step outside", setOf(1, 3, 5, 7), done = setOf(today), sign = Sign.LEAF), Habit("h3", "Practise music", setOf(6, 7), sign = Sign.MUSIC)),
                routine = listOf(RoutineStep("r1", "Wash my face", Half.MORNING, true, setOf(today)), RoutineStep("r2", "Eat something", Half.MORNING, true), RoutineStep("r3", "Open the curtains", Half.MORNING), RoutineStep("r4", "Brush my teeth", Half.EVENING, true), RoutineStep("r5", "Dim the lights", Half.EVENING)),
                workouts = days.filterIndexed { n, _ -> n % 3 == 0 }.mapIndexed { n, day -> Workout("w$n", listOf("Walk", "Strength", "Swim")[n % 3], day, listOf(20, 45, 30)[n % 3], Effort.entries[n % 3], n > 0) },
                trackers = listOf(Tracker("c", "Coffee", TrackerKind.COUNT, mapOf(today to 2), Sign.CUP), Tracker("v", "Vitamins", TrackerKind.YES, mapOf(today to 1), Sign.PILL), Tracker("s", "Stress", TrackerKind.SCALE, mapOf(today to 3), Sign.HEART), Tracker("p", "Practice", TrackerKind.MINUTES, sign = Sign.MUSIC)),
            )
        }
        m.day = today
    }

    /** Everything from full, and Home, medicine and birthdays. */
    private fun home(energy: Int, look: Settings) = full(energy, look.copy(parts = DayPart.entries.toSet(), places = Place.entries.toSet())).also { m ->
        m.change { start ->
            var n = 0
            val spends = listOf("Chai" to 20_00L, "Bus" to 45_00L, "Groceries" to 1_840_50L, "Lunch" to 180_00L, "Movie" to 350_00L, "Medicine" to 620_00L, "Internet" to 799_00L, "Petrol" to 500_00L, "Soap" to 85_00L, "Coffee" to 120_00L)
            spends.foldIndexed(start) { i, all, (title, paise) -> all.saveSpend(Spend("s$i", title, paise, today.plusDays(-i), all.kindFor(title))) }
                .addShopping(readShopping("bread, butter")) { "o${n++}" }.let { it.toggleShopping("o0").toggleShopping("o1").clearGot() }
                .addShopping(readShopping("milk 2 L, eggs 12, rice 5 kg, a very long name of something that is only sold in one small shop, soap")) { "i${n++}" }.toggleShopping("i3")
                .saveBill(Bill("r", "Rent", 12_000_00, LocalDate(2027, 1, 1))).saveBill(Bill("i", "Internet", 799_00, LocalDate(2026, 12, 24))).saveBill(Bill("c", "Club", 1_00_000_00, LocalDate(2027, 3, 31), 12))
                .saveMedicine(Medicine("m", "Vitamin D", "1 tablet", listOf(LocalTime(8, 0)))).saveMedicine(Medicine("n", "Cough syrup", "2 spoons after food", listOf(LocalTime(8, 0), LocalTime(14, 0), LocalTime(21, 0)))).toggleDose("n", today, LocalTime(8, 0), today)
                .saveBirthday(Birthday("a", "Anna", 1, 5, 2007)).saveBirthday(Birthday("b", "Grandfather", 12, 27)).saveBirthday(Birthday("d", "Dev", 12, 10))
        }
    }

    /** Home, medicine, birthdays and the time that is left. */
    @Test
    fun homes() {
        assumeTrue(folder != null)
        onWindowThread {
            time = LocalDateTime(2026, 12, 27, 11, 24, 8)
            for (design in Design.entries) for (light in listOf(true, false)) {
                val look = Settings(theme = if (light) ThemeChoice.LIGHT else ThemeChoice.DARK, design = design)
                val name = "${design.name.lowercase()}-${if (light) "light" else "dark"}"
                draw("home-$name", home(if (light) 60 else 90, look), 1240, 1000, Screen.HOME)
                draw("health-$name", home(if (light) 60 else 90, look), 1240, 1700, Screen.MY_DAY)
                draw("cakes-$name", home(if (light) 60 else 90, look), 1240, 900, Screen.CALENDAR)
            }
            val look = Settings(theme = ThemeChoice.LIGHT)
            val huge = look.copy(letters = Letters.HAND, textSize = TextSize.HUGE)
            for ((name, one) in listOf("normal" to look, "huge" to huge)) {
                draw("home-narrow-$name", home(60, one), 420, 2100, Screen.HOME)
                draw("health-narrow-$name", home(60, one), 420, 2100, Screen.MY_DAY)
                draw("cakes-narrow-$name", home(60, one), 420, 1300, Screen.CALENDAR)
                draw("today-tabs-$name", home(60, one), 420, 700)
            }
            draw("home-huge", home(60, huge), 1240, 1200, Screen.HOME)
            draw("health-huge", home(60, huge), 1240, 1900, Screen.MY_DAY)
            draw("home-medium", home(60, look), 900, 1300, Screen.HOME)
            draw("home-wide", home(60, look), 1900, 1000, Screen.HOME)
            draw("cakes-week", home(60, look.copy(span = Span.WEEK)), 1240, 800, Screen.CALENDAR)
            for ((name, one) in listOf("glass" to look, "clay" to look.copy(design = Design.CLAY, theme = ThemeChoice.DARK))) {
                draw("form-bill-$name", home(60, one), 1240, 900, Screen.HOME) { scene, _ -> scene.click(751f, 165f); clock(900) }
                draw("form-spend-$name", home(60, one), 1240, 900, Screen.HOME) { scene, _ -> scene.click(900f, 638f); clock(900) }
                draw("form-medicine-$name", home(60, one), 1240, 900, Screen.MY_DAY) { scene, _ -> scene.click(532f, 707f); clock(900) }
                draw("form-birthday-$name", home(60, one), 1240, 900, Screen.CALENDAR) { scene, _ -> scene.click(1076f, 530f); clock(900) }
            }
            draw("form-bill-huge", home(60, huge), 420, 1100, Screen.HOME) { scene, _ -> scene.click(332f, 796f); clock(900) }
            draw("home-empty", AppModel(PlannerState(lastDay = today, settings = look.copy(places = Place.entries.toSet())), today), 1240, 700, Screen.HOME)
            draw("home-settings", home(60, look), 1240, 2300, Screen.SETTINGS)
            time = LocalDateTime(2026, 8, 10, 11, 24, 8)
            draw("august", home(60, look), 1240, 700, Screen.MY_DAY)
            draw("august-narrow", home(60, look), 420, 700, Screen.MY_DAY)
            draw("august-huge", home(60, huge), 420, 900, Screen.MY_DAY)
            time = LocalDateTime(2026, 12, 27, 11, 0)
        }
    }

    /** My day: busy, empty and narrow. */
    @Test
    fun myDay() {
        assumeTrue(folder != null)
        onWindowThread {
            for (design in Design.entries) for (light in listOf(true, false)) {
                val look = Settings(theme = if (light) ThemeChoice.LIGHT else ThemeChoice.DARK, design = design)
                draw("myday-${design.name.lowercase()}-$light", full(if (light) 80 else 15, look), 1240, 1400, Screen.MY_DAY)
            }
            val look = Settings(theme = ThemeChoice.LIGHT)
            draw("myday-empty", AppModel(PlannerState(lastDay = today, settings = look), today), 1240, 1000, Screen.MY_DAY)
            draw("myday-wide", full(60, look), 1900, 1000, Screen.MY_DAY)
            draw("myday-narrow", full(60, look), 440, 2400, Screen.MY_DAY)
            for (design in listOf(Design.GLASS, Design.CLAY)) draw("myday-forms-${design.name.lowercase()}", full(15, look.copy(design = design)), 1240, 1000, Screen.MY_DAY) { scene, save ->
                scene.click(1155f, 258f); scene.click(540f, 529f); clock(900); save("myday-open-${design.name.lowercase()}")
                scene.click(100f, 327f); clock(900)
            }
            draw("myday-settings", full(60, look), 1240, 2300, Screen.SETTINGS)
            draw("today-line", full(60, look), 1240, 900)
        }
    }

    @Test
    fun corners() {
        assumeTrue(folder != null)
        onWindowThread {
            for (design in Design.entries) for (corners in Corners.entries.drop(1))
                draw("corners-${design.name.lowercase()}-${corners.name.lowercase()}", model(55, Settings(theme = ThemeChoice.LIGHT, design = design, corners = corners)), 1000, 700)
            for (design in Design.entries) for (light in listOf(true, false))
                draw("narrow-${design.name.lowercase()}-$light", model(20, Settings(theme = if (light) ThemeChoice.LIGHT else ThemeChoice.DARK, design = design)), 460, 900)
        }
    }

    @Test
    fun screens() {
        assumeTrue(folder != null)
        onWindowThread {
            val dark = Settings(theme = ThemeChoice.DARK)
            for ((name, screen) in listOf("week" to Screen.CALENDAR, "voyage" to Screen.VOYAGE, "patterns" to Screen.LOGBOOK, "settings" to Screen.SETTINGS)) for (light in listOf(false, true))
                draw("$name-${if (light) "light" else "dark"}", model(60, dark.copy(theme = if (light) ThemeChoice.LIGHT else ThemeChoice.DARK)), 1240, 900, screen)
            draw("settings-more", model(60, dark), 1240, 1560, Screen.SETTINGS)
        }
    }

    @Test
    fun moments() {
        assumeTrue(folder != null)
        onWindowThread {
            val dark = Settings(theme = ThemeChoice.DARK)
            for (light in listOf(false, true)) {
                val look = dark.copy(theme = if (light) ThemeChoice.LIGHT else ThemeChoice.DARK)
                val end = if (light) "light" else "dark"
                draw("focus-choose-$end", model(100, look).apply { focusOpen = true }, 1000, 760)
                clockMillis = 9 * 60_000L + 24_000
                draw("focus-$end", model(100, look).apply { startFocus(openToday().first(), 25, 0) }, 1000, 760)
                clockMillis = 26 * 60_000L
                draw("focus-over-$end", model(100, look).apply { startFocus(openToday().first(), 25, 0) }, 1000, 760)
                clockMillis = 0
                draw("night-$end", model(60, look).apply { goodNight(LocalDateTime(2026, 12, 27, 22, 30)) }, 1000, 760)
                draw("usual-$end", model(60, look).also { it.replaceAll((0..320).fold(it.state) { state, n -> state.setEnergy(today.plusDays(-n), if (n % 11 == 4) 0 else 10 + (n * 37) % 90).changeCare(today.plusDays(-n)) { DayCare(4 + n % 3, mood = Mood.entries[n % 3], moved = 20, focused = 45) } }) }, 1240, 1420) { scene, _ -> scene.click(1240f - 162f, 40f); clock(900) }
                for ((n, far) in listOf(3, 200, 2000).withIndex()) draw("chart-$n-$end", model(20, look).also { m ->
                    m.replaceAll(m.state.copy(sailed = far, wearing = Gift.entries.toSet().takeIf { n == 1 }?.let { setOf(Gift.STRAW_HAT, Gift.SHELLS, Gift.LANTERN) }.orEmpty() + if (n == 2) setOf(Gift.CAPTAIN, Gift.STARS, Gift.LIGHTS, Gift.BOW_TIE) else emptySet())
                        .throwBottle("You made it through a hard month. Go outside today.", today.plusDays(-30), today, "b").throwBottle("Later", today, today.plusDays(91), "c").let { if (n == 2) it.openBottle("b") else it })
                    m.note = null
                }, 1240, 1300, Screen.LOGBOOK)
                draw("steps-$end", model(100, look).also { m ->
                    m.replaceAll(m.state.copy(tasks = m.state.tasks.map { if (it.id == "t1") it.copy(steps = listOf(Step("Open the file", true), Step("Write the title"), Step("Add one picture"))) else it }).throwBottle("Go outside today.", today.plusDays(-30), today, "b"))
                    m.note = null
                }, 1240, 1000)
                draw("editor-$end", model(100, look).also { m ->
                    m.replaceAll(m.state.copy(tasks = m.state.tasks.map { if (it.id == "t0") it.copy(steps = listOf(Step("Find the address", true), Step("Pack the papers"))) else it }))
                    m.note = null
                }, 1240, 1000) { scene, _ -> scene.click(260f, 550f); clock(900) }
                draw("care-$end", model(100, look).apply { drink(1); drink(1); drink(1); slept(Sleep.BAD); mood(Mood.EVEN); move(20) }, 1240, 700)
            }
        }
    }

    @Test
    fun windows() {
        assumeTrue(folder != null)
        onWindowThread {
            val dark = Settings(theme = ThemeChoice.DARK)
            draw("quick-add", model(60, dark), 610, 140, { QuickAddWindow(it) {} })
            draw("voyage-narrow", model(100, dark).also { it.replaceAll(it.state.copy(sailed = 80, wearing = setOf(Gift.FLOWER, Gift.SCARF))); it.note = null }, 520, 1500, Screen.VOYAGE)
            draw("empty-head", model(60, dark), 1240, 900) { scene, _ ->
                scene.click(1147f, 491f); clock(900)
            }
            draw("solid", model(15, dark.copy(design = Design.PAPER)))
            draw("narrow", model(15, dark), 520, 1000)
            draw("tap-done", model(100, dark), 1240, 1000) { scene, save ->
                scene.click(206f, 555f)
                for (at in 1..6) { clock(112); save("tap-$at") }
                clock(900)
            }
        }
    }

    /** The same day at 100, then lower, then back again, also halfway through each change. */
    @Test
    fun changing() {
        assumeTrue(folder != null)
        onWindowThread {
            for ((name, look) in Design.entries.map { it.name.lowercase() to Settings(design = it) } + ("huge" to Settings(letters = Letters.HAND, textSize = TextSize.HUGE))) {
                val model = model(100, look.copy(theme = ThemeChoice.LIGHT))
                for (n in 0..13) model.addText(listOf("sort the photos", "write to anna", "fix the bike 45 min", "pay the bill 5 min")[n % 4] + " $n")
                model.change { it.copy(habits = listOf(Habit("h", "Read a chapter")), routine = listOf(RoutineStep("r", "Wash my face", Half.MORNING))) }
                model.note = null
                draw("change-$name-end", model, 1240, 1400) { _, save ->
                    clock(1200); save("change-$name-100")
                    for (energy in listOf(55, 20, 100)) { model.setEnergy(energy); clock(200); save("change-$name-$energy-early"); clock(300); save("change-$name-$energy-half"); clock(1800); save("change-$name-$energy") }
                }
            }
        }
    }

    /** The shell on its way down, the kelp in every place, and one breath. */
    @Test
    fun care() {
        assumeTrue(folder != null)
        onWindowThread {
            for (theme in listOf(ThemeChoice.DARK, ThemeChoice.LIGHT)) for ((n, sleep) in (listOf<Sleep?>(null) + Sleep.entries).withIndex())
                draw("kelp-$n-${theme.name.lowercase()}", model(100, Settings(theme = theme)).apply { drink(1 + 2 * n); slept(sleep); note = null }, 1240, 520)
            draw("shell", model(60, Settings(theme = ThemeChoice.LIGHT)).apply { drink(3) }, 1240, 520) { scene, save ->
                scene.click(70f, 377f)
                for (at in 1..4) { clock(180); save("shell-$at") }
            }
            draw("breath", model(60, Settings(theme = ThemeChoice.LIGHT)).apply { breathing = true }, 1240, 520) { _, save ->
                for (at in 0..2) { clock(if (at == 0) 300 else 4100); save("breath-$at") }
            }
        }
    }

    /** Writes how long each frame takes with a hundred tasks while the tide drops and most cards move. */
    @Test
    fun hundredTasks() {
        assumeTrue(folder != null)
        onWindowThread {
            val lines = List(100) { "task number $it " + listOf("10 min", "30 min", "1h", "2h")[it % 4] + if (it % 3 == 0) " in the house" else "" }
            val report = Design.entries.map { design ->
                val state = lines.foldIndexed(PlannerState(lastDay = today, settings = Settings(theme = ThemeChoice.DARK, design = design))) { i, state, line ->
                    state.add(readTask(line, today, "t$i")!!.let { if (i < 60) it else it.copy(date = today.plusDays(i % 5)) })
                }
                val model = AppModel(state, today)
                val times = ImageComposeScene(1240, 900, Density(1f)) { App(model, computer) }.use { scene -> timed(model) { scene.render(it) } }
                // The graphics card does the painting in a real window. This part is what the processor still has to do there.
                val frames = FrameRecomposer(Dispatchers.Unconfined) { }
                val scene = CanvasLayersComposeScene(frames, Density(1f), size = IntSize(1240, 900))
                scene.setContent { App(model, computer) }
                val orders = timed(model) { now ->
                    frames.performFrame(now)
                    scene.measureAndLayout()
                    PictureRecorder().use { scene.draw(it.beginRecording(Rect.makeWH(1240f, 900f)).asComposeCanvas()); it.finishRecordingAsPicture().close() }
                }
                scene.close(); frames.close()
                "$design painted here: $times\n$design without painting: $orders\n"
            }
            folder!!.resolve("frames.txt").toFile().writeText(report.joinToString(""))
        }
    }

    /** The same for My day, a full month and many notes, while something changes there and after that. */
    @Test
    fun otherFrames() {
        assumeTrue(folder != null)
        onWindowThread {
            ImageComposeScene(1, 1).close() // Sets up the drawing that the scenes below need.
            val report = StringBuilder()
            for (design in Design.entries) {
                fun settings() = Settings(theme = ThemeChoice.DARK, design = design)
                val busy = full(80, settings()).also { m -> m.change { state -> (0..99).fold(state) { all, n -> all.add(readTask("task number $n", today, "b$n")!!.copy(date = today.plusDays(n % 28 - 14 + 14))) } } }
                val many = model(80, settings()).also { m -> repeat(200) { m.writeMemo("n$it", "Note number $it\nwith a second line", LocalDateTime(2026, 12, 1 + it % 27, 10, it % 60)) }; m.openMemo("n7") }
                report.append(design).append(" My day, ticking: ").append(frames(Screen.MY_DAY, busy) { busy.tickHabit(busy.state.habits[0], today) })
                report.append(design).append(" month, next day: ").append(frames(Screen.CALENDAR, busy) { n -> busy.calendarDay = today.plusDays(n % 4 - 3) })
                report.append(design).append(" 200 notes, typing: ").append(frames(Screen.NOTES, many) { n -> many.writeMemo("n7", "Note number 7\n" + "a".repeat(n), LocalDateTime(2026, 12, 27, 11, n % 60)) })
            }
            for (design in Design.entries) {
                val look = Settings(theme = ThemeChoice.DARK, design = design)
                val shop = home(80, look).also { m ->
                    m.change { s -> s.addShopping((1..200).map { "Thing $it" to "$it" }, ::newId).copy(spending = (1..500).map { Spend("x$it", "Entry $it", it * 100L, today.plusDays(-it % 27), SpendKind.entries[it % 7]) }) }
                }
                report.append(design).append(" 200 things and 500 entries, ticking: ").append(frames(Screen.HOME, shop) { n -> shop.change { it.toggleShopping(it.shopping[n].id) } })
                val day = home(80, look)
                report.append(design).append(" the seconds: ").append(frames(Screen.MY_DAY, day, 9, 1) { n -> time = LocalDateTime(2026, 12, 27, 11, 24, 10 + n); Thread.sleep(1020) })
            }
            folder!!.resolve("other-frames.txt").toFile().writeText(report.toString())
        }
    }

    private fun frames(screen: Screen, model: AppModel, times: Int = 24, skip: Int = 8, change: (Int) -> Unit): String {
        val frames = FrameRecomposer(Dispatchers.Unconfined) { }
        val scene = CanvasLayersComposeScene(frames, Density(1f), size = IntSize(1240, 1400))
        scene.setContent { App(model, computer, screen) }
        var now = 0L
        fun frame(): Double {
            val start = System.nanoTime()
            frames.performFrame(now)
            scene.measureAndLayout()
            PictureRecorder().use { scene.draw(it.beginRecording(Rect.makeWH(1240f, 1400f)).asComposeCanvas()); it.finishRecordingAsPicture().close() }
            now += 16_000_000
            return (System.nanoTime() - start) / 1e6
        }
        val first = frame()
        // The frame right after each change is the heavy one.
        val heavy = List(times) { n -> change(n); val most = maxOf(frame(), frame()); repeat(10) { frame() }; most }.drop(skip).sorted()
        scene.close(); frames.close()
        return "opens in %.0f ms, usual %.1f, slowest %.1f ms\n".format(first, heavy[heavy.size / 2], heavy.last())
    }

    private fun timed(model: AppModel, render: (Long) -> Unit): String {
        var now = 0L
        fun frame(): Double { val start = System.nanoTime(); render(now); now += 16_000_000; return (System.nanoTime() - start) / 1e6 }
        repeat(3) { for (energy in listOf(15, 100)) { model.setEnergy(energy); repeat(50) { frame() } } }
        model.setEnergy(15)
        val moving = List(50) { frame() }
        val calm = List(30) { frame() }
        return "moving: first %.1f, usual %.1f, slowest later %.1f ms. calm: usual %.1f ms".format(moving[0], moving.sorted()[25], moving.drop(2).max(), calm.sorted()[15])
    }

    @Test
    fun gifts() {
        assumeTrue(folder != null)
        onWindowThread {
            ImageComposeScene(1560, 640, Density(1f)) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Color(0xFFBFD9D6))
                    Gift.entries.forEachIndexed { i, gift -> translate(130f + 255f * (i % 6), 215f + 310f * (i / 6)) { crew(Pose.SAIL, stanceOf(Pose.SAIL, 0.9f), 1.8f, gifts = setOf(gift)) } }
                }
            }.use { it.render(0).encodeToData(EncodedImageFormat.PNG)!!.bytes.let(folder!!.resolve("gifts.png")::writeBytes) }
        }
    }

    @Test
    fun poses() {
        assumeTrue(folder != null)
        onWindowThread {
            ImageComposeScene(1400, 720, Density(1f)) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Color(0xFF1C2427))
                    drawRect(Color(0xFFE9F3F2), topLeft = Offset(0f, 360f))
                    Pose.entries.forEachIndexed { i, pose ->
                        for (row in 0..1) translate(100f + 195f * i, 230f + 360f * row) {
                            if (pose == Pose.SLEEP) sleepingOtter(if (row == 0) 1.5f else 1f, 1f)
                            else crew(pose, stanceOf(pose, 0.9f), if (row == 0) 1.6f else 1f, blink = false)
                            drawRect(Color(0xFF63D2C6), Offset(-100f, 0f), Size(200f, 60f), alpha = 0.55f)
                        }
                    }
                }
            }.use { it.render(0).encodeToData(EncodedImageFormat.PNG)!!.bytes.let(folder!!.resolve("poses.png")::writeBytes) }
        }
    }

    /** Every screen at three widths, to see them beside each other. */
    @Test
    fun everyScreen() {
        assumeTrue(folder != null)
        onWindowThread {
            val light = Settings(theme = ThemeChoice.LIGHT)
            for ((name, look, size) in listOf(
                Triple("narrow", light, 420 to 1100), Triple("narrow-huge", light.copy(textSize = TextSize.HUGE), 420 to 1100), Triple("medium", light.copy(design = Design.CLAY), 1240 to 900),
                Triple("wide", light.copy(theme = ThemeChoice.DARK, design = Design.PAPER), 1920 to 1200),
            )) for (screen in Screen.entries) draw("every-$name-${screen.ordinal}", notes(home(60, look)), size.first, size.second, screen)
        }
    }

    /** The phone: each screen, each design, the largest letters, and cards before, during and after a change of the tide. */
    @Test
    fun phone() {
        assumeTrue(folder != null)
        val phone = object : Computer by computer { override val touch = true }
        onWindowThread {
            val light = Settings(theme = ThemeChoice.LIGHT)
            fun show(name: String, look: Settings, screen: Screen, width: Int = 411, height: Int = 914, steps: (ImageComposeScene, (String) -> Unit) -> Unit = { _, _ -> }) =
                draw("phone-$name", notes(home(100, look)), width, height, { App(it, phone, screen) }, steps)
            for (screen in Screen.entries) show("light-${screen.ordinal}", light, screen)
            for (screen in Screen.entries) show("huge-${screen.ordinal}", light.copy(textSize = TextSize.HUGE, design = Design.CLAY), screen, 360, 800)
            show("paper", light.copy(design = Design.PAPER), Screen.TODAY)
            show("tablet", light, Screen.TODAY, 720, 1152)
            for ((name, look) in listOf("glass" to light, "huge" to light.copy(textSize = TextSize.HUGE))) {
                val model = notes(home(100, look))
                draw("phone-tide-$name-end", model, 411, 2000, { App(it, phone, Screen.TODAY) }) { _, save ->
                    save("phone-tide-$name-0")
                    model.setEnergy(20); clock(250); save("phone-tide-$name-1"); clock(2500); save("phone-tide-$name-2")
                    model.setEnergy(100); clock(300); save("phone-tide-$name-3"); clock(2500)
                }
            }
        }
    }

    /** Looking back and searching, in every design. */
    @Test
    fun lookingAndSearching() {
        assumeTrue(folder != null)
        fun week(look: Settings) = notes(home(60, look)).also { m ->
            m.change { start ->
                val names = listOf("Doctor visit", "Pay the rent", "Write to the bank about the lost card", "Laundry", "Call mum", "Edit the video", "Water the plants", "Clean the kitchen", "Tidy the desk", "Plan the trip")
                names.foldIndexed(start) { n, all, name -> all.add(readTask(name, today, "d$n")!!).finish("d$n", today.plusDays(-(n * n) % 6), "e$n") }.let { all -> (3..7).fold(all) { s, n -> s.add(readTask("small thing $n", today, "f$n")!!).finish("f$n", today, "g$n") } }
                    .changeCare(today) { it.copy(moved = 25, focused = 50, sleep = Sleep.GOOD, mood = Mood.BRIGHT) }.changeCare(today.plusDays(-2)) { it.copy(sleep = Sleep.GOOD) }
                    .writeWeek(today, "Soup with Anna while it rained.")
            }
        }
        val light = Settings(theme = ThemeChoice.LIGHT)
        val looks = listOf(
            Triple("glass", light, 1240 to 1000), Triple("clay", light.copy(theme = ThemeChoice.DARK, design = Design.CLAY), 1240 to 1000), Triple("paper", light.copy(water = Water.SALT, design = Design.PAPER), 1240 to 1000),
            Triple("narrow", light, 420 to 1500), Triple("huge", light.copy(textSize = TextSize.HUGE), 420 to 1500), Triple("wide-huge", light.copy(textSize = TextSize.HUGE), 1480 to 1000),
        )
        onWindowThread { for ((name, look, size) in looks) draw("back-$name", week(look), size.first, size.second, Screen.LOGBOOK) }
        for ((name, look, size) in looks) search("found-$name", week(look.copy(reducedMotion = true)), size.first, minOf(size.second, 1000))
    }

    /** Typing needs a window that has the focus, which only a test has. */
    @OptIn(ExperimentalTestApi::class)
    private fun search(name: String, model: AppModel, width: Int, height: Int) = runDesktopComposeUiTest(width, height) {
        setContent { App(model, computer, Screen.LOGBOOK) }
        onNodeWithContentDescription("Search").performClick()
        onNodeWithContentDescription("Search everything").performTextInput("an")
        waitForIdle()
        ImageIO.write(captureToImage().toAwtImage(), "png", folder!!.resolve("$name.png").toFile())
    }
}
