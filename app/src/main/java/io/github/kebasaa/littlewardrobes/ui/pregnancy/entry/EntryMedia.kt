package io.github.kebasaa.littlewardrobes.ui.pregnancy.entry

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.ui.common.media.GalleryItem
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaPickerButton
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaThumbnail
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaViewer
import io.github.kebasaa.littlewardrobes.ui.common.media.positionText

/**
 * The pictures, videos and reports of an entry, each with its caption (PREG-04). Pictures and reports
 * have buttons of their own, because a report is never the profile picture (CHD-08).
 */
@Composable
internal fun EntryMedia(
    form: EntryForm,
    media: List<GalleryItem>,
    onEdit: ((EntryForm) -> EntryForm) -> Unit,
    onAddingPicturesChange: (Boolean) -> Unit,
    onAddingReportsChange: (Boolean) -> Unit,
) {
    var openIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(media.isEmpty()) {
        // After the last one was removed; else the next one added would open by itself.
        if (media.isEmpty()) openIndex = null
    }

    Column(Modifier.padding(vertical = 4.dp)) {
        media.forEachIndexed { index, item ->
            key(item.key) {
                MediaRow(
                    item = item,
                    description = positionText(item, index, media.size),
                    caption = form.captions[item.key] ?: item.caption.orEmpty(),
                    onCaptionChange = { caption -> onEdit { it.withCaption(item.key, caption) } },
                    onOpen = { openIndex = index },
                )
            }
        }
        val removed = form.removedMedia.size
        if (removed > 0) {
            TextButton(
                onClick = { onEdit { it.copy(removedMedia = emptyList()) } },
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .heightIn(min = 48.dp),
            ) {
                Text(pluralStringResource(R.plurals.pregnancy_media_back, removed, removed))
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            MediaPickerButton(
                onAdded = { added -> onEdit { it.withMedia(added.map { asset -> asset.id }, MediaRole.PICTURE) } },
                role = MediaRole.PICTURE,
                onImportingChange = onAddingPicturesChange,
            )
            MediaPickerButton(
                onAdded = { added -> onEdit { it.withMedia(added.map { asset -> asset.id }, MediaRole.REPORT) } },
                role = MediaRole.REPORT,
                onImportingChange = onAddingReportsChange,
            )
        }
    }

    val index = openIndex
    if (index != null) {
        MediaViewer(
            items = media,
            initialIndex = index,
            onDismiss = { openIndex = null },
            onRemove = { item -> onEdit { it.withoutMedia(item.key) } },
        )
    }
}

@Composable
private fun MediaRow(
    item: GalleryItem,
    description: String,
    caption: String,
    onCaptionChange: (String) -> Unit,
    onOpen: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Box(
            Modifier
                .size(72.dp)
                .clip(MaterialTheme.shapes.medium)
                .clickable(
                    onClickLabel = stringResource(R.string.media_open),
                    role = Role.Button,
                    onClick = onOpen,
                ),
        ) {
            MediaThumbnail(
                asset = item.asset,
                contentDescription = description,
                modifier = Modifier.size(72.dp),
            )
            if (item.role == MediaRole.REPORT) {
                Icon(
                    painter = painterResource(R.drawable.ic_media_report),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.small)
                        .padding(2.dp)
                        .size(20.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        OutlinedTextField(
            value = caption,
            onValueChange = onCaptionChange,
            label = { Text(stringResource(R.string.pregnancy_caption)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.weight(1f),
        )
    }
}
