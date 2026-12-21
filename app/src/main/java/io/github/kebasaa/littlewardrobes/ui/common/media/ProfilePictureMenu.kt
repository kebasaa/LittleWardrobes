package io.github.kebasaa.littlewardrobes.ui.common.media

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.media.isVideo
import io.github.kebasaa.littlewardrobes.data.repo.PictureOwner
import io.github.kebasaa.littlewardrobes.data.repo.ProfilePictureRepository
import io.github.kebasaa.littlewardrobes.data.repo.beganAsPregnancy
import io.github.kebasaa.littlewardrobes.ui.children.childLabel
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.ChildAvatar
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

class ProfilePictureViewModel(private val pictures: ProfilePictureRepository) : ViewModel() {
    /** To ask whose picture the photo [linkId] becomes. */
    data class Question(val linkId: String, val owners: List<PictureOwner>)

    /** Null unless the photo belongs to several babies. */
    var question: Question? by mutableStateOf(null)
        private set

    private val done = Channel<Boolean>(Channel.BUFFERED)

    /** Whether it worked, after each time. */
    val results: Flow<Boolean> = done.receiveAsFlow()

    /** Sets the picture, or asks whose if the photo belongs to several. */
    fun choose(linkId: String) {
        viewModelScope.launch {
            val owners = pictures.owners(linkId)
            if (owners.size > 1) {
                question = Question(linkId, owners)
            } else {
                set(linkId, owners.singleOrNull()?.child)
            }
        }
    }

    /** The answer to [question]; null if it is cancelled. */
    fun answer(child: ChildEntity?) {
        val asked = question ?: return
        question = null
        if (child != null) set(asked.linkId, child)
    }

    private fun set(linkId: String, child: ChildEntity?) = launchChange {
        done.send(child != null && pictures.choose(child.id, linkId))
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LittleWardrobesApp
                ProfilePictureViewModel(app.container.profilePictures)
            }
        }
    }
}

/**
 * The menu of an opened photo, to make it the profile picture (CHD-08, PREG-14). Nothing for a video, a
 * report, or a photo that is not saved with its record yet, and nothing on a phone with viewing only.
 *
 * @param messages gets the confirmation.
 */
@Composable
internal fun ProfilePictureMenu(item: GalleryItem, messages: SnackbarHostState) {
    val linkId = item.linkId
    if (linkId == null || item.role != MediaRole.PICTURE || item.asset.isVideo || !LocalCanChange.current) return

    val viewModel: ProfilePictureViewModel = viewModel(factory = ProfilePictureViewModel.Factory)
    val resources = LocalResources.current
    LaunchedEffect(viewModel, resources, messages) {
        viewModel.results.collect { isSet ->
            messages.showSnackbar(
                resources.getString(
                    if (isSet) R.string.media_profile_picture_set else R.string.media_profile_picture_failed,
                ),
            )
        }
    }

    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.media_picture_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.media_profile_picture)) },
                onClick = {
                    expanded = false
                    viewModel.choose(linkId)
                },
            )
        }
    }

    val question = viewModel.question
    if (question != null) WhosePicture(question.owners, onAnswer = viewModel::answer)
}

/** Which of the babies gets the picture. */
@Composable
private fun WhosePicture(owners: List<PictureOwner>, onAnswer: (ChildEntity?) -> Unit) {
    val resources = LocalResources.current
    val today = rememberToday()
    AlertDialog(
        onDismissRequest = { onAnswer(null) },
        title = { Text(stringResource(R.string.media_profile_picture_whose)) },
        text = {
            // Scrolls if the text is large.
            Column(Modifier.verticalScroll(rememberScrollState())) {
                owners.forEach { (child, picture) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button, onClick = { onAnswer(child) })
                            .heightIn(min = 56.dp)
                            .padding(vertical = 8.dp),
                    ) {
                        ChildAvatar(picture, child.gender)
                        Text(
                            text = childLabel(
                                resources = resources,
                                child = child,
                                number = child.babyIndex.takeIf { child.beganAsPregnancy() },
                                today = today,
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
        },
        // A tap on one of them is the answer.
        confirmButton = {
            TextButton(onClick = { onAnswer(null) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.child_form_cancel))
            }
        },
    )
}
