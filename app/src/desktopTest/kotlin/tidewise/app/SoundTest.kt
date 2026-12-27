package tidewise.app

import tidewise.core.Ambience
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

class SoundTest {
    private fun FloatArray.loudness() = sqrt(sumOf { (it * it).toDouble() } / size)

    @Test
    fun everyAmbienceIsAudibleSoftAndLoopsWithoutAClick() {
        for (kind in Ambience.entries - Ambience.NONE) {
            val sound = ambienceLoop(kind)
            assertTrue(sound.all { it.isFinite() && abs(it) <= 0.6f }, "$kind is too loud")
            assertTrue(sound.loudness() > 0.01, "$kind is silent")
            var usual = 0f
            for (i in 1 until sound.size) usual = maxOf(usual, abs(sound[i] - sound[i - 1]))
            assertTrue(abs(sound.first() - sound.last()) <= usual, "$kind jumps where it repeats")
        }
    }

    @Test
    fun theDropIsShortAndEndsQuietly() {
        val drop = dropSound()
        assertTrue(drop.maxOf { abs(it) } in 0.1f..0.6f)
        assertTrue(abs(drop.first()) < 0.01f && abs(drop.last()) < 0.01f)
    }
}
