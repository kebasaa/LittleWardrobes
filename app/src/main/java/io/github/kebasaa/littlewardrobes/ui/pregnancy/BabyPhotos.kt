package io.github.kebasaa.littlewardrobes.ui.pregnancy

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.media.isVideo
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.ui.common.ChildAvatar
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.media.GalleryItem
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaThumbnail
import kotlinx.coroutines.launch

/**
 * Each baby with its photo or the baby icon, and a button to choose the photo (PREG-14). The button is
 * there as soon as there is a picture to choose. After the birth the photo belongs to the child's own
 * profile.
 *
 * @param pictures all of the pregnancy, oldest first. Videos among them are not offered.
 * @param onChoose gets the ID of the picture, or null to show the icon again. Not offered on a phone with viewing
 *   only.
 */
@Composable
internal fun BabyPhotos(
    profile: PregnancyProfile,
    pictures: List<GalleryItem>,
    onChoose: (babyNumber: Int, assetId: String?) -> Unit,
) {
    // The latest first. The same picture can be in several entries.
    val choices = remember(pictures) {
        pictures.asReversed().filterNot { it.asset.isVideo }.distinctBy { it.asset.id }
    }
    val resources = LocalResources.current
    val isOnlyOne = profile.babies.size == 1
    var choosingFor by rememberSaveable { mutableStateOf<Int?>(null) }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        profile.babies.forEach { baby ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ChildAvatar(baby.photo, baby.gender, size = if (isOnlyOne) 112.dp else 88.dp)
                val canChoose = choices.isNotEmpty() || baby.photo != null
                if (canChoose && profile.pregnancy.status != PregnancyStatus.BORN && LocalCanChange.current) {
                    TextButton(onClick = { choosingFor = baby.number }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(
                            when {
                                !isOnlyOne -> stringResource(
                                    R.string.pregnancy_photo_of,
                                    babyLabel(resources, profile, baby.number),
                                )
                                baby.photo == null -> stringResource(R.string.pregnancy_photo_choose)
                                else -> stringResource(R.string.pregnancy_photo_change)
                            },
                        )
                    }
                }
            }
        }
    }

    // Null also if the other parent's phone has just set this baby aside.
    val baby = profile.babies.firstOrNull { it.number == choosingFor }
    if (baby != null) {
        PhotoSheet(
            title = if (isOnlyOne) {
                stringResource(R.string.pregnancy_photo_choose)
            } else {
                stringResource(R.string.pregnancy_photo_of, babyLabel(resources, profile, baby.number))
            },
            choices = choices,
            chosenId = baby.photo?.id,
            onChoose = { assetId -> onChoose(baby.number, assetId) },
            onClose = { choosingFor = null },
        )
    }
}

/** The pictures to choose from; a tap on one is the choice. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotoSheet(
    title: String,
    choices: List<GalleryItem>,
    chosenId: String?,
    onChoose: (assetId: String?) -> Unit,
    onClose: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun choose(assetId: String?) {
        onChoose(assetId)
        scope.launch {
            sheetState.hide()
            onClose()
        }
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheetState) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 96.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
            }
            if (chosenId != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box {
                        TextButton(onClick = { choose(null) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.child_photo_remove))
                        }
                    }
                }
            }
            items(choices, key = { it.asset.id }) { picture ->
                val isChosen = picture.asset.id == chosenId
                val shape = MaterialTheme.shapes.medium
                Box(
                    Modifier
                        .aspectRatio(1f)
                        .clip(shape)
                        .selectable(
                            selected = isChosen,
                            role = Role.RadioButton,
                            onClick = { choose(picture.asset.id) },
                        ),
                ) {
                    MediaThumbnail(
                        asset = picture.asset,
                        contentDescription = picture.caption,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (isChosen) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .border(3.dp, MaterialTheme.colorScheme.primary, shape),
                        )
                    }
                }
            }
        }
    }
}
