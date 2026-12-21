package io.github.kebasaa.littlewardrobes.ui.children

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.ui.common.ChildAvatar
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaPickerButton
import io.github.kebasaa.littlewardrobes.ui.common.media.appContainer
import io.github.kebasaa.littlewardrobes.ui.common.media.rememberArrival

/**
 * The profile photo in the form (CHD-08): [picture] as it will be shown, else the baby icon for the
 * [gender], a button to choose a photo and, if there is one, a button to remove it.
 */
@Composable
fun ChildPhotoSection(
    picture: MediaAssetEntity?,
    gender: Gender?,
    hasPhoto: Boolean,
    onPhotoChange: (assetId: String?) -> Unit,
    onAddingChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        ChildAvatar(picture, gender, size = 88.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            ChildPhotoPicker(onPicked = { onPhotoChange(it.id) }, onAddingChange = onAddingChange)
            if (hasPhoto) {
                TextButton(onClick = { onPhotoChange(null) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.child_photo_remove))
                }
            } else {
                Text(
                    text = stringResource(R.string.child_photo_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The photo of a child. Draws nothing if its file is not on this phone, so the icon behind it stays. */
@Composable
fun ChildPhoto(picture: MediaAssetEntity, modifier: Modifier = Modifier) {
    var isLoaded by remember(picture.sha256) { mutableStateOf(false) }
    var isMissing by remember(picture.sha256) { mutableStateOf(false) }
    // Loads again when a sync brings the file.
    key(rememberArrival(picture.sha256, isMissing)) {
        AsyncImage(
            model = picture,
            contentDescription = null,
            imageLoader = appContainer().mediaImageLoader,
            // Nothing shines through a picture with transparent parts.
            modifier = if (isLoaded) modifier.background(MaterialTheme.colorScheme.surfaceVariant) else modifier,
            onSuccess = {
                isLoaded = true
                isMissing = false
            },
            onError = { isMissing = true },
            contentScale = ContentScale.Crop,
        )
    }
}

@Composable
private fun ChildPhotoPicker(onPicked: (MediaAssetEntity) -> Unit, onAddingChange: (Boolean) -> Unit) {
    MediaPickerButton(
        onAdded = { onPicked(it.last()) },
        multiple = false,
        allowVideo = false,
        onImportingChange = onAddingChange,
    )
}
