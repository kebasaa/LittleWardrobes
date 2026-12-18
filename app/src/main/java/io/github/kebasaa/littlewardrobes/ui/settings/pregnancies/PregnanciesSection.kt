package io.github.kebasaa.littlewardrobes.ui.settings.pregnancies

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.domain.pregnancy.WeekCount
import io.github.kebasaa.littlewardrobes.ui.settings.SettingsSectionHeader
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * @property weekCount null if there is nothing to count.
 * @property hasRecords there are closed or earlier records.
 */
internal data class PregnancySettings(val weekCount: WeekCount? = null, val hasRecords: Boolean = false)

internal class PregnancySettingsViewModel(
    pregnancies: PregnancyRepository,
    private val store: WeekCountStore,
) : ViewModel() {
    val settings: StateFlow<PregnancySettings> =
        combine(pregnancies.ongoing, pregnancies.notOngoing, store.weekCount) { ongoing, records, weekCount ->
            // With closed records only, Settings do not talk of weeks (PREG-11).
            val isCounting = ongoing.isNotEmpty() || records.any { it.pregnancy.status != PregnancyStatus.CLOSED }
            PregnancySettings(weekCount.takeIf { isCounting }, hasRecords = records.isNotEmpty())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = PregnancySettings())

    fun setWeekCount(weekCount: WeekCount) {
        viewModelScope.launch { store.setWeekCount(weekCount) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                PregnancySettingsViewModel(container.pregnancies, container.weekCountStore)
            }
        }
    }
}

/**
 * Settings > Pregnancies: how the weeks are counted, and the way to the closed and earlier records
 * (PREG-11). Not there without a pregnancy. It names no names: Settings are opened for other reasons,
 * too.
 */
@Composable
internal fun PregnanciesSection(
    onOpenRecords: () -> Unit,
    viewModel: PregnancySettingsViewModel = viewModel(factory = PregnancySettingsViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val weekCount = settings.weekCount
    if (weekCount == null && !settings.hasRecords) return
    Column(Modifier.fillMaxWidth()) {
        SettingsSectionHeader(R.string.pregnancy_settings_title)
        if (weekCount != null) WeekCountChoice(weekCount, viewModel::setWeekCount)
        if (settings.hasRecords) {
            RecordRow(
                title = stringResource(R.string.pregnancy_settings_records),
                detail = null,
                onClick = onOpenRecords,
            )
        }
    }
}

@Composable
private fun WeekCountChoice(selected: WeekCount, onSelect: (WeekCount) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(stringResource(R.string.pregnancy_count_title), style = MaterialTheme.typography.titleSmall)
        Text(
            text = stringResource(R.string.pregnancy_count_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Column(Modifier.selectableGroup()) {
        WeekCount.entries.forEach { weekCount ->
            WeekCountRow(weekCount, selected = weekCount == selected, onSelect = { onSelect(weekCount) })
        }
    }
}

@Composable
private fun WeekCountRow(weekCount: WeekCount, selected: Boolean, onSelect: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        // The row handles the click; the button only shows the state.
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(weekCount.label), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(weekCount.example),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@get:StringRes
private val WeekCount.label: Int
    get() = when (this) {
        WeekCount.COMPLETED -> R.string.pregnancy_count_completed
        WeekCount.CURRENT -> R.string.pregnancy_count_current
    }

@get:StringRes
private val WeekCount.example: Int
    get() = when (this) {
        WeekCount.COMPLETED -> R.string.pregnancy_count_completed_example
        WeekCount.CURRENT -> R.string.pregnancy_count_current_example
    }
