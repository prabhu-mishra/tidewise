package tidewise.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tidewise.core.DayPart
import tidewise.core.Sign
import kotlin.math.sin

private fun ring(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z "
private fun block(x: Float, y: Float, w: Float, h: Float, r: Float) =
    "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${-(w - 2 * r)}a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}z "

/** Our own icons, on a square of 24. Water stands in the [vessel], and the [lines] have none. */
enum class Icon(private val vessel: String, private val lines: String = "") {
    // Screens
    TODAY(ring(12f, 9.4f, 4.6f), "M12 2.2v.6M4.9 9.4h-.7M19.8 9.4h-.7M7 4.4l-.4-.4M17 4.4l.4-.4M3 17.4c1.5-1.3 3-1.3 4.5 0s3 1.3 4.5 0 3-1.3 4.5 0 3 1.3 4.5 0M6 21c1-.9 2-.9 3 0s2 .9 3 0 2-.9 3 0 2 .9 3 0"),
    MY_DAY(ring(12f, 12f, 8.7f), "M8.2 12.3l2.7 2.7 5.2-5.7"),
    CALENDAR(block(3.5f, 5f, 17f, 15.5f, 3f), "M8 3v4M16 3v4M3.5 10.2h17"),
    NOTES("M7.2 3.5h6.8l5.5 5.5v8.8a2.7 2.7 0 0 1-2.7 2.7H7.2a2.7 2.7 0 0 1-2.7-2.7V6.2a2.7 2.7 0 0 1 2.7-2.7z", "M14 3.8v5.2h5.2M8.5 13h7M8.5 16.7h4.5"),
    VOYAGE("M3.5 15.5h17l-2.4 4a2.2 2.2 0 0 1-1.9 1H7.8a2.2 2.2 0 0 1-1.9-1z M12.8 3.5l6.2 9h-6.2z", "M10 6.8l-3.7 5.7H10z"),
    LOGBOOK("M12 6.6C10 4.9 7 4.4 3.5 4.9v13c3.5-.5 6.5 0 8.5 1.7 2-1.7 5-2.2 8.5-1.7v-13C17 4.4 14 4.9 12 6.6z", "M12 6.6v13"),
    SETTINGS(ring(8.5f, 6f, 2.4f) + ring(15.5f, 12f, 2.4f) + ring(9.5f, 18f, 2.4f), "M3.5 6h2.4M11 6h9.5M3.5 12h9.5M18 12h2.5M3.5 18h3.5M12 18h8.5"),

    // Parts and panels
    POOLS(ring(7f, 7f, 3.4f) + ring(17f, 7f, 3.4f) + ring(7f, 17f, 3.4f) + ring(17f, 17f, 3.4f)),
    BARS(block(3.5f, 11.5f, 4.4f, 9f, 1.8f) + block(9.8f, 7f, 4.4f, 13.5f, 1.8f) + block(16.1f, 3.5f, 4.4f, 17f, 1.8f)),
    HOURGLASS("M6.5 3.5h11c0 4.6-3.3 6-4 8.5.7 2.5 4 3.9 4 8.5h-11c0-4.6 3.3-6 4-8.5-.7-2.5-4-3.9-4-8.5z", "M5 3.5h14M5 20.5h14"),
    LIST(block(3.5f, 4.5f, 17f, 6.2f, 3f) + block(3.5f, 13.5f, 17f, 6.2f, 3f), "M10 7.6h6M10 16.6h4"),
    BELL("M12 4a5.6 5.6 0 0 0-5.6 5.6c0 4-1.2 5.5-2.2 6.9h15.6c-1-1.4-2.2-2.9-2.2-6.9A5.6 5.6 0 0 0 12 4z", "M12 4V2.7M9.9 19.5a2.2 2.2 0 0 0 4.2 0"),
    WINDOW(block(3.5f, 4.5f, 17f, 15f, 3f), "M3.5 9h17M6.7 6.8h.01M9.2 6.8h.01"),
    LETTERS(ring(16.8f, 15.8f, 3.6f), "M20.4 12.2v7.2M2.8 19.4l4.7-14.5 4.5 13.7M4.3 14.7h5.9"),
    PIN("M9 3.5h6l-.8 6.3 3.3 3.2v1.5h-11V13l3.3-3.2z", "M12 14.5v6"),

    SEARCH(ring(10.4f, 10.4f, 6.9f), "M15.5 15.5l5 5"),
    TIDE(block(3.5f, 3.5f, 17f, 17f, 4.5f), "M3.5 9.5c1.4-1.3 2.8-1.3 4.25 0s2.8 1.3 4.25 0 2.8-1.3 4.25 0 2.8 1.3 4.25 0"),
    SHELL("M12 20.3C6.5 17.5 3.3 13.6 3.3 10a8.7 6.6 0 0 1 17.4 0c0 3.6-3.2 7.5-8.7 10.3z", "M12 20V3.6M12 20C9 15 7.5 11 7.7 5.2M12 20c3-5 4.5-9 4.3-14.8"),
    BOTTLE("M9.7 3.5h4.6v4.3c0 1.7 2.9 2.6 2.9 5.4v5.3a2 2 0 0 1-2 2H8.8a2 2 0 0 1-2-2v-5.3c0-2.8 2.9-3.7 2.9-5.4z", "M9.2 5.8h5.6M9.8 13.7h4.4M9.8 16.7h2.6"),
    CLOCK(ring(12f, 12f, 8.7f), "M12 7v5.2l3.4 2"),
    CART("M5.9 7.5h14.6l-1.7 6.6a2 2 0 0 1-1.9 1.5H9.4a2 2 0 0 1-1.9-1.5z " + ring(9.8f, 19.4f, 1.3f) + ring(16.6f, 19.4f, 1.3f), "M2.8 4h1.5a1 1 0 0 1 1 .8l.6 2.7"),
    COIN(ring(12f, 12f, 8.7f), "M8.7 7.6h6.6M8.7 10.4h6.6M8.7 7.6h1.8a2.75 2.75 0 0 1 0 5.5H8.7l4.6 4"),
    CAKE(block(4f, 11f, 16f, 9.2f, 2.2f), "M4 14.6c1.35 1.5 2.65 1.5 4 0 1.35 1.5 2.65 1.5 4 0 1.35 1.5 2.65 1.5 4 0 1.35 1.5 2.65 1.5 4 0M12 11V7.6M12 4.9V3.8"),

    // To choose for habits and trackers
    DROP("M12 3.2c3.7 4.6 6.2 7.7 6.2 11a6.2 6.2 0 0 1-12.4 0c0-3.3 2.5-6.4 6.2-11z"),
    CUP("M4.5 8.5h12v6.2a4.8 4.8 0 0 1-4.8 4.8H9.3a4.8 4.8 0 0 1-4.8-4.8z", "M16.5 10h1.3a2.5 2.5 0 0 1 0 5h-1.5M8.3 5.5V3.8M12.7 5.5V3.8"),
    POT("M5 10h14v5.8a4 4 0 0 1-4 4H9a4 4 0 0 1-4-4z", "M2.7 12H5M19 12h2.3M9 7c0-1.7 1.4-1.7 1.4-3.4M13.5 7c0-1.7 1.4-1.7 1.4-3.4"),
    APPLE("M12 8.3c-1.8-1.3-3.6-1.5-5-.6-2.1 1.3-2.6 4.1-1.6 7.3C6.3 18 8.2 20.3 10 20.3c.8 0 1.2-.4 2-.4s1.2.4 2 .4c1.8 0 3.7-2.3 4.6-5.3 1-3.2.5-6-1.6-7.3-1.4-.9-3.2-.7-5 .6z", "M12 8.3c0-2.2.8-3.8 2.7-4.7"),
    PILL("M12.9 5.4a4 4 0 0 1 5.7 5.7l-7.5 7.5a4 4 0 0 1-5.7-5.7z", "M9.2 9.2l5.7 5.7"),
    HEART("M12 20C6.5 16 3.3 12.9 3.3 9.2A4.7 4.7 0 0 1 12 6.7a4.7 4.7 0 0 1 8.7 2.5c0 3.7-3.2 6.8-8.7 10.8z"),
    SMILE(ring(12f, 12f, 8.7f), "M8.3 14c1.9 2.5 5.5 2.5 7.4 0M9 9.3v.6M15 9.3v.6"),
    SUN(ring(12f, 12f, 4.6f), "M12 2.8v1.7M12 19.5v1.7M2.8 12h1.7M19.5 12h1.7M5.5 5.5l1.2 1.2M17.3 17.3l1.2 1.2M18.5 5.5l-1.2 1.2M6.7 17.3l-1.2 1.2"),
    MOON("M19.9 14.3A8.2 8.2 0 1 1 9.7 4.1a6.6 6.6 0 0 0 10.2 10.2z"),
    BED("M3.5 12.5h14.5a2.5 2.5 0 0 1 2.5 2.5v2.5h-17z", "M3.5 5.5v14.5M20.5 17.5v2.5M3.5 9.5h5a2.5 2.5 0 0 1 2.5 2.5v.5"),
    HOUSE("M4.3 10.8L12 4l7.7 6.8v7.7a1.7 1.7 0 0 1-1.7 1.7H6a1.7 1.7 0 0 1-1.7-1.7z", "M9.7 20v-5.2h4.6V20"),
    LEAF("M19.7 4.3c.9 8.2-2.5 14.3-8.7 14.3a5.9 5.9 0 0 1-5.9-6.1C5.3 6.9 11 4.1 19.7 4.3z", "M4 20.7c2-5 5-8.3 9.7-10.5"),
    FLOWER("M6.3 4.7c2 .4 3.7 1.3 5.7 3.8 2-2.5 3.7-3.4 5.7-3.8.7 5.5-1.5 9.3-5.7 9.3S5.6 10.2 6.3 4.7z", "M12 14v7M12 19.5c1.4-2.2 3-2.8 5.2-2.8"),
    PAW("M12 12.3c2.9 0 5.2 2.7 5.2 5.1 0 2.1-1.6 2.7-3.1 2.4-1.4-.3-2.8-.3-4.2 0-1.5.3-3.1-.3-3.1-2.4 0-2.4 2.3-5.1 5.2-5.1z " + ring(5f, 11.2f, 1.7f) + ring(9.2f, 6.6f, 1.9f) + ring(14.8f, 6.6f, 1.9f) + ring(19f, 11.2f, 1.7f)),
    FISH("M3 12c3-4.8 8.8-6 13-1.6l4.5-3.2v9.6L16 13.6C11.8 18 6 16.8 3 12z", "M7.7 11.3h.01"),
    SHOE("M3.5 7.3c1.6 1.1 3.5 1.1 5-.1l4.3 5 5.3 1.6a3.3 3.3 0 0 1 2.4 3.2v1.5H5a1.5 1.5 0 0 1-1.5-1.5z", "M3.7 15.3h7l2 .2M10.3 11.3l1.5-1.3"),
    BIKE(ring(6f, 15.7f, 3.6f) + ring(18f, 15.7f, 3.6f), "M6 15.7l3.3-7h6.2l2.5 7M9.3 8.7l3 7 3.2-7M7.8 6.7h2.8M15.5 8.7l-.9-3h2.6"),
    DUMBBELL(block(4.4f, 6.5f, 4.2f, 11f, 1.6f) + block(15.4f, 6.5f, 4.2f, 11f, 1.6f), "M8.6 12h6.8M2.3 10v4M21.7 10v4"),
    BOOK("M6.7 3.5h11.6v17H6.7a2.2 2.2 0 0 1-2.2-2.2V5.7a2.2 2.2 0 0 1 2.2-2.2z", "M4.7 17.5a2.2 2.2 0 0 1 2-1.3h11.6M9 7.7h5"),
    PEN("M15.9 4.1l4 4L8.5 19.5l-5 1 1-5z", "M13.2 6.8l4 4"),
    MUSIC(ring(6.7f, 17.3f, 2.9f) + ring(16.9f, 15.3f, 2.9f), "M9.6 17.3V6.5l10.2-2.3v11.1"),
    PHONE(block(6.8f, 2.8f, 10.4f, 18.4f, 2.4f), "M10.8 18h2.4"),
    STAR("M12 3.6l2.5 5.2 5.7.8-4.1 4 1 5.7-5.1-2.7-5.1 2.7 1-5.7-4.1-4 5.7-.8z"),
    BOX("M4 9.5h16v8.7a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2z", "M4 9.5l1.7-4a2 2 0 0 1 1.8-1.2h9a2 2 0 0 1 1.8 1.2l1.7 4M10 13.2h4"),
    ;

    val body: Path by lazy { PathParser().parsePathString(vessel).toPath() }
    val extra: Path by lazy { PathParser().parsePathString(lines).toPath() }
}

val Sign.icon: Icon get() = Icon.valueOf(name)

fun Sign.label(): String = name.lowercase().replaceFirstChar(Char::uppercase)

val DayPart.icon: Icon get() = when (this) {
    DayPart.TIME_LEFT -> Icon.CLOCK
    DayPart.WEEK -> Icon.CALENDAR
    DayPart.HABITS -> Icon.POOLS
    DayPart.SELF_CARE -> Icon.HEART
    DayPart.MEDICINE -> Icon.PILL
    DayPart.FITNESS -> Icon.DUMBBELL
    DayPart.TRACKERS -> Icon.BARS
    DayPart.COMING_UP -> Icon.HOURGLASS
    DayPart.TASKS -> Icon.LIST
}

/** The icon for the name of a workout. */
fun sportIcon(name: String): Icon = when (name.trim().lowercase().substringBefore(' ')) {
    "walk", "run", "hike", "jog" -> Icon.SHOE
    "stretch", "yoga" -> Icon.LEAF
    "cycle", "bike" -> Icon.BIKE
    "swim" -> Icon.FISH
    "dance" -> Icon.MUSIC
    else -> Icon.DUMBBELL
}

private const val LOW = 0.46f

/** An icon as large as the words beside it. It says nothing to a screen reader, because the words do. */
@Composable
fun Glyph(icon: Icon, full: Boolean = false, modifier: Modifier = Modifier, size: TextUnit = 20.sp, ink: Color = LocalContentColor.current) {
    val level by animateFloatAsState(if (full) 1f else LOW, if (LocalStill.current) snap() else spring(dampingRatio = 0.5f, stiffness = 160f))
    Canvas(modifier.size(with(LocalDensity.current) { size.toDp() })) { glyph(icon, level, ink) }
}

fun DrawScope.glyph(icon: Icon, level: Float, ink: Color) = scale(size.width / 24f, size.height / 24f, Offset.Zero) {
    val box = icon.body.getBounds()
    val top = box.bottom - box.height * level.coerceIn(0f, 1.1f)
    clipPath(icon.body) {
        drawPath(Path().apply {
            moveTo(0f, 24f)
            for (x in 0..24) lineTo(x.toFloat(), top + if (level < 0.98f) 0.7f * sin(x * 0.75f + level * 9f) else -1f)
            lineTo(24f, 24f)
            close()
        }, ink, alpha = 0.34f)
    }
    val line = Stroke(1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(icon.body, ink, style = line)
    drawPath(icon.extra, ink, style = line)
}

/** All icons to choose from. Pressing the chosen one again takes it away. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SignChoice(chosen: Sign?, onChange: (Sign?) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    val colors = MaterialTheme.colorScheme
    Sign.entries.forEach { sign ->
        val on = sign == chosen
        Box(
            Modifier.size(40.dp).selectable(on, null, touch(MaterialTheme.shapes.small, if (on) colors.onPrimary else colors.primary), role = Role.Checkbox) { onChange(sign.takeIf { !on }) }
                .semantics { contentDescription = sign.label() }.material(if (on) Part.STRONG else Part.CONTROL, MaterialTheme.shapes.small),
            Alignment.Center,
        ) { Glyph(sign.icon, on, size = 22.sp, ink = if (on) colors.onPrimary else colors.onSurface) }
    }
}
