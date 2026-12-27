package tidewise.core

import kotlin.test.Test
import kotlin.test.assertEquals

class MeanwhileTest {
    @Test
    fun remembersWhatWasSaidAndTheWorkGoingOn() {
        val now = Meanwhile(Reminders(setOf("a", "b"), mapOf("c" to 5L)), Focus("t", "Essay", 25, 1000).pause(10))
        assertEquals(now, decodeMeanwhile(encodeMeanwhile(now)))
    }

    @Test
    fun forgetsOnlyTheOldest() {
        val many = Meanwhile(Reminders((1..1000).map { "$it" }.toSet()))
        assertEquals((701..1000).map { "$it" }, decodeMeanwhile(encodeMeanwhile(many)).reminders.sent.toList())
    }

    @Test
    fun startsAfreshWhenItCannotBeRead() {
        for (text in listOf("", "{", "[]", "{\"reminders\":5}")) assertEquals(Meanwhile(), decodeMeanwhile(text))
    }
}
