package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.TypeConverter
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

// Dates and times are stored as ISO 8601 text of a fixed length, readable in an export and in the
// right order for SQL: 2026-12-18, 2026-12-18T09:30:00, 2026-12-18T08:30:00.000Z.

private val localDateTimeFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss", Locale.ROOT)

private val instantFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT).withZone(ZoneOffset.UTC)

private fun textOf(time: LocalDateTime): String = localDateTimeFormat.format(time)

private fun textOf(time: Instant): String = instantFormat.format(time)

/**
 * Room converters for dates and times; registered on the database class.
 *
 * - [LocalDate]: the day something happened.
 * - [LocalDateTime]: when a photo was taken, in seconds, as the camera noted it.
 * - [Instant]: a moment noted by the app (archived, paired), in milliseconds. Make it with
 *   `Instant.ofEpochMilli(...)`, so that the value read back is equal to the one written.
 */
class TimeConverters {
    @TypeConverter
    fun dateToText(date: LocalDate): String = date.toString()

    @TypeConverter
    fun textToDate(text: String): LocalDate = LocalDate.parse(text)

    @TypeConverter
    fun dateTimeToText(time: LocalDateTime): String = textOf(time)

    @TypeConverter
    fun textToDateTime(text: String): LocalDateTime = LocalDateTime.parse(text)

    @TypeConverter
    fun instantToText(time: Instant): String = textOf(time)

    @TypeConverter
    fun textToInstant(text: String): Instant = Instant.parse(text)
}

// The same text forms in JSON (sync messages, exports, and finding changed fields).

object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("io.github.kebasaa.littlewardrobes.LocalDate", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

object LocalDateTimeSerializer : KSerializer<LocalDateTime> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("io.github.kebasaa.littlewardrobes.LocalDateTime", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LocalDateTime) = encoder.encodeString(textOf(value))

    override fun deserialize(decoder: Decoder): LocalDateTime = LocalDateTime.parse(decoder.decodeString())
}

object InstantSerializer : KSerializer<Instant> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("io.github.kebasaa.littlewardrobes.Instant", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeString(textOf(value))

    override fun deserialize(decoder: Decoder): Instant = Instant.parse(decoder.decodeString())
}
