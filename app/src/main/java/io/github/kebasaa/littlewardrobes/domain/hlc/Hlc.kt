package io.github.kebasaa.littlewardrobes.domain.hlc

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * A hybrid logical clock timestamp (work_plan.md B3, B8): says which of two changes is the later
 * one, also between phones whose clocks differ. Made by [HlcClock].
 *
 * The order is total: wall time, then counter, then device ID. The text form ([toString], used in
 * the database, in exports and in sync messages) has the same order, so SQL can use
 * `ORDER BY`, `MAX` and `<` on it: `<wall time, 12 hex digits>-<counter, 4 hex digits>-<device ID>`.
 *
 * It orders changes; it is not a date to show to the user.
 */
@Serializable(with = HlcSerializer::class)
data class Hlc(
    /** Milliseconds since 1970, possibly ahead of the real time. */
    val wallMillis: Long,
    /** Tells apart changes within the same millisecond. */
    val counter: Int,
    /** The device that made the change. */
    val deviceId: String,
) : Comparable<Hlc> {

    init {
        require(wallMillis in 0..MAX_WALL_MILLIS) { "Wall time out of range: $wallMillis" }
        require(counter in 0..MAX_COUNTER) { "Counter out of range: $counter" }
        require(isValidDeviceId(deviceId)) { "Not a device ID: '$deviceId'" }
    }

    override fun compareTo(other: Hlc): Int = when {
        wallMillis != other.wallMillis -> wallMillis.compareTo(other.wallMillis)
        counter != other.counter -> counter.compareTo(other.counter)
        else -> deviceId.compareTo(other.deviceId)
    }

    override fun toString(): String =
        wallMillis.toString(HEX).padStart(WALL_DIGITS, '0') + "-" +
            counter.toString(HEX).padStart(COUNTER_DIGITS, '0') + "-" +
            deviceId

    companion object {
        const val MAX_WALL_MILLIS: Long = 0xFFFF_FFFF_FFFFL
        const val MAX_COUNTER: Int = 0xFFFF

        private const val HEX = 16
        private const val WALL_DIGITS = 12
        private const val COUNTER_DIGITS = 4
        private const val COUNTER_START = WALL_DIGITS + 1
        private const val DEVICE_START = COUNTER_START + COUNTER_DIGITS + 1

        /** Reads the text form. Throws [IllegalArgumentException] if [text] is not one. */
        fun parse(text: String): Hlc {
            require(text.length > DEVICE_START) { "Not an HLC: '$text'" }
            val wallMillis = text.substring(0, WALL_DIGITS).toLongOrNull(HEX)
            val counter = text.substring(COUNTER_START, DEVICE_START - 1).toIntOrNull(HEX)
            require(wallMillis != null && counter != null) { "Not an HLC: '$text'" }
            val hlc = Hlc(wallMillis, counter, text.substring(DEVICE_START))
            // One text per timestamp: refuses upper case, signs and wrong separators.
            require(hlc.toString() == text) { "Not an HLC: '$text'" }
            return hlc
        }

        /** ASCII letters, digits, `-` and `_`, so that text sorts the same in Kotlin and SQLite. */
        fun isValidDeviceId(deviceId: String): Boolean =
            deviceId.isNotEmpty() && deviceId.all {
                it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '_'
            }
    }
}

/** Writes an [Hlc] as its text form. */
object HlcSerializer : KSerializer<Hlc> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("io.github.kebasaa.littlewardrobes.Hlc", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: Hlc) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): Hlc = Hlc.parse(decoder.decodeString())
}
