package tidewise.core

import kotlinx.serialization.Serializable

/** Where a gift goes. There is room for one in each place. */
enum class Spot { HEAD, NECK, BOAT, SAIL }

@Serializable
enum class Gift(val spot: Spot) {
    SCARF(Spot.NECK), FLAG(Spot.BOAT), FLOWER(Spot.HEAD), LANTERN(Spot.BOAT), STRAW_HAT(Spot.HEAD), SHELLS(Spot.NECK),
    STRIPES(Spot.SAIL), WOOL_HAT(Spot.HEAD), BOW_TIE(Spot.NECK), LIGHTS(Spot.BOAT), CAPTAIN(Spot.HEAD), STARS(Spot.SAIL),
}

/** [at] is the whole distance from the start. */
enum class Island(val at: Int, val gift: Gift) {
    PEBBLE_COVE(6, Gift.SCARF), GULL_ROCK(18, Gift.FLAG), CLOVER_ISLE(38, Gift.FLOWER), LAMPLIGHT_POINT(68, Gift.LANTERN),
    DRIFTWOOD_BAY(110, Gift.STRAW_HAT), SHELL_SANDS(166, Gift.SHELLS), STRIPE_HARBOUR(238, Gift.STRIPES), PINE_HOLM(328, Gift.WOOL_HAT),
    SINGING_ARCH(438, Gift.BOW_TIE), FIREFLY_KEY(570, Gift.LIGHTS), CAPTAINS_REST(726, Gift.CAPTAIN), STAR_ATOLL(908, Gift.STARS),
}

/** [part] is how much of the way to [next] is done. */
data class Voyage(val found: List<Island>, val next: Island?, val part: Float)

fun PlannerState.voyage(): Voyage {
    val found = Island.entries.filter { it.at <= sailed }
    val next = Island.entries.getOrNull(found.size)
    val from = found.lastOrNull()?.at ?: 0
    return Voyage(found, next, if (next == null) 0f else (sailed - from).toFloat() / (next.at - from))
}

/** Hard days count more, not less. */
fun Task.distanceAt(level: Level): Int = (effort.ordinal + 1).coerceAtLeast(if (level == Level.LOW) 2 else 1)

/** What the otter has on now. */
fun PlannerState.gifts(): Set<Gift> = voyage().found.map { it.gift }.filter { it in wearing }.toSet()

fun PlannerState.wear(gift: Gift): PlannerState = copy(wearing = wearing.filter { it.spot != gift.spot }.toSet() + gift)
fun PlannerState.takeOff(gift: Gift): PlannerState = copy(wearing = wearing - gift)

internal fun PlannerState.sail(distance: Int): PlannerState {
    val before = voyage().found.size
    val after = copy(sailed = (sailed + distance).coerceAtLeast(0))
    return after.voyage().found.drop(before).fold(after) { state, island -> state.wear(island.gift) }
}

/** For files from before the voyage: what was finished then has sailed too. */
internal fun PlannerState.withEarlierVoyage(): PlannerState {
    val counted = tasks.map { if (it.done) it.copy(sailed = it.distanceAt(levelOf(energyOn(it.doneOn ?: it.date)))) else it }
    return copy(tasks = counted, sailed = 0, wearing = emptySet()).sail(counted.sumOf { it.sailed })
}
