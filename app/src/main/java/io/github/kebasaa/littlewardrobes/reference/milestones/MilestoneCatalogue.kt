package io.github.kebasaa.littlewardrobes.reference.milestones

import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex

/**
 * A built-in milestone, e.g. `gross.walk_alone`. Its name is MilestoneNames.name. Records refer to
 * it as `builtin:<key>` (MilestoneRecordEntity.builtInKey), so a key is never renamed or removed.
 */
data class Milestone(
    val key: String,
    val domain: MilestoneDomain,
    val sortOrder: Int,
)

/** The children a reference value is about. */
enum class MilestoneSex { ALL, BOY, GIRL }

/**
 * What a source says about the age at which children reach a milestone. The three kinds say
 * different things and are never turned into each other (work_plan.md B6). Ages are in months.
 */
sealed interface MilestoneReference {
    val milestoneKey: String

    /** The ID of the source in `SOURCES.md`, e.g. `cdc_ltsae_2022`. Its name is MilestoneNames.source. */
    val sourceId: String
    val sex: MilestoneSex

    /**
     * The ages by which a given percentage of children reached the milestone, by percentile, in
     * rising order. There is at least one percentile on each side of the median; the median itself
     * may be missing.
     */
    data class Window(
        override val milestoneKey: String,
        override val sourceId: String,
        override val sex: MilestoneSex,
        val percentiles: Map<Int, Double>,
    ) : MilestoneReference {
        /** The lowest percentile the source gives, and its age. */
        val lowestPercentile: Int = percentiles.keys.min()
        val fromMonths: Double = percentiles.getValue(lowestPercentile)

        /** The highest percentile the source gives, and its age. */
        val highestPercentile: Int = percentiles.keys.max()
        val toMonths: Double = percentiles.getValue(highestPercentile)

        /** Never to be shown as a target (REF-03). */
        val medianMonths: Double? = percentiles[50]
    }

    /** At [months], at least [share] (0.75 = 75 %) of children do it. Says nothing about when it starts. */
    data class MostBy(
        override val milestoneKey: String,
        override val sourceId: String,
        override val sex: MilestoneSex,
        val months: Double,
        val share: Double,
    ) : MilestoneReference

    /** Half of the children did it by [medianMonths]. Says nothing about the normal range. */
    data class MedianOnly(
        override val milestoneKey: String,
        override val sourceId: String,
        override val sex: MilestoneSex,
        val medianMonths: Double,
    ) : MilestoneReference
}

/**
 * The built-in milestones and what is known about their ages (work_plan.md B6), from
 * `assets/reference/milestones/`. A milestone without a usable source has no references. See
 * [MilestoneCatalogueLoader].
 */
class MilestoneCatalogue internal constructor(
    /** By domain, in display order. */
    val milestones: List<Milestone>,
    val references: List<MilestoneReference>,
) {
    private val milestonesByKey = milestones.associateBy { it.key }
    private val milestonesByDomain = milestones.groupBy { it.domain }
    private val referencesByKey = references.groupBy { it.milestoneKey }

    /** Null for an unknown key, e.g. one recorded by a newer version of the app on another phone. */
    fun milestone(key: String): Milestone? = milestonesByKey[key]

    fun milestonesIn(domain: MilestoneDomain): List<Milestone> = milestonesByDomain[domain].orEmpty()

    /**
     * The references of a milestone for a child compared with [sex], in the order of the file; often
     * none, and more than one if several sources know it. [ReferenceSex.BOTH] gives those of boys and
     * girls where a source tells them apart.
     */
    fun references(milestoneKey: String, sex: ReferenceSex): List<MilestoneReference> =
        referencesByKey[milestoneKey].orEmpty().filter { reference ->
            when (reference.sex) {
                MilestoneSex.ALL -> true
                MilestoneSex.BOY -> sex != ReferenceSex.GIRL
                MilestoneSex.GIRL -> sex != ReferenceSex.BOY
            }
        }
}
