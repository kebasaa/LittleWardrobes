package io.github.kebasaa.littlewardrobes.ui.pregnancy.birth

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.data.repo.beganAsPregnancy
import io.github.kebasaa.littlewardrobes.ui.inventory.launchChange
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyRecordRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.statusText
import io.github.kebasaa.littlewardrobes.ui.settings.pregnancies.RecordRow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * The pregnancy of a child.
 *
 * @property profile null if there is none yet.
 * @property canUnlink the parents have added it to the profile, which did not begin as this pregnancy.
 */
internal data class ChildPregnancy(val profile: PregnancyProfile?, val canUnlink: Boolean)

internal class ChildPregnancyViewModel(
    private val childId: String,
    children: ChildRepository,
    private val pregnancies: PregnancyRepository,
) : ViewModel() {
    /** Null until it has been read. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<ChildPregnancy?> = children.child(childId)
        .flatMapLatest { child ->
            val pregnancyId = child?.pregnancyId
            val profiles: Flow<PregnancyProfile?> =
                if (pregnancyId == null) flowOf(null) else pregnancies.pregnancy(pregnancyId)
            val isOwnLink = child != null && !child.beganAsPregnancy()
            profiles.map { ChildPregnancy(it, canUnlink = it != null && isOwnLink) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    fun unlink() = launchChange { pregnancies.unlink(childId) }

    companion object {
        fun factory(childId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                ChildPregnancyViewModel(childId, container.children, container.pregnancies)
            }
        }
    }
}

/**
 * The pregnancy in the profile of a child (PREG-08): a row that opens it, or that adds it afterwards.
 *
 * @param onOpen shows the screen of a route. What is in the form around this is kept meanwhile.
 */
@Composable
internal fun ChildPregnancySection(
    childId: String,
    onOpen: (route: Any) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChildPregnancyViewModel =
        viewModel(key = "pregnancyOf:$childId", factory = ChildPregnancyViewModel.factory(childId)),
) {
    val current by viewModel.state.collectAsStateWithLifecycle()
    val state = current ?: return
    val pregnancy = state.profile?.pregnancy
    Column(modifier) {
        if (pregnancy == null) {
            RecordRow(
                title = stringResource(R.string.birth_link_add),
                detail = null,
                onClick = { onOpen(LinkPregnancyRoute(childId)) },
            )
        } else {
            RecordRow(
                title = stringResource(R.string.pregnancy_title),
                detail = statusText(LocalResources.current, pregnancy),
                onClick = { onOpen(PregnancyRecordRoute(pregnancy.id)) },
            )
        }
        if (state.canUnlink) UnlinkButton(onUnlink = { viewModel.unlink() })
    }
}

@Composable
private fun UnlinkButton(onUnlink: () -> Unit) {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    TextButton(
        onClick = { isAsking = true },
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .heightIn(min = 48.dp),
    ) {
        Text(stringResource(R.string.birth_unlink))
    }
    if (isAsking) {
        AlertDialog(
            onDismissRequest = { isAsking = false },
            title = { Text(stringResource(R.string.birth_unlink_title)) },
            text = { Text(stringResource(R.string.birth_unlink_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        isAsking = false
                        onUnlink()
                    },
                ) {
                    Text(stringResource(R.string.birth_unlink_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { isAsking = false }) { Text(stringResource(R.string.pregnancy_cancel)) }
            },
        )
    }
}
