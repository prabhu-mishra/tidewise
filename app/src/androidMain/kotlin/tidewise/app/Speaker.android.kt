package tidewise.app

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import tidewise.core.Ambience
import kotlin.concurrent.thread

/** Plays the calculated sounds. */
class Speaker {
    private class Playing(val kind: Ambience) { @Volatile var wanted = true }
    private var current: Playing? = null
    private var wished = Ambience.NONE
    private var hushed = false

    @Synchronized
    fun play(kind: Ambience) { wished = kind; settle() }

    /** Silent while the app is not in view. */
    @Synchronized
    fun hush(on: Boolean) { hushed = on; settle() }

    private fun settle() {
        val kind = if (hushed) Ambience.NONE else wished
        if ((current?.kind ?: Ambience.NONE) == kind) return
        current?.wanted = false
        current = null
        if (kind == Ambience.NONE) return
        val playing = Playing(kind).also { current = it }
        thread(isDaemon = true, name = "tidewise-sound") {
            val loop = ambienceLoop(kind)
            withTrack(AudioAttributes.USAGE_MEDIA) { track ->
                var volume = 0f
                var at = 0
                // Comes in and goes out softly.
                while (playing.wanted || volume > 0f) {
                    val part = FloatArray(BLOCK) {
                        volume = (volume + (if (playing.wanted) 1f else -3f) / SAMPLE_RATE).coerceIn(0f, 1f)
                        loop[at].also { at = (at + 1) % loop.size } * volume
                    }
                    if (track.write(part, 0, part.size, AudioTrack.WRITE_BLOCKING) < 0) break
                }
            }
        }
    }

    /** Follows the volume of the system's own small sounds, so a silent device stays silent. */
    fun drop() { thread(isDaemon = true, name = "tidewise-drop") { withTrack(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION) { val sound = dropSound(); it.write(sound, 0, sound.size, AudioTrack.WRITE_BLOCKING); Thread.sleep(500) } } }

    private fun withTrack(usage: Int, use: (AudioTrack) -> Unit) = try {
        val format = AudioFormat.Builder().setSampleRate(SAMPLE_RATE).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
        val least = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val track = AudioTrack.Builder().setAudioFormat(format).setBufferSizeInBytes(maxOf(least, BLOCK * 4 * 2))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
        try { track.play(); use(track); track.stop() } finally { track.release() }
    } catch (error: Exception) {
        Log.w("Tidewise", "No sound", error)
        Unit
    }

    private companion object { const val BLOCK = 2048 }
}
