package tidewise.core

import kotlinx.serialization.Serializable

private const val MINUTE = 60_000L

/** A stretch of quiet work. Times are clock milliseconds, so it stays right after the computer sleeps. */
@Serializable
data class Focus(val taskId: String?, val title: String, val minutes: Int, val endsAt: Long, val pausedLeft: Long? = null) {
    val paused: Boolean get() = pausedLeft != null

    fun left(now: Long): Long = (pausedLeft ?: (endsAt - now)).coerceIn(0, minutes * MINUTE)
    fun over(now: Long): Boolean = left(now) == 0L
    fun pause(now: Long): Focus = if (paused) this else copy(pausedLeft = left(now))
    fun resume(now: Long): Focus = pausedLeft?.let { copy(endsAt = now + it, pausedLeft = null) } ?: this

    /** Whole minutes of work so far. */
    fun spent(now: Long): Int = ((minutes * MINUTE - left(now)) / MINUTE).toInt()

    companion object {
        fun start(task: Task?, minutes: Int, now: Long) = Focus(task?.id, task?.title ?: "Quiet time", minutes, now + minutes * MINUTE)
    }
}

/** The lengths to offer. A task's own length comes with them when it is different. */
fun focusLengths(task: Task?): List<Int> = (listOf(15, 25, 45) + listOfNotNull(task?.minutes?.coerceAtMost(120))).distinct().sorted()
