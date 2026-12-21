package io.github.kebasaa.littlewardrobes.ui.milestones.reference

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.domain.milestones.AgeComparison
import io.github.kebasaa.littlewardrobes.domain.milestones.MilestoneAge
import io.github.kebasaa.littlewardrobes.domain.milestones.compare
import io.github.kebasaa.littlewardrobes.domain.milestones.milestoneAge
import io.github.kebasaa.littlewardrobes.domain.milestones.referencesFor
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneReference
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.ComparisonDisclaimer
import io.github.kebasaa.littlewardrobes.ui.common.CorrectedAgeNote
import io.github.kebasaa.littlewardrobes.ui.milestones.record.MilestoneToCompare

/**
 * The typical ages of a milestone in its form, and the child's age beside them (REF-02 to REF-05).
 * Each source stands apart. Only one with a range says earlier, within or later. Shows nothing for a
 * milestone without a source.
 *
 * @param isNew it is not recorded yet. The form then starts with today's date, so nothing is compared
 *   as long as it says today: parents who only look, or who are about to enter an earlier date, would
 *   read about a day they did not choose.
 */
@Composable
internal fun MilestoneComparison(
    milestone: MilestoneToCompare,
    isNew: Boolean,
    viewModel: MilestoneReferenceViewModel = viewModel(factory = MilestoneReferenceViewModel.Factory),
) {
    val child = milestone.child
    val basis = rememberAgeBasis(viewModel, child.id) ?: return
    val catalogue by viewModel.catalogue.collectAsStateWithLifecycle()
    val references = remember(catalogue, child, milestone.milestoneKey) {
        catalogue?.referencesFor(milestone.milestoneKey, child.gender, child.referenceSex).orEmpty()
    }
    if (references.isEmpty()) return

    val resources = LocalResources.current
    val suggested = Achieved.OnDate(rememberToday())
    val hasWindow = references.any { it is MilestoneReference.Window }
    val shown = if (isNew && milestone.achieved == suggested) {
        null
    } else {
        val age = milestoneAge(milestone.achieved, basis)
        val text = yourChildText(resources, milestone.achieved, basis, inTenths = hasWindow)
        if (age == null || text == null) null else ShownAge(age, text)
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.milestones_typical_title),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() },
                )
                // A range has it beside its band.
                if (shown != null && !hasWindow) {
                    Text(shown.text, style = MaterialTheme.typography.bodyMedium)
                }
                references.forEach { SourceValue(it, shown) }
                if (basis.isCorrected) CorrectedAgeNote(basis)
                ComparisonDisclaimer(corrected = basis.isCorrected)
            }
            SourceNotes(
                label = stringResource(R.string.milestones_typical_about_sources),
                sourceIds = references.map { it.sourceId }.distinct(),
            )
        }
    }
}

/** What one source says. */
@Composable
private fun SourceValue(reference: MilestoneReference, shown: ShownAge?) {
    val resources = LocalResources.current
    val source = rememberMilestoneNames().source(reference.sourceId)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = forSex(resources, reference.sex, source),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (reference) {
            is MilestoneReference.Window -> {
                if (shown != null) ResultText(reference, shown.age)
                AgeBand(reference, shown)
            }
            is MilestoneReference.MostBy, is MilestoneReference.MedianOnly ->
                Text(referenceText(resources, reference), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Every result has the same look, so that none seems better than another. */
@Composable
private fun ResultText(window: MilestoneReference.Window, age: MilestoneAge) {
    val result = window.compare(age)
    val typography = MaterialTheme.typography
    Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        Text(
            text = stringResource(result.text),
            // A sentence and not a result.
            style = if (result == AgeComparison.UNKNOWN) typography.bodyMedium else typography.titleMedium,
        )
        if (result == AgeComparison.EARLIER_OR_WITHIN || result == AgeComparison.WITHIN_OR_LATER) {
            Text(stringResource(R.string.milestones_typical_fits_both), style = typography.bodyMedium)
        }
    }
}
