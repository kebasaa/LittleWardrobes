package io.github.kebasaa.littlewardrobes.ui.sync.pairing

import android.os.Handler
import android.os.Looper
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.sync.pairing.QrCodes
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation

/**
 * Shows what the camera sees and reads the QR codes in it. The app uses [CameraQrScanner]; tests, which have no
 * camera, provide another one through [LocalQrScanner]. The camera permission is granted before this is shown.
 */
interface QrScanner {
    /**
     * @param onScanned the text of each QR code that is read, on the main thread; the same code comes again and
     *   again while it is in the picture.
     * @param onUnavailable the camera cannot be used.
     */
    @Composable
    fun Viewfinder(onScanned: (String) -> Unit, onUnavailable: () -> Unit, modifier: Modifier)
}

/** The scanner of the join screen. */
val LocalQrScanner = staticCompositionLocalOf<QrScanner> { CameraQrScanner }

/**
 * The back camera with CameraX (work_plan.md B1): its picture in a `PreviewView`, and each picture read by ZXing on
 * a thread of its own, only the latest one if reading is slower than the camera.
 */
object CameraQrScanner : QrScanner {
    @Composable
    override fun Viewfinder(onScanned: (String) -> Unit, onUnavailable: () -> Unit, modifier: Modifier) {
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        val currentOnScanned by rememberUpdatedState(onScanned)
        val currentOnUnavailable by rememberUpdatedState(onUnavailable)
        // A TextureView, which Compose can clip and move like any other view.
        val previewView = remember {
            PreviewView(context).apply { setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE) }
        }
        val description = stringResource(R.string.sync_join_camera_description)

        AndroidView(
            factory = { previewView },
            modifier = modifier.semantics { contentDescription = description },
        )

        LaunchedEffect(lifecycleOwner, previewView) {
            val mainThread = Handler(Looper.getMainLooper())
            val reader = Executors.newSingleThreadExecutor()
            val preview = Preview.Builder().build()
            preview.setSurfaceProvider(previewView.surfaceProvider)
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(reader) { image ->
                val text = try {
                    read(image)
                } finally {
                    image.close()
                }
                if (text != null) mainThread.post { currentOnScanned(text) }
            }
            var provider: ProcessCameraProvider? = null
            try {
                provider = ProcessCameraProvider.awaitInstance(context)
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                awaitCancellation()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // No back camera, or the camera is in use or fails.
                currentOnUnavailable()
            } finally {
                provider?.unbind(preview, analysis)
                analysis.clearAnalyzer()
                reader.shutdown()
            }
        }
    }

    /** The QR code in the brightness (Y plane) of [image], if one can be read. */
    private fun read(image: ImageProxy): String? {
        val plane = image.planes.firstOrNull() ?: return null
        val rowStride = plane.rowStride
        val buffer = plane.buffer
        buffer.rewind()
        // The last row can be shorter than the stride.
        val luminance = ByteArray(rowStride * image.height)
        buffer.get(luminance, 0, minOf(buffer.remaining(), luminance.size))
        return QrCodes.decode(luminance, image.width, image.height, rowStride)
    }
}
