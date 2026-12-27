package tidewise.app

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import tidewise.core.Letters

/** One file with every weight. */
private fun family(file: String, vararg weights: FontWeight = arrayOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)) = FontFamily(
    weights.map { Font("fonts/$file", it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) },
)

private val round by lazy {
    Fonts(family("baloo2/Baloo2.ttf", FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold), family("aneklatin/AnekLatin.ttf", FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold))
}
private val simple by lazy { family("figtree/Figtree.ttf").let { Fonts(it, it, 0.94f) } }
private val hand by lazy {
    FontFamily(Font("fonts/mali/Mali-Regular.ttf", FontWeight.Normal), Font("fonts/mali/Mali-Medium.ttf", FontWeight.Medium), Font("fonts/mali/Mali-SemiBold.ttf", FontWeight.SemiBold))
        .let { Fonts(it, it, 0.90f) }
}
private val clear by lazy { family("atkinson/AtkinsonHyperlegibleNext.ttf").let { Fonts(it, it, 0.96f) } }

actual fun fontsOf(letters: Letters): Fonts = when (letters) {
    Letters.ROUND -> round
    Letters.SIMPLE -> simple
    Letters.HAND -> hand
    Letters.CLEAR -> clear
}
