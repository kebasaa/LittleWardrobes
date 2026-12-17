package io.github.kebasaa.littlewardrobes

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/** Checks that the kotlinx.serialization compiler plugin runs in the build. */
class SerializationSetupTest {
    @Serializable
    private data class Sample(val name: String, val sizes: List<Int>)

    @Test
    fun roundTripsThroughJson() {
        val sample = Sample("bodysuit", listOf(62, 68))
        val json = Json.encodeToString(Sample.serializer(), sample)

        assertEquals("""{"name":"bodysuit","sizes":[62,68]}""", json)
        assertEquals(sample, Json.decodeFromString(Sample.serializer(), json))
    }
}
