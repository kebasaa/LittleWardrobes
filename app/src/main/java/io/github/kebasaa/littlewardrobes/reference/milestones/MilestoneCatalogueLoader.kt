package io.github.kebasaa.littlewardrobes.reference.milestones

import android.content.res.AssetManager
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.reference.sizes.CsvRow
import io.github.kebasaa.littlewardrobes.reference.sizes.CsvTable

/**
 * Reads and checks the milestone files (work_plan.md B6). Wrong data throws
 * [IllegalArgumentException] with the file and line.
 */
object MilestoneCatalogueLoader {
    private const val CATALOGUE = "milestones/catalogue.csv"
    private const val REFERENCE = "milestones/reference.csv"

    private val PERCENTILES = listOf(1, 3, 10, 25, 50, 75, 90, 97, 99)

    private val CATALOGUE_COLUMNS = listOf("key", "domain", "sort_order")
    private val REFERENCE_COLUMNS = listOf("key", "source", "type", "sex") +
        PERCENTILES.map { "p$it" } +
        listOf("most_by_months", "most_by_share")

    private val KEY = Regex("[a-z]+\\.[a-z][a-z0-9]*(_[a-z0-9]+)*")
    private val SOURCE = Regex("[a-z][a-z0-9]*(_[a-z0-9]+)*")
    private val NUMBER = Regex("\\d+(\\.\\d+)?")

    /** No milestone here is reached later, so a higher number is a mistake, e.g. an age in days. */
    private const val MAX_MONTHS = 120.0

    /** The type column of reference.csv. */
    private enum class ReferenceType { WINDOW, MOST_BY, MEDIAN_ONLY }

    /** Reads files, so call it off the main thread. */
    fun load(assets: AssetManager): MilestoneCatalogue {
        fun read(file: String): String =
            assets.open("reference/$file").bufferedReader().use { it.readText() }
        return parse(read(CATALOGUE), read(REFERENCE))
    }

    fun parse(catalogueCsv: String, referenceCsv: String): MilestoneCatalogue {
        val milestones = parseMilestones(catalogueCsv)
        return MilestoneCatalogue(milestones, parseReferences(referenceCsv, milestones))
    }

    /** What a key of this domain starts with. */
    private fun prefix(domain: MilestoneDomain): String = when (domain) {
        MilestoneDomain.GROSS_MOTOR -> "gross."
        MilestoneDomain.FINE_MOTOR -> "fine."
        MilestoneDomain.LANGUAGE -> "language."
        MilestoneDomain.SOCIAL -> "social."
        MilestoneDomain.COGNITIVE -> "cognitive."
    }

    private fun parseMilestones(csv: String): List<Milestone> {
        val keys = mutableSetOf<String>()
        val sortOrders = mutableSetOf<Pair<MilestoneDomain, Int>>()
        return CsvTable.parse(CATALOGUE, csv, CATALOGUE_COLUMNS).rows.map { row ->
            val milestone = Milestone(
                key = row.text("key"),
                domain = row.enumOf<MilestoneDomain>("domain"),
                sortOrder = row.int("sort_order"),
            )
            if (!KEY.matches(milestone.key) || !milestone.key.startsWith(prefix(milestone.domain))) {
                row.fail("${milestone.key} is not a valid key for ${milestone.domain}")
            }
            if (!keys.add(milestone.key)) row.fail("the key ${milestone.key} is used twice")
            if (!sortOrders.add(milestone.domain to milestone.sortOrder)) {
                row.fail("sort_order ${milestone.sortOrder} is used twice in ${milestone.domain}")
            }
            milestone
        }.sortedWith(compareBy({ it.domain }, { it.sortOrder }))
    }

    private fun parseReferences(csv: String, milestones: List<Milestone>): List<MilestoneReference> {
        // The app works without any reference values, but CsvTable wants at least one row.
        if (csv.trim() == REFERENCE_COLUMNS.joinToString(",")) return emptyList()
        val keys = milestones.mapTo(mutableSetOf()) { it.key }
        val sexes = mutableMapOf<Pair<String, String>, MutableSet<MilestoneSex>>()
        return CsvTable.parse(REFERENCE, csv, REFERENCE_COLUMNS).rows.map { row ->
            val reference = parseReference(row)
            val key = reference.milestoneKey
            val source = reference.sourceId
            if (key !in keys) row.fail("unknown milestone $key")
            if (!SOURCE.matches(source)) row.fail("not a source ID: $source")
            val known = sexes.getOrPut(key to source) { mutableSetOf() }
            if (!known.add(reference.sex)) row.fail("$key already has values of $source for ${reference.sex}")
            if (MilestoneSex.ALL in known && known.size > 1) {
                row.fail("$key has values of $source for ALL and for one sex")
            }
            reference
        }
    }

    private fun parseReference(row: CsvRow): MilestoneReference {
        val key = row.text("key")
        val source = row.text("source")
        val sex = row.enumOf<MilestoneSex>("sex")
        val percentiles = PERCENTILES
            .mapNotNull { percentile -> row.monthsOrNull("p$percentile")?.let { percentile to it } }
            .toMap()
        val mostByMonths = row.monthsOrNull("most_by_months")
        val mostByShare = row.decimalOrNull("most_by_share")
        val type = row.enumOf<ReferenceType>("type")
        if (type != ReferenceType.MOST_BY && (mostByMonths != null || mostByShare != null)) {
            row.fail("$type has no most_by values")
        }
        return when (type) {
            ReferenceType.WINDOW -> {
                if (percentiles.keys.none { it < 50 } || percentiles.keys.none { it > 50 }) {
                    row.fail("a WINDOW needs a percentile below and one above the median")
                }
                if (percentiles.values.zipWithNext().any { (lower, higher) -> lower >= higher }) {
                    row.fail("the percentiles are not increasing: ${percentiles.values}")
                }
                MilestoneReference.Window(key, source, sex, percentiles)
            }
            ReferenceType.MOST_BY -> {
                if (percentiles.isNotEmpty()) row.fail("MOST_BY has no percentiles")
                if (mostByMonths == null || mostByShare == null) {
                    row.fail("MOST_BY needs most_by_months and most_by_share")
                }
                if (mostByShare <= 0.5 || mostByShare > 1.0) {
                    row.fail("most_by_share must be above 0.5 and at most 1: $mostByShare")
                }
                MilestoneReference.MostBy(key, source, sex, mostByMonths, mostByShare)
            }
            ReferenceType.MEDIAN_ONLY -> {
                if (percentiles.keys != setOf(50)) row.fail("MEDIAN_ONLY needs p50 and no other percentile")
                MilestoneReference.MedianOnly(key, source, sex, percentiles.getValue(50))
            }
        }
    }

    private fun CsvRow.decimalOrNull(column: String): Double? {
        val text = textOrNull(column) ?: return null
        if (!NUMBER.matches(text)) fail("$column is not a number: $text")
        return text.toDouble()
    }

    private fun CsvRow.monthsOrNull(column: String): Double? {
        val months = decimalOrNull(column) ?: return null
        if (months > MAX_MONTHS) fail("$column is not an age in months: $months")
        return months
    }

    private inline fun <reified T : Enum<T>> CsvRow.enumOf(column: String): T {
        val value = text(column)
        return enumValues<T>().firstOrNull { it.name == value } ?: fail("unknown $column: $value")
    }
}
