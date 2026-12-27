package tidewise.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.FrameRecomposer
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.use
import kotlinx.coroutines.Dispatchers
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.PictureRecorder
import org.jetbrains.skia.Rect
import org.junit.Assume.assumeTrue
import tidewise.core.Corners
import tidewise.core.DayCare
import tidewise.core.Design
import tidewise.core.Effort
import tidewise.core.Gift
import tidewise.core.Habit
import tidewise.core.Half
import tidewise.core.Mood
import tidewise.core.PlannerState
import tidewise.core.RoutineStep
import tidewise.core.Settings
import tidewise.core.Sleep
import tidewise.core.Step
import tidewise.core.ThemeChoice
import tidewise.core.Tracker
import tidewise.core.TrackerKind
import tidewise.core.Water
import tidewise.core.Workout
import tidewise.core.add
import tidewise.core.changeCare
import tidewise.core.openBottle
import tidewise.core.plusDays
import tidewise.core.readTask
import tidewise.core.setEnergy
import tidewise.core.throwBottle
import java.nio.file.Files
import java.nio.file.Path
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

    private fun draw(name: String, model: AppModel, width: Int = 1240, height: Int = 900, steps: (ImageComposeScene, (String) -> Unit) -> Unit = { _, _ -> }) =
        draw(name, model, width, height, { App(it, computer) }, steps)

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
                draw("design-week-$name", model(55, look), 1240, 900) { scene, _ -> scene.click(1240f - 318f, 40f); clock(900) }
                draw("design-settings-$name", model(55, look), 1240, 1100) { scene, _ -> scene.click(1240f - 78f, 40f); clock(900) }
                draw("design-editor-$name", model(55, look), 1000, 900) { scene, _ -> scene.click(260f, 592f); clock(900) }
            }
        }
    }

    private fun full(energy: Int, look: Settings) = model(energy, look).also { m ->
        val days = (0..40).map { today.plusDays(-it) }
        m.change { state ->
            state.copy(
                habits = listOf(Habit("h1", "Read a chapter", small = "One page", done = days.filterIndexed { n, _ -> n % 3 != 1 }.toSet()), Habit("h2", "Step outside", setOf(1, 3, 5, 7), done = setOf(today)), Habit("h3", "Practise music", setOf(6, 7))),
                routine = listOf(RoutineStep("r1", "Wash my face", Half.MORNING, true, setOf(today)), RoutineStep("r2", "Eat something", Half.MORNING, true), RoutineStep("r3", "Open the curtains", Half.MORNING), RoutineStep("r4", "Brush my teeth", Half.EVENING, true), RoutineStep("r5", "Dim the lights", Half.EVENING)),
                workouts = days.filterIndexed { n, _ -> n % 3 == 0 }.mapIndexed { n, day -> Workout("w$n", listOf("Walk", "Strength", "Swim")[n % 3], day, listOf(20, 45, 30)[n % 3], Effort.entries[n % 3], n > 0) },
                trackers = listOf(Tracker("c", "Coffee", TrackerKind.COUNT, mapOf(today to 2)), Tracker("v", "Vitamins", TrackerKind.YES, mapOf(today to 1)), Tracker("s", "Stress", TrackerKind.SCALE, mapOf(today to 3)), Tracker("p", "Practice", TrackerKind.MINUTES)),
            )
        }
        m.day = today
    }

    /** My day: busy, empty and narrow. */
    @Test
    fun myDay() {
        assumeTrue(folder != null)
        onWindowThread {
            fun ImageComposeScene.open(width: Int) { click(width - 389f, 40f); clock(900) }
            for (design in Design.entries) for (light in listOf(true, false)) {
                val look = Settings(theme = if (light) ThemeChoice.LIGHT else ThemeChoice.DARK, design = design)
                draw("myday-${design.name.lowercase()}-$light", full(if (light) 80 else 15, look), 1240, 1400) { scene, _ -> scene.open(1240) }
            }
            val look = Settings(theme = ThemeChoice.LIGHT)
            draw("myday-empty", AppModel(PlannerState(lastDay = today, settings = look), today), 1240, 1000) { scene, _ -> scene.open(1240) }
            draw("myday-wide", full(60, look), 1900, 1000) { scene, _ -> scene.open(1688) }
            draw("myday-narrow", full(60, look), 440, 2400) { scene, _ -> scene.click(108f, 79f); clock(900) }
            for (design in listOf(Design.GLASS, Design.CLAY)) draw("myday-forms-${design.name.lowercase()}", full(15, look.copy(design = design)), 1240, 1000) { scene, save ->
                scene.open(1240)
                scene.click(1155f, 258f); scene.click(540f, 529f); clock(900); save("myday-open-${design.name.lowercase()}")
                scene.click(100f, 327f); clock(900)
            }
            draw("myday-settings", full(60, look), 1240, 2300) { scene, _ -> scene.click(1240f - 78f, 40f); clock(900) }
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
            for ((n, screen) in listOf("week", "voyage", "patterns", "settings").withIndex()) for (light in listOf(false, true)) {
                draw("$screen-${if (light) "light" else "dark"}", model(60, dark.copy(theme = if (light) ThemeChoice.LIGHT else ThemeChoice.DARK))) { scene, _ ->
                    scene.click(1240f - listOf(318f, 244f, 162f, 78f)[n], 40f)
                    clock(900)
                }
            }
            draw("settings-more", model(60, dark), 1240, 1560) { scene, _ -> scene.click(1240f - 78f, 40f); clock(900) }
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
                }, 1240, 1300) { scene, _ -> scene.click(1240f - 244f, 40f); clock(900) }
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
            draw("voyage-narrow", model(100, dark).also { it.replaceAll(it.state.copy(sailed = 80, wearing = setOf(Gift.FLOWER, Gift.SCARF))); it.note = null }, 520, 1500) { scene, _ -> scene.click(213f, 79f); clock(900) }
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
            for (design in Design.entries) {
                val name = design.name.lowercase()
                val model = model(100, Settings(theme = ThemeChoice.LIGHT, design = design))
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

    /** The same for a busy My day, while habits are ticked and after that. */
    @Test
    fun myDayFrames() {
        assumeTrue(folder != null)
        onWindowThread {
            ImageComposeScene(1, 1).close() // Sets up the drawing that the scenes below need.
            val report = Design.entries.map { design ->
                val model = full(80, Settings(theme = ThemeChoice.DARK, design = design))
                val frames = FrameRecomposer(Dispatchers.Unconfined) { }
                val scene = CanvasLayersComposeScene(frames, Density(1f), size = IntSize(1240, 1400))
                scene.setContent { App(model, computer) }
                var now = 0L
                fun frame(): Double {
                    val start = System.nanoTime()
                    frames.performFrame(now)
                    scene.measureAndLayout()
                    PictureRecorder().use { scene.draw(it.beginRecording(Rect.makeWH(1240f, 1400f)).asComposeCanvas()); it.finishRecordingAsPicture().close() }
                    now += 16_000_000
                    return (System.nanoTime() - start) / 1e6
                }
                frame()
                for (type in listOf(PointerEventType.Move, PointerEventType.Press, PointerEventType.Release)) scene.sendPointerEvent(type, Offset(851f, 40f))
                repeat(150) { if (it % 15 == 0) model.tickHabit(model.state.habits[0], today); frame() }
                val moving = List(60) { if (it % 15 == 0) model.tickHabit(model.state.habits[0], today); frame() }.sorted()
                repeat(60) { frame() }
                val calm = List(60) { frame() }.sorted()
                scene.close(); frames.close()
                "%s ticking: usual %.1f, slowest %.1f ms. calm: usual %.1f ms\n".format(design, moving[30], moving.last(), calm[30])
            }
            folder!!.resolve("myday-frames.txt").toFile().writeText(report.joinToString(""))
        }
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
}
