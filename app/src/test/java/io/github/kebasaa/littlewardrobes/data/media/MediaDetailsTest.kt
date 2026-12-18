package io.github.kebasaa.littlewardrobes.data.media

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowMediaMetadataRetriever

/** Type, size and date from the files themselves. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MediaDetailsTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun photoTimes() {
        val time = LocalDateTime.of(2026, 12, 18, 9, 30, 5)
        assertEquals(time, photoTimeOrNull("2026:12:18 09:30:05"))
        assertEquals(time, photoTimeOrNull("2026-12-18 09:30:05\u0000 "))
        val noTimes = listOf(null, "", "0000:00:00 00:00:00", "    :  :     :  :  ", "2026:13:40 09:30:05", "today")
        for (nonsense in noTimes) {
            assertNull(nonsense, photoTimeOrNull(nonsense))
        }
    }

    @Test
    fun videoTimesAreInUtc() {
        val zurich = ZoneId.of("Europe/Zurich")
        assertEquals(LocalDateTime.of(2026, 12, 18, 9, 30), videoTimeOrNull("20261218T083000.000Z", zurich))
        assertEquals(LocalDateTime.of(2026, 7, 1, 0, 30), videoTimeOrNull("20260630T223000.000Z", zurich))
        // What cameras write that do not know the time.
        assertNull(videoTimeOrNull("19040101T000000.000Z", zurich))
        assertNull(videoTimeOrNull("19700101T000000.000Z", zurich))
        assertNull(videoTimeOrNull(null, zurich))
    }

    @Test
    fun declaredTypes() {
        assertEquals("image/jpeg", mediaTypeOrNull("image/JPEG"))
        assertEquals("video/mp4", mediaTypeOrNull("video/mp4; codecs=avc1"))
        for (useless in listOf(null, "", "image/*", "application/octet-stream")) {
            assertNull(useless, mediaTypeOrNull(useless))
        }
    }

    @Test
    fun aTurnedPhotoHasTheSizeAsDisplayed() {
        val file = write(jpeg(width = 40, height = 20).withExif(orientation = 6, taken = "2026:12:18 09:30:05"))

        // The type is read from the content, whatever was declared.
        val expected = MediaDetails("image/jpeg", 20, 40, LocalDateTime.of(2026, 12, 18, 9, 30, 5))
        assertEquals(expected, readMediaDetails(file, declaredType = "image/png"))
        assertEquals(expected, readMediaDetails(file, declaredType = null))
    }

    @Test
    fun aPhotoWithoutMetadataIsFine() {
        assertEquals(MediaDetails("image/jpeg", 40, 20), readMediaDetails(write(jpeg(40, 20)), null))
    }

    @Test
    fun aDamagedPhotoKeepsItsDeclaredType() {
        assertEquals(MediaDetails("image/heic"), readMediaDetails(write("damaged".toByteArray()), "image/heic"))
        assertNull(readMediaDetails(write("damaged".toByteArray()), null))
    }

    @Test
    fun aVideo() {
        val file = write("video".toByteArray())
        mapOf(
            MediaMetadataRetriever.METADATA_KEY_MIMETYPE to "video/mp4",
            MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH to "1920",
            MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT to "1080",
            MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION to "90",
            MediaMetadataRetriever.METADATA_KEY_DURATION to "12345",
        ).forEach { (key, value) -> ShadowMediaMetadataRetriever.addMetadata(file.path, key, value) }

        val expected = MediaDetails("video/mp4", width = 1080, height = 1920, durationMs = 12_345)
        assertEquals(expected, readMediaDetails(file, declaredType = null))
        assertEquals(expected.copy(mimeType = "video/quicktime"), readMediaDetails(file, "video/quicktime"))
    }

    private fun write(content: ByteArray): File = folder.newFile().apply { writeBytes(content) }

    private fun jpeg(width: Int, height: Int): ByteArray {
        val bytes = ByteArrayOutputStream()
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, bytes)
        return bytes.toByteArray()
    }

    /** Inserts an EXIF segment with two directories: the orientation, and the time taken. */
    private fun ByteArray.withExif(orientation: Int, taken: String): ByteArray {
        val text = taken.toByteArray() + byteArrayOf(0)
        val exif = ByteBuffer.allocate(56 + text.size).order(ByteOrder.LITTLE_ENDIAN)
            .put("II".toByteArray()).putShort(42).putInt(8)
            // At 8: the first directory.
            .putShort(2)
            .putShort(0x0112).putShort(3).putInt(1).putInt(orientation)
            .putShort(0x8769.toShort()).putShort(4).putInt(1).putInt(38)
            .putInt(0)
            // At 38: the EXIF directory.
            .putShort(1)
            .putShort(0x9003.toShort()).putShort(2).putInt(text.size).putInt(56)
            .putInt(0)
            // At 56: the text.
            .put(text)
            .array()
        val name = "Exif".toByteArray() + byteArrayOf(0, 0)
        val segment = ByteBuffer.allocate(4) // Big-endian, as JPEG is.
            .putShort(0xFFE1.toShort()).putShort((2 + name.size + exif.size).toShort())
            .array()
        return copyOf(2) + segment + name + exif + copyOfRange(2, size)
    }
}
