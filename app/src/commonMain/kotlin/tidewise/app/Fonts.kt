package tidewise.app

import androidx.compose.ui.text.font.FontFamily
import tidewise.core.Letters

/** [title] is for titles, numbers and names of days, [text] for everything else. [scale] makes all of them look equally large. */
class Fonts(val title: FontFamily, val text: FontFamily, val scale: Float = 1f)

expect fun fontsOf(letters: Letters): Fonts
