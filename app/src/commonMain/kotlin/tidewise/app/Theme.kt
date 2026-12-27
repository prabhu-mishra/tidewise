package tidewise.app

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Violet at low tide, coral in the middle, teal when high. */
private fun tideColor(energy: Float, low: Color, middle: Color, high: Color): Color {
    val level = (energy / 100f).coerceIn(0f, 1f)
    return if (level < 0.5f) lerp(low, middle, level * 2) else lerp(middle, high, level * 2 - 1)
}

fun tideColors(energy: Float, dark: Boolean): ColorScheme = if (dark) {
    val accent = tideColor(energy, Color(0xFFB9A8FF), Color(0xFFFFA184), Color(0xFF63D2C6))
    val base = lerp(Color(0xFF12171A), accent, 0.04f)
    darkColorScheme(
        primary = accent, onPrimary = Color(0xFF14191C),
        primaryContainer = lerp(base, accent, 0.22f), onPrimaryContainer = Color(0xFFF1F5F5),
        secondaryContainer = lerp(base, accent, 0.22f), onSecondaryContainer = Color(0xFFF1F5F5),
        background = base, onBackground = Color(0xFFE8EDED),
        surface = base, onSurface = Color(0xFFE8EDED),
        surfaceVariant = lerp(base, Color.White, 0.06f), onSurfaceVariant = Color(0xFFAFBABB),
        surfaceContainer = lerp(base, Color.White, 0.045f),
        surfaceContainerHigh = lerp(base, Color.White, 0.10f),
        surfaceContainerHighest = lerp(base, Color.White, 0.13f),
        outline = Color(0xFF7F8C8E), outlineVariant = lerp(base, Color.White, 0.16f),
    )
} else {
    val accent = tideColor(energy, Color(0xFF6650B4), Color(0xFFB4432B), Color(0xFF08706B))
    val base = lerp(Color(0xFFF3F6F6), accent, 0.03f)
    lightColorScheme(
        primary = accent, onPrimary = Color.White,
        primaryContainer = lerp(base, accent, 0.14f), onPrimaryContainer = Color(0xFF1B2426),
        secondaryContainer = lerp(base, accent, 0.14f), onSecondaryContainer = Color(0xFF1B2426),
        background = base, onBackground = Color(0xFF1B2426),
        surface = base, onSurface = Color(0xFF1B2426),
        surfaceVariant = lerp(base, accent, 0.06f), onSurfaceVariant = Color(0xFF4E5C5F),
        surfaceContainer = lerp(base, accent, 0.055f),
        surfaceContainerHigh = Color.White,
        surfaceContainerHighest = lerp(base, accent, 0.10f),
        outline = Color(0xFF6C7A7D), outlineVariant = lerp(base, Color.Black, 0.12f),
    )
}

private val type = Typography().run {
    copy(
        displayLarge = TextStyle(fontSize = 72.sp, lineHeight = 76.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-3).sp),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        bodyLarge = bodyLarge.copy(letterSpacing = 0.sp),
        bodyMedium = bodyMedium.copy(letterSpacing = 0.sp),
        bodySmall = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp),
    )
}

private val shapes = Shapes(
    small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun TideTheme(energy: Float, dark: Boolean, content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = tideColors(energy, dark), shapes = shapes, typography = type, content = content)
