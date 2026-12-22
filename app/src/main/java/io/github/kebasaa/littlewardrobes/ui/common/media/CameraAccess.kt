package io.github.kebasaa.littlewardrobes.ui.common.media

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.kebasaa.littlewardrobes.R

/**
 * Whether the camera may be used.
 *
 * @property isGranted the permission is there.
 * @property wasRefused it was asked for here and refused: show [CameraRefusedHint].
 * @property request asks for it if needed, then calls the `onGranted` of [rememberCameraAccess].
 */
class CameraAccess(val isGranted: Boolean, val wasRefused: Boolean, val request: () -> Unit)

/**
 * The `CAMERA` permission (work_plan.md B1), which the app declares for scanning the pairing code. Because it is
 * declared, Android also asks for it before the system camera takes a photo or a video for the app
 * (`MediaStore.ACTION_IMAGE_CAPTURE`), so it is asked for there too: only when the camera is about to open.
 *
 * @param onGranted opens the camera. Called at once by `request` if nothing has to be asked.
 */
@Composable
fun rememberCameraAccess(onGranted: () -> Unit): CameraAccess {
    val context = LocalContext.current
    // Read again after a visit to the settings of the phone.
    var isGranted by remember { mutableStateOf(context.hasCameraPermission()) }
    var wasRefused by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        isGranted = context.hasCameraPermission()
        if (isGranted) wasRefused = false
        onPauseOrDispose {}
    }
    val currentOnGranted by rememberUpdatedState(onGranted)
    val permission = rememberLauncherForActivityResult(
        contract = remember { ActivityResultContracts.RequestPermission() },
        onResult = { granted ->
            isGranted = granted
            wasRefused = !granted
            if (granted) currentOnGranted()
        },
    )
    return CameraAccess(isGranted, wasRefused) {
        if (context.hasCameraPermission()) {
            isGranted = true
            wasRefused = false
            currentOnGranted()
        } else {
            permission.launch(Manifest.permission.CAMERA)
        }
    }
}

fun Context.hasCameraPermission(): Boolean =
    checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** Why the camera does not open, with the way to change it. */
@Composable
fun CameraRefusedHint(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Text(
        text = stringResource(R.string.camera_permission_refused),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = modifier
            .padding(vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
    TextButton(onClick = { context.openAppSettings() }, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(R.string.camera_permission_settings))
    }
}

private fun Context.openAppSettings() {
    val settings = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    try {
        startActivity(settings)
    } catch (e: ActivityNotFoundException) {
        // A phone without this screen: the text above says where to look.
    }
}
