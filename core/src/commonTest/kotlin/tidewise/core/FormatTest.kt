package tidewise.core

import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
