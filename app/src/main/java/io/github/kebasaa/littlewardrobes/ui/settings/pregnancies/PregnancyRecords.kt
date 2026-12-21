package io.github.kebasaa.littlewardrobes.ui.settings.pregnancies

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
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
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.pregnancy.pregnancyLabel
import io.github.kebasaa.littlewardrobes.ui.pregnancy.statusText
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** The pregnancies that are no profiles any more: closed, or before a birth. */
internal class PregnancyRecordsViewModel(pregnancies: PregnancyRepository) : ViewModel() {
    /** Null until they have been read. */
    val records: StateFlow<List<PregnancyProfile>?> = pregnancies.notOngoing
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                PregnancyRecordsViewModel(container.pregnancies)
            }
        }
    }
}

/** The closed and earlier records, without pictures: those are on the page of each one. */
@Composable
internal fun PregnancyRecordsScreen(
    onBack: () -> Unit,
    onOpen: (pregnancyId: String) -> Unit,
    viewModel: PregnancyRecordsViewModel = viewModel(factory = PregnancyRecordsViewModel.Factory),
) {
    val read by viewModel.records.collectAsStateWithLifecycle()
    SecondaryScreenScaffold(title = stringResource(R.string.pregnancy_settings_title), onBack = onBack) { padding ->
        val records = read ?: return@SecondaryScreenScaffold
        // The last one can have been reopened, or deleted on another phone, while this list was open.
        if (records.isEmpty()) {
            Text(
                text = stringResource(R.string.pregnancy_settings_records_none),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .padding(padding)
                    .padding(16.dp),
            )
            return@SecondaryScreenScaffold
        }
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            items(records, key = { it.pregnancy.id }) { record ->
                RecordRow(
                    title = pregnancyLabel(record),
                    detail = statusText(LocalResources.current, record.pregnancy),
                    onClick = { onOpen(record.pregnancy.id) },
                )
            }
        }
    }
}

@Composable
internal fun RecordRow(title: String, detail: String?, onClick: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(R.string.pregnancy_open),
                role = Role.Button,
                onClick = onClick,
            )
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (detail != null) {
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
