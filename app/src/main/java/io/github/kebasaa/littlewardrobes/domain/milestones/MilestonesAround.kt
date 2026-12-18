package io.github.kebasaa.littlewardrobes.domain.milestones

import io.github.kebasaa.littlewardrobes.reference.milestones.Milestone
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneReference
import kotlin.math.abs

/** A milestone that is typical of an age, with the references that say so. */
data class TypicalMilestone(val milestone: Milestone, val references: List<MilestoneReference>)

/**
 * The ages at which a milestone is shown as typical; null if the reference cannot say.
 *
 * - A window: from its lowest to its highest percentile.
 * - The age by which most children do it: the months before that age, a quarter of it but at least 3,
 *   which is about the time since the CDC's previous checklist. Never after it, when the sentence
 *   would read like a deadline that has passed.
 * - A median alone: never. Without a range beside it, it would look like a target (REF-03).
 */
internal fun MilestoneReference.typicalSpan(): ClosedFloatingPointRange<Double>? = when (this) {
    is MilestoneReference.Window -> fromMonths..toMonths
    is MilestoneReference.MostBy -> (months - maxOf(3.0, months / 4))..months
    is MilestoneReference.MedianOnly -> null
}

/**
 * A few milestones typical of [ageMonths]: at most one per domain, the one whose ages the child is
 * most in the middle of. It is neither the next one nor the one that most children already do. In the
 * order of [milestones], which is by domain and not by age, so that it does not look like a sequence.
 *
 * @param milestones those without a record.
 * @param referencesOf as `MilestoneCatalogue.referencesFor`.
 */
fun typicalMilestones(
    ageMonths: Double,
    milestones: List<Milestone>,
    referencesOf: (milestoneKey: String) -> List<MilestoneReference>,
): List<TypicalMilestone> {
    class Candidate(val typical: TypicalMilestone, val distance: Double)

    return milestones
        .mapNotNull { milestone ->
            val all = referencesOf(milestone.key)
            // A window says more than the age by which most children do it, and one line is enough here.
            val references = all.filterIsInstance<MilestoneReference.Window>()
                .ifEmpty { all.filterIsInstance<MilestoneReference.MostBy>() }
            references.mapNotNull { it.typicalSpan() }
                .filter { ageMonths in it }
                .minOfOrNull { abs(ageMonths - (it.start + it.endInclusive) / 2) }
                ?.let { Candidate(TypicalMilestone(milestone, references), it) }
        }
        .groupBy { it.typical.milestone.domain }
        .values
        .mapNotNull { candidates -> candidates.minByOrNull { it.distance }?.typical }
}
