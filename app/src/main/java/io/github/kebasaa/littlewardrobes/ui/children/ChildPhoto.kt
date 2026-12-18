package io.github.kebasaa.littlewardrobes.ui.children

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.ui.common.ChildAvatar
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaPickerButton
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaThumbnail

/**
 * The profile photo in the form (CHD-08): [picture] as it will be shown, a button to choose a fixed
 * photo and, if there is one, a button to go back to the newest picture.
 */
@Composable
fun ChildPhotoSection(
    picture: MediaAssetEntity?,
    isNew: Boolean,
    hasFixedPhoto: Boolean,
    onPhotoChange: (assetId: String?) -> Unit,
    onAddingChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        ChildAvatar(picture, size = 88.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            ChildPhotoPicker(onPicked = { onPhotoChange(it.id) }, onAddingChange = onAddingChange)
            if (hasFixedPhoto) {
                TextButton(onClick = { onPhotoChange(null) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(if (isNew) R.string.child_photo_remove else R.string.child_photo_newest))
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

/** The picture of a child, or the child symbol if its file is not on this phone. */
@Composable
fun ChildPhoto(picture: MediaAssetEntity, modifier: Modifier = Modifier) {
    MediaThumbnail(
        asset = picture,
        contentDescription = null,
        modifier = modifier,
        placeholder = R.drawable.ic_child_placeholder,
    )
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
