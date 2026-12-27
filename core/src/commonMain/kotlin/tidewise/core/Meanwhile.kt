package tidewise.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What a phone has to remember when the system ends the app in between. It is not part of the planner or of a backup. */
@Serializable
data class Meanwhile(val reminders: Reminders = Reminders(), val focus: Focus? = null)

/** So many are kept. Older ones are long over. */
private const val KEPT = 300
private val json = Json { ignoreUnknownKeys = true }

fun encodeMeanwhile(now: Meanwhile): String =
    json.encodeToString(Meanwhile.serializer(), now.copy(reminders = now.reminders.copy(sent = now.reminders.sent.toList().takeLast(KEPT).toSet())))

/** Starts afresh when the text cannot be read, because nothing in it is worth stopping for. */
fun decodeMeanwhile(text: String): Meanwhile = try {
    json.decodeFromString(Meanwhile.serializer(), text)
} catch (_: IllegalArgumentException) {
    Meanwhile()
}
