package io.github.kebasaa.littlewardrobes.reference.fetal

import android.content.res.AssetManager
import io.github.kebasaa.littlewardrobes.domain.pregnancy.FetalGrowthReference
import io.github.kebasaa.littlewardrobes.domain.pregnancy.FetalMeasure
import io.github.kebasaa.littlewardrobes.reference.sizes.CsvRow
import io.github.kebasaa.littlewardrobes.reference.sizes.CsvTable

/**
 * Reads the WHO's fetal growth charts from `assets/reference/fetal` (work_plan.md B11; source and licence in the
 * `SOURCES.md` there).
 */
object FetalGrowthLoader {
    private const val FILE = "fetal/who_fetal_growth.csv"
    private val VALUE_COLUMNS =
        FetalGrowthReference.PERCENTILES.associateWith { "P" + it.toString().removeSuffix(".0") }

    /** Reads a file, so call it off the main thread. */
    fun load(assets: AssetManager): FetalGrowthReference =
        parse(assets.open("reference/$FILE").bufferedReader().use { it.readText() })

    /**
     * Throws [IllegalArgumentException] if a week is missing, or if a value is smaller than that of the week or the
     * percentile before.
     */
    internal fun parse(csv: String): FetalGrowthReference {
        val rows = CsvTable.parse(FILE, csv, listOf("measure", "week") + VALUE_COLUMNS.values).rows
        val byMeasure = rows.groupBy { row -> measureOf(row) }
        return FetalGrowthReference(
            FetalMeasure.entries.associateWith { measure -> curves(measure, byMeasure[measure].orEmpty()) },
        )
    }

    private fun measureOf(row: CsvRow): FetalMeasure {
        val name = row.text("measure")
        return FetalMeasure.entries.find { it.name.lowercase() == name } ?: row.fail("Unknown measure: $name")
    }

    private fun curves(measure: FetalMeasure, rows: List<CsvRow>): Map<Double, List<Double>> {
        val weeks = rows.map { it.int("week") }
        require(weeks == FetalGrowthReference.WEEKS.toList()) { "$FILE: the weeks of $measure are $weeks" }
        val values = rows.map { row -> VALUE_COLUMNS.values.map { row.int(it) } }
        rows.forEachIndexed { index, row ->
            val own = values[index]
            if (own != own.sorted()) row.fail("The percentiles are not in order: $own")
            val before = values.getOrNull(index - 1) ?: return@forEachIndexed
            if (own.zip(before).any { (now, earlier) -> now < earlier }) row.fail("Smaller than the week before: $own")
        }
        return VALUE_COLUMNS.keys.withIndex().associate { (index, percentile) ->
            percentile to values.map { it[index].toDouble() }
        }
    }
}
