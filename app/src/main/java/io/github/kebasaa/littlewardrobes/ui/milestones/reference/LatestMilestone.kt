package io.github.kebasaa.littlewardrobes.ui.milestones.reference

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.data.repo.achieved
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.domain.milestones.AgeComparison
import io.github.kebasaa.littlewardrobes.domain.milestones.MilestoneAge
import io.github.kebasaa.littlewardrobes.domain.milestones.compare
import io.github.kebasaa.littlewardrobes.domain.milestones.milestoneAge
import io.github.kebasaa.littlewardrobes.domain.milestones.referencesFor
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneCatalogue
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneReference
import io.github.kebasaa.littlewardrobes.ui.common.ComparisonDisclaimer
import io.github.kebasaa.littlewardrobes.ui.common.CorrectedAgeNote
import io.github.kebasaa.littlewardrobes.ui.common.NoteText
import io.github.kebasaa.littlewardrobes.ui.milestones.MilestonesState
import io.github.kebasaa.littlewardrobes.ui.milestones.record.MilestoneEntry
import io.github.kebasaa.littlewardrobes.ui.milestones.record.achievedText
import io.github.kebasaa.littlewardrobes.ui.milestones.record.latestFirst

/** A recorded milestone that has a typical range, with the child's age to compare. */
internal class RecordInRange(
    val entry: MilestoneEntry,
    val milestoneKey: String,
    val achieved: Achieved,
    val age: MilestoneAge,
    /** One, or one for boys and one for girls. Never empty. */
    val windows: List<MilestoneReference.Window>,
)

/** The latest record among [entries] that can be compared with a range; null if there is none. */
internal fun latestInRange(
    entries: List<MilestoneEntry>,
    child: ChildEntity,
    basis: AgeBasis,
    catalogue: MilestoneCatalogue,
): RecordInRange? = entries.latestFirst(child.birthDate).firstNotNullOfOrNull { entry ->
    val key = entry.type.builtIn?.key
    val achieved = entry.record?.achieved
    val age = achieved?.let { milestoneAge(it, basis) }
    if (key == null || achieved == null || age == null) {
        null
    } else {
        catalogue.referencesFor(key, child.gender, child.referenceSex)
            .filterIsInstance<MilestoneReference.Window>()
            .takeIf { it.isNotEmpty() }
            ?.let { RecordInRange(entry, key, achieved, age, it) }
    }
}

/**
 * The latest milestone of a [domain] that has a typical range, on a bar from the birth on (REF-02 to REF-05). Nothing
 * is said about those that are not recorded. Shows nothing if none can be compared.
 *
 * @param onOpen shows the record, with all sources.
 */
@Composable
internal fun LatestMilestone(
    state: MilestonesState,
    domain: MilestoneDomain,
    onOpen: (MilestoneEntry) -> Unit,
    viewModel: MilestoneReferenceViewModel = viewModel(factory = MilestoneReferenceViewModel.Factory),
) {
    val child = state.child
    val basis = rememberAgeBasis(viewModel, child.id) ?: return
    val catalogue by viewModel.catalogue.collectAsStateWithLifecycle()
    val latest = remember(catalogue, state, domain, basis) {
        catalogue?.let { known ->
            latestInRange(state.entries.filter { it.type.domain == domain }, child, basis, known)
        }
    } ?: return
    val resources = LocalResources.current
    val ageText = yourChildText(resources, latest.achieved, basis, inTenths = true) ?: return
    val shown = ShownAge(latest.age, ageText)
    val shape = MaterialTheme.shapes.large
    val typography = MaterialTheme.typography
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(shape)
            .clickable(onClickLabel = stringResource(R.string.milestones_open)) { onOpen(latest.entry) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(18.dp)) {
            Text(rememberMilestoneNames().name(latest.milestoneKey), style = typography.titleLarge)
            Text(achievedText(resources, latest.achieved, child.birthDate), style = typography.bodyMedium)
            latest.entry.record?.notes?.takeIf { it.isNotBlank() }?.let { NoteText(it) }
            latest.windows.forEach { window ->
                RangeBar(
                    window = window,
                    shown = shown,
                    name = child.name?.takeIf { it.isNotBlank() },
                    modifier = Modifier.padding(top = 10.dp),
                )
                RangeText(window, latest.age)
            }
            if (basis.isCorrected) CorrectedAgeNote(basis)
            ComparisonDisclaimer(Modifier.padding(top = 2.dp), corrected = basis.isCorrected)
        }
    }
}

/** The result in words, every one with the same look, and where the range is from. */
@Composable
private fun RangeText(window: MilestoneReference.Window, age: MilestoneAge) {
    val resources = LocalResources.current
    val source = forSex(resources, window.sex, rememberMilestoneNames().source(window.sourceId))
    val result = window.compare(age)
    Column {
        Text(stringResource(result.text), style = MaterialTheme.typography.bodyMedium)
        if (result == AgeComparison.EARLIER_OR_WITHIN || result == AgeComparison.WITHIN_OR_LATER) {
            Text(
                text = stringResource(R.string.milestones_typical_fits_both),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(
            text = stringResource(R.string.milestones_typical_by_source, source, rangeText(resources, window)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
