package tidewise.app

import androidx.compose.foundation.background
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import tidewise.core.Corners
import tidewise.core.Design
import tidewise.core.Letters
import tidewise.core.Water

/** A base colour, and one accent each for low, middle and high tide. */
private class Palette(val base: Color, val low: Color, val middle: Color, val high: Color) {
    /** Each level keeps its own clear colour. They blend only just before the next level starts. */
    fun accent(energy: Float): Color =
        if (energy < 50f) lerp(low, middle, ((energy - 27f) / 8f).coerceIn(0f, 1f)) else lerp(middle, high, ((energy - 62f) / 8f).coerceIn(0f, 1f))
}

private fun palette(base: Long, low: Long, middle: Long, high: Long) = Palette(Color(base), Color(low), Color(middle), Color(high))

private fun paletteOf(water: Water, dark: Boolean): Palette = when (water) {
    Water.LAGOON -> if (dark) palette(0xFF11191C, 0xFFB9A8FF, 0xFFF4D06F, 0xFF63D2C6) else palette(0xFFF0F6F6, 0xFF6048AE, 0xFF735400, 0xFF07645F)
    Water.KELP -> if (dark) palette(0xFF141A12, 0xFFC6B6DE, 0xFFF0B95C, 0xFFA5D272) else palette(0xFFF3F6EC, 0xFF624F78, 0xFF7C5000, 0xFF35611A)
    Water.SALT -> if (dark) palette(0xFF1D151A, 0xFFC1B8EA, 0xFFFFB38D, 0xFFFFA1C1) else palette(0xFFFBF2F5, 0xFF5E5385, 0xFF984322, 0xFF9C2A5A)
    Water.GLOW -> if (dark) palette(0xFF0C1324, 0xFFABA9FF, 0xFF61CBEA, 0xFF7DB1FF) else palette(0xFFEFF4FC, 0xFF4346A8, 0xFF185F7F, 0xFF0A56B0)
    Water.FOG -> if (dark) palette(0xFF171A1C, 0xFFB8BECB, 0xFFC0CACC, 0xFFAFCBDC) else palette(0xFFF1F4F5, 0xFF535966, 0xFF4F5A5D, 0xFF365567)
}

/** The scene behind the window, and the glass in front of it. */
@Immutable
data class SeaColors(val sky: Color, val sea: Color, val sun: Color, val tint: Color, val edge: Color, val card: Color, val link: Color)

val LocalSea = staticCompositionLocalOf<SeaColors> { error("Used outside TideTheme") }

@Immutable
data class Look(val scheme: ColorScheme, val sea: SeaColors)

fun lookFor(water: Water, energy: Float, dark: Boolean): Look {
    val colors = paletteOf(water, dark)
    val accent = colors.accent(energy)
    val base = lerp(colors.base, accent, 0.03f)
    fun over(part: Float) = lerp(base, accent, part)
    fun lifted(part: Float) = lerp(base, Color.White, part)
    return if (dark) {
        val text = Color(0xFFEDF1F1)
        Look(
            darkColorScheme(
                primary = accent, onPrimary = Color(0xFF11171A), inversePrimary = paletteOf(water, false).accent(energy),
                primaryContainer = over(0.22f), onPrimaryContainer = text,
                background = base, onBackground = text, surface = base, onSurface = text,
                surfaceVariant = lifted(0.06f), onSurfaceVariant = Color(0xFFC8D2D4),
                surfaceContainer = lifted(0.045f), surfaceContainerHigh = lifted(0.10f), surfaceContainerHighest = lifted(0.13f),
                outline = Color(0xFF8A979A), outlineVariant = lifted(0.17f),
            ),
            SeaColors(
                sky = lerp(colors.base, colors.high, 0.07f), sea = lerp(colors.base, colors.high, 0.30f), sun = lerp(colors.base, colors.middle, 0.35f),
                tint = lifted(0.045f).copy(alpha = 0.70f), edge = Color.White.copy(alpha = 0.26f), card = Color.White.copy(alpha = 0.075f), link = accent,
            ),
        )
    } else {
        val text = Color(0xFF172022)
        Look(
            lightColorScheme(
                primary = accent, onPrimary = Color.White, inversePrimary = paletteOf(water, true).accent(energy),
                primaryContainer = lerp(Color.White, paletteOf(water, true).accent(energy), 0.36f), onPrimaryContainer = text,
                background = base, onBackground = text, surface = base, onSurface = text,
                surfaceVariant = over(0.06f), onSurfaceVariant = Color(0xFF414E51),
                surfaceContainer = over(0.055f), surfaceContainerHigh = Color.White, surfaceContainerHighest = over(0.10f),
                outline = Color(0xFF657376), outlineVariant = lerp(base, Color.Black, 0.13f),
            ),
            SeaColors(
                sky = lerp(colors.base, colors.high, 0.09f), sea = lerp(colors.base, colors.high, 0.30f), sun = lerp(colors.base, colors.middle, 0.30f),
                tint = Color.White.copy(alpha = 0.55f), edge = Color.White.copy(alpha = 0.95f), card = Color.White.copy(alpha = 0.78f), link = accent,
            ),
        )
    }
}

