package tidewise.core

import kotlinx.datetime.LocalTime

/**
 * How the sky looks at some time. The first four add up to 1.
 * [sun] and [moon] go from 0 when they rise to 1 when they set, and are null while they are down.
 */
data class Daylight(val dawn: Float, val day: Float, val dusk: Float, val night: Float, val sun: Float?, val moon: Float?)

private enum class Sky { DAWN, DAY, DUSK, NIGHT }

/** Minutes after midnight, and the sky that is complete then. The place is not known, so this is the same all year. */
private val MOMENTS = listOf(
    0 to Sky.NIGHT, 285 to Sky.NIGHT, 375 to Sky.DAWN, 480 to Sky.DAY, 1005 to Sky.DAY, 1095 to Sky.DUSK, 1200 to Sky.NIGHT, 1440 to Sky.NIGHT,
)
private const val SUNRISE = 330
private const val SUNSET = 1140
private const val MOONRISE = 1155
private const val MOONSET = 315 + 1440

fun daylight(time: LocalTime): Daylight {
    val minute = time.toSecondOfDay() / 60f
    val next = MOMENTS.indexOfFirst { it.first > minute }
    val (from, before) = MOMENTS[next - 1]
    val (to, after) = MOMENTS[next]
    val part = (minute - from) / (to - from)
    fun share(sky: Sky) = (if (before == sky) 1 - part else 0f) + (if (after == sky) part else 0f)
    fun way(start: Int, end: Int) = (((if (minute < start && end > 1440) minute + 1440 else minute) - start) / (end - start)).takeIf { it in 0f..1f }
    return Daylight(share(Sky.DAWN), share(Sky.DAY), share(Sky.DUSK), share(Sky.NIGHT), way(SUNRISE, SUNSET), way(MOONRISE, MOONSET))
}
