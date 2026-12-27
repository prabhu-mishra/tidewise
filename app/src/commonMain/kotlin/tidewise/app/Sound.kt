package tidewise.app

import tidewise.core.Ambience
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

const val SAMPLE_RATE = 32_000
private const val LOOP_SECONDS = 24

private fun wave(hertz: Double, seconds: Double) = sin(2 * PI * hertz * seconds)

/** Noise with everything above about [hertz] made softer. */
private fun softNoise(random: Random, count: Int, hertz: Double): FloatArray {
    val keep = exp(-2 * PI * hertz / SAMPLE_RATE)
    var last = 0.0
    return FloatArray(count) { last = last * keep + (random.nextDouble() * 2 - 1) * (1 - keep); last.toFloat() }
}

/** Joins the end to the start, so the loop has no click. */
private fun looped(sound: FloatArray, length: Int): FloatArray {
    val fade = sound.size - length
    return FloatArray(length) { i ->
        if (i >= fade) sound[i] else {
            val part = i.toFloat() / fade
            sound[i] * sqrt(part) + sound[length + i] * sqrt(1 - part)
        }
    }
}

private fun FloatArray.level(peak: Float): FloatArray {
    val loudest = maxOf { abs(it) }.coerceAtLeast(1e-6f)
    return FloatArray(size) { this[it] / loudest * peak }
}

/** Sounds are calculated here, so Tidewise needs no recordings. Values are between -1 and 1. */
fun ambienceLoop(kind: Ambience): FloatArray {
    val random = Random(kind.ordinal)
    val length = SAMPLE_RATE * LOOP_SECONDS
    val whole = length + SAMPLE_RATE
    return when (kind) {
        Ambience.NONE -> FloatArray(0)
        Ambience.RAIN -> {
            val high = softNoise(random, whole, 5200.0)
            val low = softNoise(random, whole, 500.0)
            val rain = FloatArray(whole) { high[it] * 0.7f + low[it] * 1.1f }
            repeat(LOOP_SECONDS * 14) {
                val start = random.nextInt(length)
                val pitch = 900.0 + random.nextDouble() * 2200
                val loud = 0.05f + random.nextFloat() * 0.12f
                for (i in 0 until SAMPLE_RATE / 25) {
                    val time = i.toDouble() / SAMPLE_RATE
                    rain[start + i] += (loud * exp(-time * 170) * wave(pitch * (1 + time * 6), time)).toFloat()
                }
            }
            looped(rain, length).level(0.42f)
        }
        Ambience.SEA -> {
            val deep = looped(softNoise(random, whole, 260.0), length).level(1f)
            val foam = looped(softNoise(random, whole, 2600.0), length).level(1f)
            FloatArray(length) { i ->
                val time = i.toDouble() / SAMPLE_RATE
                // Swells of 8 and 12 seconds fit the loop exactly.
                val swell = 0.5 - 0.32 * cos(2 * PI * time / 8) - 0.18 * cos(2 * PI * time / 12)
                (deep[i] * (0.25 + 0.75 * swell) + foam[i] * 0.55 * swell * swell).toFloat()
            }.level(0.5f)
        }
        Ambience.NIGHT -> {
            val air = looped(softNoise(random, whole, 240.0), length).level(0.35f)
            FloatArray(length) { i ->
                val time = i.toDouble() / SAMPLE_RATE
                fun cricket(pitch: Double, every: Double, offset: Double): Double {
                    val place = (time + offset) % every
                    if (place > 0.42) return 0.0
                    val pulse = sin(PI * ((place * 26) % 1.0))
                    return wave(pitch, time) * pulse * pulse * sin(PI * place / 0.42)
                }
                (air[i] + 0.10 * cricket(4100.0, 1.5, 0.0) + 0.06 * cricket(4600.0, 2.0, 0.7) + 0.04 * cricket(3700.0, 3.0, 1.9)).toFloat()
            }.level(0.34f)
        }
    }
}

/** One drop falling into water. */
fun dropSound(): FloatArray = FloatArray(SAMPLE_RATE / 3) { i ->
    val time = i.toDouble() / SAMPLE_RATE
    val start = (i / 60f).coerceAtMost(1f)
    (start * exp(-time * 17) * sin(2 * PI * (620 * time + 2400 * time * time)) * 0.4).toFloat()
}
