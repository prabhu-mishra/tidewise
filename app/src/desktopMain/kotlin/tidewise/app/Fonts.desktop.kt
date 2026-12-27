package tidewise.app

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font

/** Each file holds every weight. */
private fun family(file: String, vararg weights: FontWeight) = FontFamily(
    weights.map { Font(file, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) },
)

actual val TitleFont = family("fonts/baloo2/Baloo2.ttf", FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)
actual val TextFont = family("fonts/aneklatin/AnekLatin.ttf", FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold)
