package io.github.kebasaa.littlewardrobes.ui.milestones.reference

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.domain.milestones.TypicalMilestone
import io.github.kebasaa.littlewardrobes.domain.milestones.ageInMonths
import io.github.kebasaa.littlewardrobes.domain.milestones.referencesFor
import io.github.kebasaa.littlewardrobes.domain.milestones.typicalMilestones
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.ComparisonDisclaimer
import io.github.kebasaa.littlewardrobes.ui.common.CorrectedAgeNote
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.milestones.MilestonesState

/**
 * "Around this age": a few milestones of a [domain] that are typical of the child's age now (REF-02). One line until
 * it is opened, so nobody meets typical ages they did not ask for. It is not a list to work through:
 * there are no boxes to tick, no order and no remark about what is not recorded, and a milestone goes
 * away without a word when the child is older than its ages. Shows nothing before the birth, or if no
 * milestone is typical of the age.
 *
 * @param onOpen shows the form of the milestone with this key of the catalogue.
 */
@Composable
internal fun TypicalNow(
    state: MilestonesState,
    domain: MilestoneDomain,
    onOpen: (milestoneKey: String) -> Unit,
    viewModel: MilestoneReferenceViewModel = viewModel(factory = MilestoneReferenceViewModel.Factory),
) {
    val child = state.child
    val basis = rememberAgeBasis(viewModel, child.id) ?: return
    // The corrected age for a child born early; nothing before the due date (GRO-07).
    val today = rememberToday()
    val days = basis.ageDaysOn(today) ?: return
    val corrected = basis.takeIf { it.isCorrectedOn(today) }
    val catalogue by viewModel.catalogue.collectAsStateWithLifecycle()
    val typical: List<TypicalMilestone> = remember(catalogue, state, domain, days) {
        catalogue?.let { known ->
            typicalMilestones(
                ageMonths = ageInMonths(days),
                milestones = state.entries
                    .filter { it.record == null && it.type.domain == domain }
                    .mapNotNull { it.type.builtIn },
                referencesOf = { key -> known.referencesFor(key, child.gender, child.referenceSex) },
            )
        }.orEmpty()
    }
    if (typical.isEmpty()) return

    var isOpen by rememberSaveable { mutableStateOf(false) }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column {
            ExpandLine(
                text = stringResource(R.string.milestones_typical_around),
                isOpen = isOpen,
                onToggle = { isOpen = !isOpen },
                style = MaterialTheme.typography.titleSmall,
            )
            if (isOpen) OpenList(typical, corrected, onOpen)
        }
    }
}

@Composable
private fun OpenList(
    typical: List<TypicalMilestone>,
    corrected: AgeBasis?,
    onOpen: (milestoneKey: String) -> Unit,
) {
    val names = rememberMilestoneNames()
    val sourceIds = typical.flatMap { it.references }.map { it.sourceId }.distinct()
    Column {
        Text(
            text = stringResource(R.string.milestones_typical_around_intro),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
        )
        typical.forEach { TypicalLine(it, onOpen) }
        if (corrected != null) CorrectedAgeNote(corrected, Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp))
        ComparisonDisclaimer(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp), corrected = corrected != null)
        SourceNotes(
            label = stringResource(
                R.string.milestones_typical_sources,
                sourceIds.joinToString("; ") { names.source(it) },
            ),
            sourceIds = sourceIds,
        )
    }
}

/**
 * The name and the typical ages. A tap opens the form, as everywhere in the tab; not on a phone with viewing
 * only.
 */
@Composable
private fun TypicalLine(typical: TypicalMilestone, onOpen: (milestoneKey: String) -> Unit) {
    val resources = LocalResources.current
    val key = typical.milestone.key
    val open = if (LocalCanChange.current) {
        Modifier.clickable(onClickLabel = stringResource(R.string.milestones_open)) { onOpen(key) }
    } else {
        Modifier
    }
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .then(open)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(rememberMilestoneNames().name(key), style = MaterialTheme.typography.bodyLarge)
        typical.references.forEach { reference ->
            Text(
                text = forSex(resources, reference.sex, referenceText(resources, reference)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
