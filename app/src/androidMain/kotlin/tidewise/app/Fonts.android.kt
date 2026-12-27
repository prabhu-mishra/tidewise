package tidewise.app

import android.content.res.AssetManager
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import tidewise.core.Letters

/** Set when the app starts, before anything is drawn. */
internal lateinit var assets: AssetManager

private val all = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

/** One file with every weight. */
private fun family(file: String, weights: List<FontWeight> = all) = FontFamily(
    weights.map { Font("fonts/$file", assets, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) },
)

private val round by lazy { Fonts(family("baloo2/Baloo2.ttf", all.drop(1)), family("aneklatin/AnekLatin.ttf", all.dropLast(1))) }
private val simple by lazy { family("figtree/Figtree.ttf").let { Fonts(it, it, 0.94f) } }
private val hand by lazy {
    FontFamily(listOf("Regular" to FontWeight.Normal, "Medium" to FontWeight.Medium, "SemiBold" to FontWeight.SemiBold).map { (name, weight) -> Font("fonts/mali/Mali-$name.ttf", assets, weight) })
        .let { Fonts(it, it, 0.90f) }
}
private val clear by lazy { family("atkinson/AtkinsonHyperlegibleNext.ttf").let { Fonts(it, it, 0.96f) } }

actual fun fontsOf(letters: Letters): Fonts = when (letters) {
    Letters.ROUND -> round
    Letters.SIMPLE -> simple
    Letters.HAND -> hand
    Letters.CLEAR -> clear
}
