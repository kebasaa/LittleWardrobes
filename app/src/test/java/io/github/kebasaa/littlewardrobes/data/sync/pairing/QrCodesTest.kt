package io.github.kebasaa.littlewardrobes.data.sync.pairing

import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Making the pairing QR code and reading it from a (simulated) camera picture. */
class QrCodesTest {
    private val text = "littlewardrobes:pair?v=1&h=0193f0c4-6d2a-7b1e-9c3d-2f4e5a6b7c8d" +
        "&d=${"0123456789abcdef".repeat(4)}&a=192.168.1.23&p=41234&s=00112233445566778899aabbccddeeff"

    @Test
    fun aCodeIsReadBack() {
        val matrix = QrCodes.encode(text)

        assertTrue(matrix.size > 2 * QrCodes.MARGIN)
        // The quiet zone is light.
        for (i in 0 until matrix.size) {
            assertTrue(!matrix.isDark(i, 0) && !matrix.isDark(0, i))
        }
        val picture = render(matrix, scale = 4)
        assertEquals(text, QrCodes.decode(picture, matrix.size * 4, matrix.size * 4))
    }

    @Test
    fun aTurnedCodeIsRead() {
        val matrix = QrCodes.encode(text)
        val size = matrix.size * 3
        val upright = render(matrix, scale = 3)
        val turned = ByteArray(size * size) { index ->
            val x = index % size
            val y = index / size
            upright[x * size + (size - 1 - y)]
        }

        assertEquals(text, QrCodes.decode(turned, size, size))
    }

    @Test
    fun rowsWithPaddingAreRead() {
        val matrix = QrCodes.encode(text)
        val size = matrix.size * 4
        val stride = size + 24
        val upright = render(matrix, scale = 4)
        val padded = ByteArray(stride * size) { index ->
            val x = index % stride
            val y = index / stride
            if (x < size) upright[y * size + x] else 0
        }

        assertEquals(text, QrCodes.decode(padded, size, size, rowStride = stride))
    }

    @Test
    fun aPictureWithoutACodeGivesNothing() {
        val random = Random(42)
        val size = 200
        val noise = ByteArray(size * size).also { random.nextBytes(it) }

        assertNull(QrCodes.decode(noise, size, size))
        assertNull(QrCodes.decode(ByteArray(size * size) { LIGHT }, size, size))
    }

    /** Dark modules as black pixels, light ones as white, [scale] pixels per module. */
    private fun render(matrix: QrMatrix, scale: Int): ByteArray {
        val size = matrix.size * scale
        return ByteArray(size * size) { index ->
            val x = index % size / scale
            val y = index / size / scale
            if (matrix.isDark(x, y)) DARK else LIGHT
        }
    }

    private companion object {
        const val DARK: Byte = 0
        const val LIGHT: Byte = -1
    }
}
