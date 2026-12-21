package io.github.kebasaa.littlewardrobes.data.sync.pairing

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.EncodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.WriterException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * A QR code as squares ("modules"), with the quiet zone of [QrCodes.MARGIN] modules around it. Dark modules are
 * drawn dark on light: scanners expect that.
 */
class QrMatrix(val size: Int, private val dark: BooleanArray) {
    init {
        require(dark.size == size * size) { "Not a square" }
    }

    fun isDark(x: Int, y: Int): Boolean = dark[y * size + x]
}

/** Making and reading the pairing QR codes with ZXing (work_plan.md B1), without Google Play services. */
object QrCodes {
    /** The quiet zone, in modules: what the QR standard asks for. */
    const val MARGIN = 4

    /** [text] as a QR code with medium error correction. Throws [IllegalArgumentException] if it is too long. */
    fun encode(text: String): QrMatrix {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to MARGIN,
        )
        // A size of 0 gives one pixel per module.
        val bits = try {
            QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
        } catch (e: WriterException) {
            throw IllegalArgumentException("Cannot be a QR code", e)
        }
        val size = bits.width
        return QrMatrix(size, BooleanArray(size * size) { bits.get(it % size, it / size) })
    }

    /**
     * The text of a QR code in a camera picture, or null if none can be read. [luminance] is the brightness of each
     * pixel, a row of [width] pixels every [rowStride] bytes (the Y plane of a YUV image); the code may be turned
     * in any direction.
     */
    fun decode(luminance: ByteArray, width: Int, height: Int, rowStride: Int = width): String? {
        val source = PlanarYUVLuminanceSource(luminance, rowStride, height, 0, 0, width, height, false)
        return try {
            QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text
        } catch (e: ReaderException) {
            null
        }
    }
}
