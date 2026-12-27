package tidewise.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import tidewise.core.Water
import kotlin.test.Test
import kotlin.test.assertTrue

class ThemeTest {
    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun textIsReadableInEveryThemeAtEveryTide() {
        val problems = sortedMapOf<String, Float>()
        for (water in Water.entries) for (dark in listOf(true, false)) for (energy in 0..100 step 2) {
            val (c, sea) = lookFor(water, energy.toFloat(), dark)
            fun check(name: String, text: Color, back: Color) {
                val ratio = contrast(text, back)
                if (ratio < 4.5f) problems.merge("$water dark=$dark $name", ratio, ::minOf)
            }
            if (dark && energy == 0) {
                check("text at night", c.onSurface, nightSky(c))
                check("small text at night", c.onSurfaceVariant, nightSky(c))
            }
            check("button", c.onPrimary, c.primary)
            check("important", c.onPrimaryContainer, c.primaryContainer)
            check("small on important", c.onSurfaceVariant, c.primaryContainer)
            for ((place, behind) in mapOf("sky" to sea.sky, "sea" to sea.sea, "sun" to sea.sun)) {
                val edge = sea.edge.copy(alpha = sea.edge.alpha * 0.30f)
                val glass = sea.tint.compositeOver(behind)
                check("headline on $place", c.onBackground, behind)
                for ((name, panel) in mapOf("glass" to glass, "glass edge" to edge.compositeOver(glass), "solid" to c.surfaceContainer)) {
                    check("text on $name over $place", c.onSurface, panel)
                    check("small on $name over $place", c.onSurfaceVariant, panel)
                    check("accent on $name over $place", c.primary, panel)
                    val card = sea.card.compositeOver(panel)
                    check("small on card, $name over $place", c.onSurfaceVariant, card)
                    check("text on card, $name over $place", c.onSurface, card)
                }
            }
        }
        assertTrue(problems.isEmpty(), problems.entries.joinToString("\n", "\n") { "${it.key}: ${it.value}" })
    }
}
