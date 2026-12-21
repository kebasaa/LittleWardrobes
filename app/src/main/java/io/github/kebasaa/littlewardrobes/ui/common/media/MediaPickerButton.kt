package io.github.kebasaa.littlewardrobes.ui.common.media

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7

/**
 * "Add picture" or "Add report": a menu with the system camera and the gallery (Photo Picker). The
 * gallery needs no permission; the camera needs `CAMERA`, which the app declares for scanning the pairing
 * code, and Android then asks for it for the system camera too (`MediaStore.ACTION_IMAGE_CAPTURE`): it is
 * asked for when the camera is chosen ([rememberCameraAccess]). The files are stored at once;
 * [onAdded] gets them, to be shown in the form and attached with `MediaStore.attach` when it is saved.
 * What is never attached is cleaned up later.
 *
 * Pass the same [role] to `MediaStore.attach`: photographed reports are never profile pictures
 * (CHD-08).
 *
 * @param multiple whether several files can be chosen at once.
 * @param onImportingChange whether files are being added. [onAdded] has not got them until then, so
 *   a form saved in the meantime would lose them: disable its "Save" button.
 */
@Composable
fun MediaPickerButton(
    onAdded: (List<MediaAssetEntity>) -> Unit,
    modifier: Modifier = Modifier,
    role: MediaRole = MediaRole.PICTURE,
    multiple: Boolean = true,
    allowVideo: Boolean = role == MediaRole.PICTURE,
    enabled: Boolean = true,
    onImportingChange: (Boolean) -> Unit = {},
) {
    val store = appContainer().mediaStore
    // A screen can have several of these buttons, each with its own import.
    val importKey = rememberSaveable { uuidV7() }
    val importer: MediaImportViewModel = viewModel(key = importKey, factory = MediaImportViewModel.Factory)
    val state by importer.state.collectAsStateWithLifecycle()

    val currentOnAdded by rememberUpdatedState(onAdded)
    LaunchedEffect(state.added) {
        val added = state.added
        if (added.isNotEmpty()) {
            importer.onHandedOver()
            currentOnAdded(added)
        }
    }

    // Until the files have been handed over, not only until they are stored.
    val importing = state.isImporting || state.added.isNotEmpty()
    val currentOnImportingChange by rememberUpdatedState(onImportingChange)
    LaunchedEffect(importing) { currentOnImportingChange(importing) }

    // Saved, because Android may end the app while the camera is open.
    var capture by rememberSaveable { mutableStateOf<String?>(null) }
    val onCaptured: (Boolean) -> Unit = { taken ->
        val name = capture
        capture = null
        if (taken && name != null) importer.importCapture(name)
    }
    val photoCamera = rememberLauncherForActivityResult(
        contract = remember { ActivityResultContracts.TakePicture() },
        onResult = onCaptured,
    )
    val videoCamera = rememberLauncherForActivityResult(
        contract = remember { ActivityResultContracts.CaptureVideo() },
        onResult = onCaptured,
    )
    val pickOne = rememberLauncherForActivityResult(
        contract = remember { ActivityResultContracts.PickVisualMedia() },
        onResult = { uri -> if (uri != null) importer.importFrom(listOf(uri)) },
    )
    val pickSeveral = rememberLauncherForActivityResult(
        contract = remember { ActivityResultContracts.PickMultipleVisualMedia() },
        onResult = { uris -> importer.importFrom(uris) },
    )

    var menuOpen by remember { mutableStateOf(false) }
    var noApp by remember { mutableStateOf(false) }

    fun launchApp(launch: () -> Unit) {
        menuOpen = false
        noApp = try {
            launch()
            false
        } catch (e: ActivityNotFoundException) {
            true
        }
    }

    fun openCamera(video: Boolean) = launchApp {
        val name = store.newCapture(video)
        capture = name
        val camera = if (video) videoCamera else photoCamera
        camera.launch(store.captureUri(name))
    }

    // Which camera opens once the permission is there. Saved, as the question can outlive the activity.
    var pendingVideo by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val cameraAccess = rememberCameraAccess(
        onGranted = {
            val video = pendingVideo
            pendingVideo = null
            if (video != null) openCamera(video)
        },
    )

    fun chooseCamera(video: Boolean) {
        menuOpen = false
        pendingVideo = video
        cameraAccess.request()
    }

    fun openGallery() = launchApp {
        val request = PickVisualMediaRequest(
            if (allowVideo) {
                ActivityResultContracts.PickVisualMedia.ImageAndVideo
            } else {
                ActivityResultContracts.PickVisualMedia.ImageOnly
            },
        )
        if (multiple) pickSeveral.launch(request) else pickOne.launch(request)
    }

    Column(modifier) {
        Box {
            OutlinedButton(onClick = { menuOpen = true }, enabled = enabled && !state.isImporting) {
                if (state.isImporting) {
                    CircularProgressIndicator(Modifier.size(ButtonDefaults.IconSize), strokeWidth = 2.dp)
                } else {
                    Icon(
                        painter = painterResource(
                            if (role == MediaRole.REPORT) R.drawable.ic_media_report else R.drawable.ic_media_add,
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize),
                    )
                }
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(
                    stringResource(
                        when {
                            state.isImporting -> R.string.media_adding
                            role == MediaRole.REPORT -> R.string.media_add_report
                            else -> R.string.media_add_picture
                        },
                    ),
                )
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                SourceItem(stringResource(R.string.media_take_photo), R.drawable.ic_media_camera) {
                    chooseCamera(video = false)
                }
                if (allowVideo) {
                    SourceItem(stringResource(R.string.media_record_video), R.drawable.ic_media_video) {
                        chooseCamera(video = true)
                    }
                }
                SourceItem(stringResource(R.string.media_choose), R.drawable.ic_media_gallery) { openGallery() }
            }
        }
        val problem = when {
            noApp -> stringResource(R.string.media_no_app)
            state.failed > 0 -> pluralStringResource(R.plurals.media_failed, state.failed, state.failed)
            else -> null
        }
        if (cameraAccess.wasRefused) CameraRefusedHint()
        if (problem != null) {
            Text(
                text = problem,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun SourceItem(text: String, @DrawableRes icon: Int, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text) },
        onClick = onClick,
        leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
    )
}
