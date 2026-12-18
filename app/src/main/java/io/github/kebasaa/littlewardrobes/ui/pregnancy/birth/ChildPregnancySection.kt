package io.github.kebasaa.littlewardrobes.ui.pregnancy.birth

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.data.repo.beganAsPregnancy
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.notifications.PhotoReminderNotification
import io.github.kebasaa.littlewardrobes.ui.inventory.launchChange
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyRecordRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.statusText
import io.github.kebasaa.littlewardrobes.ui.settings.pregnancies.RecordRow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

/**
 * The pregnancy of a child.
 *
 * @property profile null if there is none yet.
 * @property isLinked the parents have added it to the profile, which did not begin as this pregnancy.
 * @property isBorn false once the birth was undone, here or on the other phone.
 * @property hasRecords something was recorded for the children since the birth.
 */
internal data class ChildPregnancy(
    val profile: PregnancyProfile?,
    val isLinked: Boolean = false,
    val isBorn: Boolean = false,
    val hasRecords: Boolean = false,
)

internal class ChildPregnancyViewModel(
    private val childId: String,
    children: ChildRepository,
    private val pregnancies: PregnancyRepository,
    /** The birth of these children was undone. */
    private val onUndone: (childIds: List<String>) -> Unit,
) : ViewModel() {
    /** Null until it has been read. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<ChildPregnancy?> = children.child(childId)
        .flatMapLatest { child ->
            val pregnancyId = child?.pregnancyId
            if (child == null || pregnancyId == null) {
                flowOf(ChildPregnancy(profile = null))
            } else {
                val isOwnLink = !child.beganAsPregnancy()
                combine(
                    pregnancies.pregnancy(pregnancyId),
                    pregnancies.hasRecordsSinceBirth(pregnancyId),
                ) { profile, hasRecords ->
                    ChildPregnancy(
                        profile = profile,
                        isLinked = profile != null && isOwnLink,
                        isBorn = child.birthDate != null,
                        hasRecords = hasRecords,
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    /** After [undoBirth]: whether the pregnancy is ongoing again. Null before that. */
    var isExpectedAgain: Boolean? by mutableStateOf(null)
        private set

    fun unlink() = launchChange { pregnancies.unlink(childId) }

    fun undoBirth(pregnancyId: String) {
        val numbers = state.value?.profile?.babies.orEmpty().map { it.number }
        launchChange {
            val isOngoing = pregnancies.undoBirth(pregnancyId)
            onUndone(numbers.map { FixedIds.expectedBaby(pregnancyId, it) })
            isExpectedAgain = isOngoing
        }
    }

    companion object {
        fun factory(childId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LittleWardrobesApp
                ChildPregnancyViewModel(
                    childId = childId,
                    children = app.container.children,
                    pregnancies = app.container.pregnancies,
                    // A photo reminder that is still among the notifications.
                    onUndone = { childIds -> childIds.forEach { PhotoReminderNotification.cancel(app, it) } },
                )
            }
        }
    }
}

/**
 * The pregnancy in the profile of a child (PREG-08): a row that opens it, or that adds it afterwards. Below
 * it, the way back: unlinking it, or undoing the birth of a child whose profile began as the pregnancy.
 *
 * @param onOpen shows the screen of a route. What is in the form around this is kept meanwhile.
 * @param onBirthUndone this profile is gone. Gets the pregnancy that is a profile again, or null if it stays
 *   completed by another child.
 */
@Composable
internal fun ChildPregnancySection(
    childId: String,
    onOpen: (route: Any) -> Unit,
    onBirthUndone: (pregnancyId: String?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChildPregnancyViewModel =
        viewModel(key = "pregnancyOf:$childId", factory = ChildPregnancyViewModel.factory(childId)),
) {
    val current by viewModel.state.collectAsStateWithLifecycle()
    val state = current ?: return
    val pregnancy = state.profile?.pregnancy
    val areSeveral = state.profile?.babies.orEmpty().size > 1
    val isExpectedAgain = viewModel.isExpectedAgain
    LaunchedEffect(isExpectedAgain) {
        if (isExpectedAgain != null) onBirthUndone(pregnancy?.id.takeIf { isExpectedAgain })
    }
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
        if (state.isLinked) {
            ConfirmedButton(
                label = R.string.birth_unlink,
                title = R.string.birth_unlink_title,
                text = stringResource(R.string.birth_unlink_text),
                confirm = R.string.birth_unlink_confirm,
                onConfirm = { viewModel.unlink() },
            )
        } else if (pregnancy != null && state.isBorn && pregnancy.status != PregnancyStatus.CLOSED) {
            ConfirmedButton(
                label = R.string.birth_undo,
                title = R.string.birth_undo_title,
                text = listOfNotNull(
                    if (areSeveral) R.string.birth_undo_text_several else R.string.birth_undo_text,
                    R.string.birth_undo_records.takeIf { state.hasRecords },
                ).map { stringResource(it) }.joinToString("\n\n"),
                confirm = R.string.birth_undo_confirm,
                onConfirm = { viewModel.undoBirth(pregnancy.id) },
            )
        }
    }
}

/** Asks before it does something that cannot be taken back with one tap. */
@Composable
private fun ConfirmedButton(
    @StringRes label: Int,
    @StringRes title: Int,
    text: String,
    @StringRes confirm: Int,
    onConfirm: () -> Unit,
) {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    TextButton(
        onClick = { isAsking = true },
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .heightIn(min = 48.dp),
    ) {
        Text(stringResource(label))
    }
    if (isAsking) {
        AlertDialog(
            onDismissRequest = { isAsking = false },
            title = { Text(stringResource(title)) },
            text = { Text(text) },
            confirmButton = {
                TextButton(
                    onClick = {
                        isAsking = false
                        onConfirm()
                    },
                ) {
                    Text(stringResource(confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { isAsking = false }) { Text(stringResource(R.string.pregnancy_cancel)) }
            },
        )
    }
}
