package tidewise.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDateTime
import tidewise.core.plusDays
import kotlin.math.sin

/** Deep, but with the colour of the water in it. */
fun nightSky(colors: ColorScheme): Color = lerp(lerp(colors.background, Color.Black, 0.3f), colors.primary, 0.05f)

/** The otter sleeps and the window is dark. Always drawn with the dark theme. */
@Composable
fun NightScreen(model: AppModel, since: LocalDateTime) {
    val colors = MaterialTheme.colorScheme
    val turn by rememberTurn(speed = 0.35f, restMillis = 70)
    val sky = nightSky(colors)
    val sea = lerp(sky, colors.primary, 0.24f)
    Box(Modifier.fillMaxSize().background(sky)) {
        Canvas(Modifier.fillMaxSize()) {
            for (n in 0 until 34) {
                val at = Offset(size.width * ((n * 0.6180f) % 1f), size.height * 0.52f * ((n * 0.7549f) % 1f))
                drawCircle(Color.White, (0.8f + n % 3 * 0.4f).dp.toPx(), at, alpha = 0.22f + 0.16f * sin(turn * (1 + n % 3) + n))
            }
            val front = Swell(size.height * 0.68f, 7.dp.toPx(), turn, 1f, size.width)
            water(Swell(size.height * 0.665f, 8.dp.toPx(), turn + 2f, 1.3f, size.width), lerp(sky, colors.primary, 0.12f))
            water(front, sea)
            translate(size.width * 0.5f - 20.dp.toPx(), front.y(size.width / 2) + 5.dp.toPx()) {
                rotate(front.tilt(size.width / 2), Offset.Zero) { sleepingOtter(1.7.dp.toPx(), turn) }
            }
            // The front of the water, so the otter lies in it and not on it
            water(Swell(size.height * 0.68f + 15.dp.toPx(), 5.dp.toPx(), turn + 1f, 1.2f, size.width), sea)
        }
        Column(
            Modifier.align(Alignment.TopCenter).padding(horizontal = 24.dp, vertical = 56.dp).widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Good night", style = MaterialTheme.typography.headlineMedium)
            val day = if (since.hour < 5) model.today else model.today.plusDays(1)
            val next = model.openOn(day)
            Text(
                if (next.isEmpty()) "Nothing is planned ${day.label(model.today)}." else "First ${day.label(model.today)}: ${next.first().let { task -> task.title + task.time?.let { ", ${it.label()}" }.orEmpty() }}",
                style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            )
            if (next.size > 1) Text("Then ${next.size - 1} more. They can wait until morning.", color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            Action("I'm still up", model::wake, Modifier.padding(top = 8.dp))
        }
    }
}
