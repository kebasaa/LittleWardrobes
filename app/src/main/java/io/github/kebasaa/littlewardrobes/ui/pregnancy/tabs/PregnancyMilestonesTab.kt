package io.github.kebasaa.littlewardrobes.ui.pregnancy.tabs

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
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
import io.github.kebasaa.littlewardrobes.data.repo.MilestoneRepository
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneCatalogue
import io.github.kebasaa.littlewardrobes.ui.common.CategoryHeader
import io.github.kebasaa.littlewardrobes.ui.milestones.record.MilestoneType
import io.github.kebasaa.littlewardrobes.ui.milestones.record.label
import io.github.kebasaa.littlewardrobes.ui.milestones.record.milestoneEntries
import io.github.kebasaa.littlewardrobes.ui.milestones.record.rememberMilestoneTexts
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** All milestones that can be recorded after the birth. */
internal class PregnancyMilestonesViewModel(
    milestones: MilestoneRepository,
    catalogue: Deferred<MilestoneCatalogue>,
) : ViewModel() {
    /** By domain; empty until everything has been read. */
    val types: StateFlow<List<MilestoneType>> = milestones.ownMilestones
        .map { own -> milestoneEntries(catalogue.await(), own, records = emptyList()).map { it.type } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = emptyList())

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                PregnancyMilestonesViewModel(container.milestones, container.milestoneCatalogue)
            }
        }
    }
}

/**
 * The milestones before the birth: the same list as a child has, greyed out (PREG-10). Nothing can be
 * recorded yet, and it names no ages.
 */
@Composable
internal fun PregnancyMilestonesTab(
    viewModel: PregnancyMilestonesViewModel = viewModel(factory = PregnancyMilestonesViewModel.Factory),
) {
    val types by viewModel.types.collectAsStateWithLifecycle()
    if (types.isEmpty()) return
    val texts = rememberMilestoneTexts()
    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), modifier = Modifier.fillMaxSize()) {
        item(key = "hint") {
            Text(
                text = stringResource(R.string.pregnancy_milestones_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        types.groupBy { it.domain }.forEach { (domain, ofDomain) ->
            item(key = "domain-${domain?.name}", contentType = "domain") {
                CategoryHeader(stringResource(domain?.label ?: R.string.milestones_domain_unknown))
            }
            items(ofDomain, key = { it.definitionKey }, contentType = { "milestone" }) { type ->
                GreyedMilestone(texts.nameOf(type))
            }
        }
    }
}

/** Material's look of something that cannot be used now. */
private const val DISABLED_ALPHA = 0.38f

@Composable
private fun GreyedMilestone(name: String) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
            .semantics(mergeDescendants = true) { disabled() }
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_ALPHA),
        )
    }
}
