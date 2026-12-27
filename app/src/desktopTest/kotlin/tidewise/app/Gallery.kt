package tidewise.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import kotlinx.datetime.LocalDate
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assume.assumeTrue
import tidewise.core.PlannerState
import tidewise.core.Settings
import tidewise.core.ThemeChoice
import tidewise.core.Water
import tidewise.core.add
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
    private val computer = object : Computer {
        override val place = "/home/you/.local/share/tidewise"
        override fun export() = Unit
        override fun import() = Unit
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
        draw("settings-more", model(60, dark), 1240, 1150) { scene, _ -> scene.click(1240f - 78f, 40f); clock(900) }
        draw("quick-add", model(60, dark), 610, 140, { QuickAddWindow(it) {} })
        draw("solid", model(15, dark.copy(glass = false)))
        draw("narrow", model(15, dark), 520, 1000)
        draw("tap-done", model(100, dark), 1240, 1000) { scene, save ->
            scene.click(76f, 585f)
            for (at in 1..6) { clock(112); save("tap-$at") }
            clock(900)
        }
    }
}
