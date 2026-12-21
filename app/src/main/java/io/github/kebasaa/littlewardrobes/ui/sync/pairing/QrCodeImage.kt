package io.github.kebasaa.littlewardrobes.ui.sync.pairing

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import io.github.kebasaa.littlewardrobes.data.sync.pairing.QrMatrix
import kotlin.math.floor

/**
 * A QR code, as large as [modifier] allows. Always black on white, in the dark theme too: the colours of the
 * theme are not used on purpose, since scanners need dark modules on a light ground with the highest contrast.
 */
@Composable
fun QrCodeImage(matrix: QrMatrix, contentDescription: String, modifier: Modifier = Modifier) {
    Canvas(
        modifier
            .aspectRatio(1f)
            .semantics {
                this.contentDescription = contentDescription
                role = Role.Image
            },
    ) {
        drawRect(Color.White)
        // Whole pixels per module, so that all modules have the same size and no seams show between them.
        val module = floor(size.minDimension / matrix.size).coerceAtLeast(1f)
        val start = (size.minDimension - module * matrix.size) / 2
        for (y in 0 until matrix.size) {
            for (x in 0 until matrix.size) {
                if (matrix.isDark(x, y)) {
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(start + x * module, start + y * module),
                        size = Size(module, module),
                    )
                }
            }
        }
    }
}
