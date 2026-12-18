package io.github.kebasaa.littlewardrobes.domain.hlc

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class HlcTest {
    /** Each one later than the one before. */
    private val ordered = listOf(
        Hlc(0, 0, "z"),
        Hlc(9, Hlc.MAX_COUNTER, "z"),
        Hlc(10, 0, "a"),
        Hlc(10, 0, "b"),
        Hlc(10, 9, "a"),
        Hlc(10, 10, "a"),
        Hlc(1_797_000_000_000, 0, "a"),
        Hlc(Hlc.MAX_WALL_MILLIS, 0, "a"),
    )

    @Test
    fun ordersByWallTimeThenCounterThenDevice() {
        assertEquals(ordered, ordered.reversed().sorted())
        ordered.zipWithNext { earlier, later -> assertTrue("$earlier < $later", earlier < later) }
    }

    @Test
    fun textHasTheSameOrder() {
        val texts = ordered.map { it.toString() }
        assertEquals(texts, texts.reversed().sorted())
    }

    @Test
    fun textRoundTrip() {
        assertEquals("00000000000a-00ff-device-1", Hlc(10, 255, "device-1").toString())
        ordered.forEach { assertEquals(it, Hlc.parse(it.toString())) }
    }

    @Test
    fun refusesOtherText() {
        val invalid = listOf(
            "",
            "hello",
            "00000000000a-00ff-",
            "00000000000A-00ff-a",
            "+0000000000a-00ff-a",
            "00000000000a_00ff-a",
            "00000000000a-00fg-a",
            "00000000000a-00ff-a b",
        )
        for (text in invalid) {
            assertThrows("'$text'", IllegalArgumentException::class.java) { Hlc.parse(text) }
        }
    }

    @Test
    fun jsonIsTheText() {
        val hlc = Hlc(10, 255, "device-1")
        val json = Json.encodeToString(Hlc.serializer(), hlc)

        assertEquals("\"$hlc\"", json)
        assertEquals(hlc, Json.decodeFromString(Hlc.serializer(), json))
    }
}
