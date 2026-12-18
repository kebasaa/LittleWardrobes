package io.github.kebasaa.littlewardrobes.ui.milestones.record

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.data.repo.MilestoneRepository
import io.github.kebasaa.littlewardrobes.data.repo.OwnMilestoneDetails
import io.github.kebasaa.littlewardrobes.data.repo.details
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.inventory.launchChange
import io.github.kebasaa.littlewardrobes.ui.milestones.OwnMilestoneRoute
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What is in the form. */
@Serializable
internal data class OwnMilestoneForm(
    val name: String = "",
    val domain: MilestoneDomain? = null,
    val note: String = "",
) {
    /** Null while the name or the domain is missing. */
    val details: OwnMilestoneDetails?
        get() = if (name.isBlank() || domain == null) {
            null
        } else {
            OwnMilestoneDetails(name.trim(), domain, note.trim().ifEmpty { null })
        }
}

/** Adds a milestone of the parents' own or changes one (MS-03). */
internal class OwnMilestoneViewModel(
    private val route: OwnMilestoneRoute,
    private val savedState: SavedStateHandle,
    private val milestones: MilestoneRepository,
) : ViewModel() {

    /** Where the form ends. */
    sealed interface Result {
        /** The change is saved, or the milestone is not there. */
        data object Closed : Result

        data class Added(val childId: String, val milestoneId: String) : Result
    }

    /** The form and the milestone as it was when the form was opened. */
    @Serializable
    private data class Draft(val form: OwnMilestoneForm, val original: OwnMilestoneDetails?)

    private var draft: Draft? by mutableStateOf(
        savedState.get<String>(DRAFT)?.let { Json.decodeFromString<Draft>(it) },
    )

    val isNew: Boolean get() = route.milestoneId == null

    /** Null until everything has been read. Survives a rotation and the end of the process. */
    val form: OwnMilestoneForm? get() = draft?.form

    /** How often saving has failed: from the first time on the form says what is missing. */
    var failedSaves: Int by mutableIntStateOf(0)
        private set

    var result: Result? by mutableStateOf(null)
        private set

    private var saving = false

    init {
        if (draft == null) viewModelScope.launch { load() }
    }

    private suspend fun load() {
        if (isNew) {
            val domain = MilestoneDomain.entries.firstOrNull { it.name == route.domain }
            draft = Draft(OwnMilestoneForm(name = route.name, domain = domain), original = null)
            return
        }
        val details = milestones.ownMilestones.first().firstOrNull { it.id == route.milestoneId }?.details
        if (details == null) {
            result = Result.Closed
        } else {
            draft = Draft(OwnMilestoneForm(details.name, details.domain, details.notes.orEmpty()), details)
        }
    }

    fun edit(change: (OwnMilestoneForm) -> OwnMilestoneForm) {
        val new = draft?.let { it.copy(form = change(it.form)) } ?: return
        draft = new
        savedState[DRAFT] = Json.encodeToString(new)
    }

    fun save() {
        val current = draft ?: return
        if (saving) return
        val details = current.form.details
        if (details == null) {
            failedSaves++
            return
        }
        saving = true
        launchChange {
            result = if (route.milestoneId == null || current.original == null) {
                Result.Added(route.childId, milestones.addOwn(details).id)
            } else {
                milestones.updateOwn(route.milestoneId, current.original, details)
                Result.Closed
            }
        }
    }

    companion object {
        private const val DRAFT = "draft"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                val savedState = createSavedStateHandle()
                OwnMilestoneViewModel(savedState.toRoute<OwnMilestoneRoute>(), savedState, container.milestones)
            }
        }
    }
}

/**
 * The form for a milestone of the parents' own: name, domain and note. It is there for all children.
 *
 * @param onAdded a new one, which the parents most likely want to record next.
 */
@Composable
internal fun OwnMilestoneScreen(
    onBack: () -> Unit,
    onAdded: (childId: String, milestoneId: String) -> Unit,
    viewModel: OwnMilestoneViewModel = viewModel(factory = OwnMilestoneViewModel.Factory),
) {
    val result = viewModel.result
    LaunchedEffect(result) {
        when (result) {
            OwnMilestoneViewModel.Result.Closed -> onBack()
            is OwnMilestoneViewModel.Result.Added -> onAdded(result.childId, result.milestoneId)
            null -> Unit
        }
    }

    SecondaryScreenScaffold(
        title = stringResource(
            if (viewModel.isNew) R.string.milestones_own_title else R.string.milestones_own_edit_title,
        ),
        onBack = onBack,
    ) { padding ->
        val form = viewModel.form ?: return@SecondaryScreenScaffold
        val showErrors = viewModel.failedSaves > 0
        val nameMissing = showErrors && form.name.isBlank()
        val domainMissing = showErrors && form.domain == null
        val nameHint = if (nameMissing) R.string.milestones_own_name_missing else R.string.milestones_own_name_hint
        val scroll = rememberScrollState()
        LaunchedEffect(viewModel.failedSaves) {
            if (viewModel.failedSaves > 0) scroll.animateScrollTo(0)
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(scroll)
                .padding(vertical = 8.dp),
        ) {
            OutlinedTextField(
                value = form.name,
                onValueChange = { name -> viewModel.edit { it.copy(name = name) } },
                label = { Text(stringResource(R.string.milestones_own_name)) },
                isError = nameMissing,
                supportingText = { Text(stringResource(nameHint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Text(
                text = stringResource(
                    if (domainMissing) R.string.milestones_own_domain_missing else R.string.milestones_own_domain,
                ),
                style = MaterialTheme.typography.titleSmall,
                color = if (domainMissing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
                    .semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    },
            )
            Column(Modifier.selectableGroup()) {
                MilestoneDomain.entries.forEach { domain ->
                    ChoiceRow(domain.label, isSelected = form.domain == domain) {
                        viewModel.edit { it.copy(domain = domain) }
                    }
                }
            }
            OutlinedTextField(
                value = form.note,
                onValueChange = { note -> viewModel.edit { it.copy(note = note) } },
                label = { Text(stringResource(R.string.milestones_note)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Button(
                onClick = viewModel::save,
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(if (viewModel.isNew) R.string.milestones_own_next else R.string.milestones_save))
            }
        }
    }
}
