package tidewise.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assume.assumeTrue
import tidewise.core.DayCare
import tidewise.core.Mood
import tidewise.core.PlannerState
import tidewise.core.Settings
import tidewise.core.Sleep
import tidewise.core.ThemeChoice
import tidewise.core.Water
import tidewise.core.add
import tidewise.core.changeCare
import tidewise.core.plusDays
import tidewise.core.readTask
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.writeBytes
import kotlin.test.Test

/** Draws the app into pictures for review. Runs only when TIDEWISE_PICTURES names a folder. */
@OptIn(ExperimentalComposeUiApi::class)
class Gallery {
    private val today = LocalDate(2026, 12, 27)
    private val folder = System.getenv("TIDEWISE_PICTURES")?.let(Path::of)
    private var clockMillis = 0L
    private val computer = object : Computer {
        override val place = "/home/you/.local/share/tidewise"
        override fun export() = Unit
        override fun import() = Unit
        override fun time() = LocalDateTime(2026, 12, 27, 22, 30)
        override fun millis() = clockMillis
        override val startsAtLogin = false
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

    @Test
    fun pictures() {
        assumeTrue(folder != null)
        for (water in Water.entries) for (dark in listOf(true, false)) {
            val look = Settings(theme = if (dark) ThemeChoice.DARK else ThemeChoice.LIGHT, water = water)
            draw("theme-${water.name.lowercase()}-${if (dark) "dark" else "light"}", model(if (dark) 50 else 80, look), 1100, 760)
        }
        val dark = Settings(theme = ThemeChoice.DARK)
        for ((n, screen) in listOf("week", "patterns", "settings").withIndex()) for (light in listOf(false, true)) {
            draw("$screen-${if (light) "light" else "dark"}", model(60, dark.copy(theme = if (light) ThemeChoice.LIGHT else ThemeChoice.DARK))) { scene, _ ->
                scene.click(1240f - listOf(238f, 162f, 78f)[n], 40f)
                clock(900)
            }
        }
        draw("settings-more", model(60, dark), 1240, 1560) { scene, _ -> scene.click(1240f - 78f, 40f); clock(900) }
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
            draw("usual-$end", model(60, look).also { it.replaceAll((0..20).fold(it.state) { state, n -> state.changeCare(today.plusDays(-n)) { DayCare(4 + n % 3, mood = Mood.entries[n % 3], moved = 20, focused = 45) } }) }, 1240, 860) { scene, _ -> scene.click(1240f - 162f, 40f); clock(900) }
            draw("care-$end", model(100, look).apply { drink(1); drink(1); drink(1); slept(Sleep.BAD); mood(Mood.EVEN); move(20) }, 1240, 700)
        }
        draw("quick-add", model(60, dark), 610, 140, { QuickAddWindow(it) {} })
        draw("solid", model(15, dark.copy(glass = false)))
        draw("narrow", model(15, dark), 520, 1000)
        draw("tap-done", model(100, dark), 1240, 1000) { scene, save ->
            scene.click(76f, 585f)
            for (at in 1..6) { clock(112); save("tap-$at") }
            clock(900)
        }
    }

    @Test
    fun poses() {
        assumeTrue(folder != null)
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
