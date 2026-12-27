package tidewise.core

import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FormatTest {
    private val state = stateOf(
        task("a").copy(time = LocalTime(9, 30), fixed = false, repeat = Repeat.weekly(1, 5)),
        task("b", important = true).copy(done = true, doneOn = SUNDAY),
        energy = 40,
    )

    @Test
    fun savingAndLoadingChangesNothing() = assertEquals(Decoded.Ok(state), decodeState(encodeState(state)))

    @Test
    fun badFilesAreNoticed() {
        val good = encodeState(state)
        val bad = listOf("", "{}", "[]", "null", "{\"version\":{}}", good.dropLast(20), good.replace("2026-12-27", "2026-13-40"),
            good.replace("\"id\": \"b\"", "\"id\": \"a\""), good.replace("\"minutes\": 30", "\"minutes\": -4"))
        for (text in bad) assertEquals(Decoded.Damaged, decodeState(text), text.take(60))
    }

    @Test
    fun newerFilesAreLeftAlone() =
        assertEquals(Decoded.Newer, decodeState("{\"version\": 99, \"somethingElse\": true}"))

    @Test
    fun olderAndUnknownThemesBecomeLagoon() {
        val text = encodeState(state)
        val older = text.replace(Regex(",\\s*\"water\": \"LAGOON\",\\s*\"design\": \"GLASS\",\\s*\"corners\": \"MATCH\""), "")
        assertTrue("water" !in older)
        assertEquals(Decoded.Ok(state), decodeState(older))
        assertEquals(Decoded.Ok(state), decodeState(text.replace("LAGOON", "LAVA")))
    }

    @Test
    fun theOldSwitchForGlassBecomesADesign() {
        fun before(glass: Boolean) = encodeState(state).replace("\"version\": $STATE_VERSION", "\"version\": 5")
            .replace("\"design\": \"GLASS\"", "\"glass\": $glass").replace(Regex(",\\s*\"corners\": \"MATCH\""), "")
        assertTrue("design" !in before(true) && "corners" !in before(true))
        assertEquals(Decoded.Ok(state, 5), decodeState(before(true)))
        assertEquals(Decoded.Ok(state.copy(settings = state.settings.copy(design = Design.PAPER)), 5), decodeState(before(false)))
    }

    @Test
    fun anUnknownDesignBecomesGlass() =
        assertEquals(Decoded.Ok(state), decodeState(encodeState(state).replace("\"GLASS\"", "\"WOOD\"").replace("\"MATCH\"", "\"SPIKY\"")))
}