/** How many days Today shows, each as one layer of water. */
const val LAYERS = 5

/** The colour of each layer, from just under the surface to the deepest. It is water in every theme, so it does not follow the tide. */
fun depths(water: Water, dark: Boolean): List<Color> {
    val color = paletteOf(water, dark = false).high
    val (first, last) = if (dark) lerp(color, Color(0xFF050E15), 0.52f) to lerp(color, Color(0xFF03090E), 0.93f)
    else lerp(color, Color.Black, 0.07f) to lerp(color, Color(0xFF04121C), 0.74f)
    return List(LAYERS) { lerp(first, last, it / (LAYERS - 1f)) }
}

/** Where the light still reaches. */
fun surfaceOf(water: Water, dark: Boolean): Color = lerp(depths(water, dark).first(), paletteOf(water, dark = true).high, if (dark) 0.24f else 0.38f)

/** For what lies straight on the water. Always light on dark. */
fun Look.onWater() = Look(
    scheme.copy(
        onSurface = Color.White, onBackground = Color.White, onSurfaceVariant = Color(0xFFF0F6F7),
        outline = Color.White.copy(alpha = 0.62f), outlineVariant = Color.White.copy(alpha = 0.26f),
    ),
    sea.copy(card = Color.White.copy(alpha = 0.10f), edge = Color.White.copy(alpha = 0.26f), link = lerp(scheme.primary, Color.White, 0.8f)),
)

/** Both looks of Today: cards belong to the page, the rest lies on the water. */
@Immutable
class Looks(val page: Look, val water: Look, val depths: List<Color>, val surface: Color, val dark: Boolean)

val LocalLooks = staticCompositionLocalOf<Looks> { error("Used outside TideTheme") }

/** True where panels lie on the water and there is nothing to blur behind them. */
val LocalWet = staticCompositionLocalOf { false }

@Composable
fun OnWater(content: @Composable () -> Unit) = Within(LocalLooks.current.water, true, content)

/**
 * A task in a [layer]. In the light theme it is like paper. A [sunken] one is only suggested for its day, so it has the colour of the water.
 * Both are solid, because cards glide over each other.
 */
@Composable
fun OnCard(sunken: Boolean, layer: Int, content: @Composable () -> Unit) {
    val looks = LocalLooks.current
    val design = LocalDesign.current
    val look = remember(looks, design, sunken, layer) { looks.card(design, sunken, layer) }
    CompositionLocalProvider(LocalDepth provides Depth(layer, looks.depths[layer])) { Within(look, true, content) }
}

fun Looks.card(design: Design, sunken: Boolean, layer: Int): Look {
    val depth = depths[layer]
    val own = page.onPaper(water.scheme.primary, depths.first(), dark)
    fun Look.of(card: Color, done: Color = scheme.surfaceContainer, important: Color = scheme.primaryContainer) =
        copy(scheme = scheme.copy(surfaceContainer = done, primaryContainer = important), sea = sea.copy(card = card))
    return when (design) {
        Design.PAPER -> (if (sunken) water else own).let { it.of(it.sea.card.compositeOver(depth)) }
        // The water is drawn behind these, so they can let it through.
        Design.GLASS -> when {
            sunken -> water.of(Color.White.copy(alpha = 0.085f))
            dark -> own.of(Color.White.copy(alpha = 0.09f), Color.White.copy(alpha = 0.04f), own.scheme.primaryContainer.copy(alpha = 0.72f))
            else -> own.of(lerp(Color.White, surface, 0.10f).copy(alpha = 0.86f), lerp(Color.White, surface, 0.16f).copy(alpha = 0.80f), own.scheme.primaryContainer.copy(alpha = 0.92f))
        }
        Design.CLAY -> when {
            sunken -> water.of(lerp(depth, Color.White, 0.13f))
            dark -> own.of(lerp(depth, Color.White, 0.13f), lerp(depth, Color.White, 0.06f), lerp(own.scheme.primaryContainer, Color.White, 0.03f))
            else -> own.of(lerp(Color.White, surface, 0.14f), lerp(Color.White, surface, 0.32f))
        }
    }
}

