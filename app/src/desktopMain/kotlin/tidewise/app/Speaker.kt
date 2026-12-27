package tidewise.app

import tidewise.core.Ambience
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread

/** Plays the calculated sounds. A computer without sound simply stays quiet. */
class Speaker {
    private class Playing(val kind: Ambience) { @Volatile var wanted = true }
    private var current: Playing? = null

    @Synchronized
    fun play(kind: Ambience) {
        if (current?.kind == kind) return
        current?.wanted = false
        current = null
        if (kind == Ambience.NONE) return
        val playing = Playing(kind).also { current = it }
        thread(isDaemon = true, name = "tidewise-sound") {
            val loop = ambienceLoop(kind)
            withLine { line ->
                var volume = 0f
                var at = 0
                // Comes in and goes out softly.
                while (playing.wanted || volume > 0f) {
                    val part = FloatArray(BLOCK) {
                        volume = (volume + (if (playing.wanted) 1f else -3f) / SAMPLE_RATE).coerceIn(0f, 1f)
                        loop[at].also { at = (at + 1) % loop.size } * volume
                    }
                    line.send(part)
                }
            }
        }
    }

    fun drop() { thread(isDaemon = true, name = "tidewise-drop") { withLine { it.send(dropSound()) } } }

    private fun withLine(use: (SourceDataLine) -> Unit) = try {
        val format = AudioFormat(SAMPLE_RATE.toFloat(), 16, 1, true, false)
        AudioSystem.getSourceDataLine(format).use { line ->
            line.open(format, BLOCK * 2 * 4)
            line.start()
            use(line)
            line.drain()
        }
    } catch (error: Exception) {
        System.err.println("Tidewise: no sound: ${error.message}")
    }

    private fun SourceDataLine.send(sound: FloatArray) {
        val bytes = ByteArray(sound.size * 2)
        sound.forEachIndexed { i, value ->
            val number = (value.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt()
            bytes[2 * i] = number.toByte()
            bytes[2 * i + 1] = (number shr 8).toByte()
        }
        write(bytes, 0, bytes.size)
    }

    private companion object { const val BLOCK = 2048 }
}
