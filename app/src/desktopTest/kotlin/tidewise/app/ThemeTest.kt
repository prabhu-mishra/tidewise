package tidewise.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import kotlinx.datetime.LocalTime
import tidewise.core.Design
import tidewise.core.Water
import tidewise.core.daylight
import kotlin.test.Test
import kotlin.test.assertTrue

class ThemeTest {
    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun wordsOnTheWaterAndTheSkyAreReadable() {
        val problems = sortedMapOf<String, Float>()
        for (water in Water.entries) for (dark in listOf(true, false)) {
            fun check(name: String, text: Color, back: Color, least: Float = 4.5f) {
                val ratio = contrast(text, back)
                if (ratio < least) problems.merge("$water dark=$dark $name", ratio, ::minOf)
            }
            for ((n, layer) in depths(water, dark).withIndex()) for (energy in 0..100 step 5) {
                val (wet, wetSea) = lookFor(water, energy.toFloat(), true).onWater()
                val field = wetSea.card.compositeOver(layer)
                // Tasks never sink to the first layer, so it has no cards with buttons.
                for ((place, back) in listOfNotNull("layer $n" to layer, "card on layer $n" to field, ("button on card on layer $n" to wetSea.card.compositeOver(field)).takeIf { n > 0 })) {
                    check("text on $place", wet.onSurface, back)
                    check("small on $place", wet.onSurfaceVariant, back)
                    check("link on $place", wetSea.link, back)
                }
                check("button", wet.onPrimary, wet.primary)
                val (paper, paperSea) = lookFor(water, energy.toFloat(), dark).onPaper(wet.primary, depths(water, dark).first(), dark)
                for ((place, back) in mapOf("paper on layer $n" to paperSea.card.compositeOver(layer), "important" to paper.primaryContainer, "done" to paper.surfaceContainer)) {
                    check("text on $place", paper.onSurface, back)
                    check("small on $place", paper.onSurfaceVariant, back)
                }
            }
            for (minute in 0 until 1440 step 5) skyOf(daylight(LocalTime(minute / 60, minute % 60)), dark).let { check("name on the sky", it.ink, it.top) }
        }
        assertTrue(problems.isEmpty(), problems.entries.joinToString("\n", "\n") { "${it.key}: ${it.value}" })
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

    /** Every design, against the darkest and the brightest that can be behind the words: a layer, beams of light, a bright edge and the glint. */
    @Test
    fun wordsAreReadableInEveryDesign() {
        val problems = sortedMapOf<String, Float>()
        fun Color.lit(part: Float) = Color.White.copy(alpha = part).compositeOver(this)
        for (design in Design.entries) for (water in Water.entries) for (dark in listOf(true, false)) for (energy in 0..100 step 5) {
            fun check(name: String, text: Color, back: Color) {
                val ratio = contrast(text, back)
                if (ratio < 4.5f) problems.merge("$design $water dark=$dark $name", ratio, ::minOf)
            }
            val glass = design == Design.GLASS
            val page = lookFor(water, energy.toFloat(), dark).madeOf(design, water, dark)
            val looks = Looks(page, lookFor(water, energy.toFloat(), true).onWater(), depths(water, dark), surfaceOf(water, dark), dark)
            val front = if (glass) listOf(0f, SHEEN / 2 + GLOW) else listOf(0f)
            for (layer in 0 until LAYERS) for (beam in if (glass) listOf(0f, 1.15f * RAY * lightAt(layer)) else listOf(0f)) {
                val behind = looks.depths[layer].lit(beam)
                check("name of layer $layer", looks.water.scheme.onSurface, behind)
                check("small on layer $layer", looks.water.scheme.onSurfaceVariant, behind)
                for (sunken in listOfNotNull(false, true.takeIf { layer > 0 })) looks.card(design, sunken, layer).let { (c, sea) ->
                    for (shine in front) for ((name, card) in listOfNotNull("card" to sea.card, ("done" to c.surfaceContainer).takeIf { !sunken }, ("important" to c.primaryContainer).takeIf { !sunken })) {
                        val back = card.compositeOver(behind).lit(shine)
                        check("text on $name, sunken=$sunken", c.onSurface, back)
                        check("small on $name, sunken=$sunken", c.onSurfaceVariant, back)
                    }
                }
            }
            val (c, sea) = page
            for (shine in front) check("button", c.onPrimary, c.primary.lit(shine))
            val tides = (0..10).map { lookFor(water, it * 10f, dark).scheme.primary.copy(alpha = PAST_WATER) }
            for ((place, plain) in mapOf("sky" to sea.sky, "sea" to sea.sea, "sun" to sea.sun)) for (beam in if (glass) listOf(0f, 1.15f * RAY * DRY_LIGHT) else listOf(0f)) {
                val behind = plain.lit(beam)
                check("headline on $place", c.onBackground, behind)
                val panel = if (glass) sea.tint.compositeOver(behind) else c.surfaceContainer
                for (shine in front) for (tide in tides) {
                    check("past day over $place", c.onSurface, tide.compositeOver(sea.card.compositeOver(panel).lit(shine)))
                    check("past day of another month over $place", c.onSurface, tide.compositeOver(panel.lit(shine)))
                }
                for (shine in front) for ((name, back) in mapOf("panel" to panel, "card" to sea.card.compositeOver(if (glass) sea.tint.compositeOver(panel) else panel), "button" to sea.card.compositeOver(panel))) {
                    check("text on $name over $place", c.onSurface, back.lit(shine))
                    check("small on $name over $place", c.onSurfaceVariant, back.lit(shine))
                    // Words in this colour only lie straight on a panel.
                    if (name == "panel") check("accent on $name over $place", c.primary, back.lit(shine))
                }
            }
        }
        assertTrue(problems.isEmpty(), problems.entries.joinToString("\n", "\n") { "${it.key}: ${it.value}" })
    }
}
