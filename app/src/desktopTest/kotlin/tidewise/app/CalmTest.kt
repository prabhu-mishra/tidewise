package tidewise.app

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.jetbrains.skiko.MainUIDispatcher
import tidewise.core.PlannerState
import kotlin.test.Test
import kotlin.test.assertTrue

/** Calm water must not keep the computer busy. */
class CalmTest : AppTesting() {
    @OptIn(ExperimentalComposeUiApi::class)
    private fun framesInTwoSeconds(): Int = runBlocking(MainUIDispatcher) {
        val model = AppModel(PlannerState(lastDay = today), today)
        val scene = ImageComposeScene(900, 700, Density(1f), coroutineContext) { App(model, computer) }
        try {
            suspend fun framesIn(millis: Long): Int {
                val start = System.nanoTime()
                var frames = 0
                while (System.nanoTime() - start < millis * 1_000_000) {
                    if (scene.hasInvalidations()) { scene.render(System.nanoTime()); frames++ }
                    delay(5)
                }
                return frames
            }
            framesIn(1500)
            framesIn(2000)
        } finally { scene.close() }
    }

    @Test
    fun calmWaterRestsBetweenItsSteps() {
        val frames = framesInTwoSeconds()
        assertTrue(frames in 10..36, "$frames frames in two seconds")
    }
}
