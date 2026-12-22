package io.github.kebasaa.littlewardrobes.ui.pregnancy.close

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import io.github.kebasaa.littlewardrobes.ui.pregnancy.ClosePregnancyRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.OptionalDateField
import io.github.kebasaa.littlewardrobes.ui.pregnancy.form.YEARS_BACK
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Closes a pregnancy without a birth (PREG-11). */
internal class ClosePregnancyViewModel(
    private val pregnancyId: String,
    private val pregnancies: PregnancyRepository,
) : ViewModel() {
    val hasSeveralBabies: StateFlow<Boolean> = pregnancies.pregnancy(pregnancyId)
        .map { pregnancy -> pregnancy != null && pregnancy.names.size > 1 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = false)

    var isClosed: Boolean by mutableStateOf(false)
        private set

    private var closing = false

    fun close(date: LocalDate?, note: String) {
        // A second tap must not add the note twice.
        if (closing) return
        closing = true
        launchChange {
            pregnancies.close(pregnancyId, date, note.trim().ifEmpty { null })
            isClosed = true
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                val route = createSavedStateHandle().toRoute<ClosePregnancyRoute>()
                ClosePregnancyViewModel(route.pregnancyId, container.pregnancies)
            }
        }
    }
}

/**
 * Says calmly what closing a record does, and asks for nothing: no reason, no confirmation. A date and
 * a note can be added. Nothing is lost, and the record can be opened again at any time.
 */
@Composable
internal fun ClosePregnancyScreen(
    onBack: () -> Unit,
    onClosed: () -> Unit,
    viewModel: ClosePregnancyViewModel = viewModel(factory = ClosePregnancyViewModel.Factory),
) {
    val hasSeveralBabies by viewModel.hasSeveralBabies.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel.isClosed) {
        if (viewModel.isClosed) onClosed()
    }
    var date by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    val today = rememberToday()

    SecondaryScreenScaffold(title = stringResource(R.string.pregnancy_close), onBack = onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(stringResource(R.string.pregnancy_close_text), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(R.string.pregnancy_close_effect),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 12.dp),
            )
            if (hasSeveralBabies) {
                Text(
                    text = stringResource(R.string.pregnancy_close_several),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            OptionalDateField(
                label = stringResource(R.string.pregnancy_close_date),
                date = date,
                // As far back as the due date of an earlier pregnancy.
                earliest = today.minusYears(YEARS_BACK),
                latest = today,
                today = today,
                onChange = { date = it },
                modifier = Modifier.padding(top = 24.dp),
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.pregnancy_note)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
            Button(
                onClick = { viewModel.close(date, note) },
                modifier = Modifier
                    .padding(vertical = 24.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.pregnancy_close_confirm))
            }
        }
    }
}
