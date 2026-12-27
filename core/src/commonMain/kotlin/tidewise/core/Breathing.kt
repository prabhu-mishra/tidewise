package tidewise.core

/** One half of a breath. */
data class Breath(val inwards: Boolean, val millis: Int)

/** Six slow breaths: in for 4 seconds, out for 6. Together one minute. */
val ONE_MINUTE: List<Breath> = List(6) { listOf(Breath(true, 4000), Breath(false, 6000)) }.flatten()
