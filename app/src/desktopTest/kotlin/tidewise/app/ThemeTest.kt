package tidewise.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertTrue

class ThemeTest {
    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun textIsReadableAtEveryTide() {
        for (dark in listOf(true, false)) for (energy in 0..100) {
            val c = tideColors(energy.toFloat(), dark)
            val pairs = mapOf(
                "accent" to (c.primary to c.background), "button" to (c.onPrimary to c.primary), "text" to (c.onSurface to c.surfaceContainer),
                "small text" to (c.onSurfaceVariant to c.surfaceContainerHigh), "small text on panel" to (c.onSurfaceVariant to c.surfaceContainer),
                "small text on important" to (c.onSurfaceVariant to c.primaryContainer), "important" to (c.onPrimaryContainer to c.primaryContainer),
            )
            for ((name, pair) in pairs) {
                val ratio = contrast(pair.first, pair.second)
                assertTrue(ratio >= 4.5f, "$name at $energy, dark=$dark: $ratio")
            }
        }
    }
}
