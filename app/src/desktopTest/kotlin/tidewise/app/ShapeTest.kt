package tidewise.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import tidewise.core.Corners
import tidewise.core.Design
import tidewise.core.Water
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShapeTest {
    /** How many pixels of the corner are left free, going down the left edge. */
    @OptIn(ExperimentalComposeUiApi::class)
    private fun corner(design: Design, corners: Corners, content: @Composable () -> Unit): Int {
        var free = 0
        SwingUtilities.invokeAndWait {
            ImageComposeScene(200, FIELD.value.toInt(), Density(1f)) {
                TideTheme(lookFor(Water.LAGOON, 60f, false), still = true, design = design, corners = corners) {
                    Box(Modifier.fillMaxSize().background(Color.Magenta)) { content() }
                }
            }.use { scene ->
                val pixels = scene.render().toComposeImageBitmap().toPixelMap()
                free = (0 until pixels.height / 2).takeWhile { pixels[1, it] == Color.Magenta }.size
            }
        }
        return free
    }

    @Test
    fun aBoxForTextAndAButtonHaveTheSameCorners() {
        val seen = mutableSetOf<Int>()
        // Clay has a soft shade around it, so its edge cannot be measured like this.
        for (design in listOf(Design.GLASS, Design.PAPER)) for (corners in Corners.entries) {
            val box = corner(design, corners) { Field("", {}, Modifier.width(200.dp)) }
            for (weight in listOf(Weight.STRONG, Weight.PLAIN)) assertEquals(box.toFloat(), corner(design, corners) { Action("Add", {}, Modifier.width(200.dp).height(FIELD), weight = weight) }.toFloat(), 1f, "$design $corners $weight")
            seen += box
        }
        assertTrue(seen.size >= 3, "The setting changes nothing: $seen")
    }
}
