package tidewise.core

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed interface Decoded {
    /** [version] is the version of the file. The state is always the current one. */
    data class Ok(val state: PlannerState, val version: Int = STATE_VERSION) : Decoded
    data object Newer : Decoded
    data object Damaged : Decoded
}

private val json = Json {
    prettyPrint = true
    encodeDefaults = true
    ignoreUnknownKeys = true
    coerceInputValues = true
}

fun encodeState(state: PlannerState): String = json.encodeToString(PlannerState.serializer(), state)

fun decodeState(text: String): Decoded = try {
    val root = json.parseToJsonElement(text).jsonObject
    val version = root.getValue("version").jsonPrimitive.int
    when {
        version > STATE_VERSION -> Decoded.Newer
        version < 1 -> Decoded.Damaged
        else -> json.decodeFromJsonElement(PlannerState.serializer(), root).let { state ->
            if (!state.isSound()) Decoded.Damaged
            else Decoded.Ok((if (version < 4) state.withEarlierVoyage() else state).copy(version = STATE_VERSION), version)
        }
    }
} catch (_: SerializationException) {
    Decoded.Damaged
} catch (_: IllegalArgumentException) {
    Decoded.Damaged
} catch (_: NoSuchElementException) {
    Decoded.Damaged
}

private fun PlannerState.isSound(): Boolean =
    tasks.distinctBy { it.id }.size == tasks.size &&
        tasks.all { it.id.isNotBlank() && it.title.isNotBlank() && it.minutes in MINUTES_RANGE } &&
        energy.values.all { it in 0..100 } &&
        care.values.all { it.cups >= 0 && it.moved >= 0 && it.focused >= 0 } &&
        sailed >= 0 && tasks.all { it.sailed >= 0 } &&
        bottles.distinctBy { it.id }.size == bottles.size &&
        settings.lowBudget >= 0 && settings.mediumBudget >= 0 && settings.remindBefore in 0..1440