/** The page as each design needs it. By day, glass and clay have milky colours of the same water. */
fun Look.madeOf(design: Design, water: Water, dark: Boolean): Look {
    val bright = paletteOf(water, dark = true)
    fun milky(color: Color, part: Float) = lerp(Color.White, color, part)
    if (design == Design.PAPER || design == Design.GLASS && dark) return this
    if (design == Design.GLASS) return copy(scheme.copy(surfaceContainer = milky(bright.high, 0.10f)), sea.copy(sky = milky(bright.high, 0.20f), sea = milky(bright.high, 0.58f), sun = milky(bright.middle, 0.75f)))
    return if (dark) copy(
        scheme = scheme.copy(surfaceContainer = lerp(scheme.background, sea.sea, 0.62f)),
        sea = sea.copy(card = Color.White.copy(alpha = 0.07f)),
    ) else copy(
        scheme = scheme.copy(surfaceContainer = milky(bright.high, 0.27f), background = milky(bright.high, 0.16f)),
        sea = sea.copy(sky = milky(bright.high, 0.16f), sea = milky(bright.high, 0.52f), sun = milky(bright.middle, 0.70f), card = Color.White.copy(alpha = 0.74f)),
    )
}

fun Look.onPaper(accent: Color, layer: Color, dark: Boolean) =
    if (dark) Look(scheme.copy(primaryContainer = lerp(lerp(layer, Color.White, 0.06f), accent, 0.20f), surfaceContainer = lerp(layer, Color.White, 0.05f), onSurfaceVariant = Color(0xFFDCE6E8), outline = Color(0xFFA9B7BA)), sea)
    else Look(scheme.copy(primaryContainer = lerp(Color.White, accent, 0.36f)), sea.copy(card = Color.White.copy(alpha = 0.95f)))

@Composable
private fun Within(look: Look, wet: Boolean, content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = look.scheme) {
        CompositionLocalProvider(LocalSea provides look.sea, LocalWet provides wet, LocalContentColor provides look.scheme.onSurface, content = content)
    }

/** A step between two looks, for changing theme. */
fun blend(from: Look, to: Look, part: Float): Look {
    if (part >= 1f) return to
    fun mix(pick: Look.() -> Color) = lerp(from.pick(), to.pick(), part)
    return Look(
        to.scheme.copy(
            primary = mix { scheme.primary }, onPrimary = mix { scheme.onPrimary },
            primaryContainer = mix { scheme.primaryContainer }, onPrimaryContainer = mix { scheme.onPrimaryContainer },
            background = mix { scheme.background }, onBackground = mix { scheme.onBackground },
            surface = mix { scheme.surface }, onSurface = mix { scheme.onSurface }, onSurfaceVariant = mix { scheme.onSurfaceVariant },
            surfaceContainer = mix { scheme.surfaceContainer }, surfaceContainerHigh = mix { scheme.surfaceContainerHigh },
            surfaceContainerHighest = mix { scheme.surfaceContainerHighest },
            outline = mix { scheme.outline }, outlineVariant = mix { scheme.outlineVariant },
        ),
        SeaColors(mix { sea.sky }, mix { sea.sea }, mix { sea.sun }, mix { sea.tint }, mix { sea.edge }, mix { sea.card }, mix { sea.link }),
    )
}

private fun typeOf(fonts: Fonts): Typography {
    /** The round letters have tall lines, made for many scripts. This keeps them close to their neighbours. */
    fun title(size: Float, line: Float, weight: FontWeight = FontWeight.SemiBold) = TextStyle(
        fontFamily = fonts.title, fontSize = (size * fonts.scale).sp, lineHeight = line.sp, fontWeight = weight,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

    fun text(size: Float, line: Float, weight: FontWeight = FontWeight.Normal) =
        TextStyle(fontFamily = fonts.text, fontSize = (size * fonts.scale).sp, lineHeight = line.sp, fontWeight = weight)

    return Typography(
        displayLarge = title(76f, 78f, FontWeight.Bold), displayMedium = title(52f, 56f), displaySmall = title(40f, 44f),
        headlineLarge = title(34f, 38f), headlineMedium = title(29f, 34f), headlineSmall = title(25f, 30f),
        titleLarge = title(25f, 30f, FontWeight.Bold), titleMedium = title(18.5f, 24f), titleSmall = title(16f, 21f),
        bodyLarge = text(17f, 23f), bodyMedium = text(15.5f, 21f), bodySmall = text(14f, 18.5f),
        labelLarge = text(15.5f, 20f, FontWeight.Medium), labelMedium = text(14f, 18f, FontWeight.Medium), labelSmall = text(13f, 17f, FontWeight.Medium),
    )
}

@Composable
fun TideTheme(look: Look, still: Boolean, design: Design = Design.GLASS, corners: Corners = Corners.MATCH, letters: Letters = Letters.ROUND, content: @Composable () -> Unit) {
    val rounding = roundingOf(design, corners)
    MaterialTheme(colorScheme = look.scheme, shapes = remember(rounding) { rounding.shapes() }, typography = remember(letters) { typeOf(fontsOf(letters)) }) {
        CompositionLocalProvider(LocalSea provides look.sea, LocalStill provides still, LocalDesign provides design, LocalRounding provides rounding, content = content)
    }
}
