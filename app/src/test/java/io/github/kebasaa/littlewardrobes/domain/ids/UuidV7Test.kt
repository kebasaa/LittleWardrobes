package io.github.kebasaa.littlewardrobes.domain.ids

import java.util.Random
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UuidV7Test {
    @Test
    fun hasVersionVariantAndTime() {
        // The time of the example in RFC 9562, appendix A.6.
        val millis = 0x017F22E279B0L
        repeat(100) { seed ->
            val text = uuidV7(millis, Random(seed.toLong()))
            val id = UUID.fromString(text)

            assertEquals(id.toString(), text)
            assertTrue(text, text.startsWith("017f22e2-79b0-7"))
            assertEquals(7, id.version())
            assertEquals(2, id.variant())
        }
    }

    @Test
    fun laterIdsSortAfterEarlierOnes() {
        val ids = (1L..100L).map { uuidV7(nowMillis = it * 1_000) }
        assertEquals(ids, ids.sorted())
    }

    @Test
    fun idsDifferWithinAMillisecond() {
        val ids = List(1_000) { uuidV7(nowMillis = 1) }
        assertEquals(1_000, ids.toSet().size)
    }
}
