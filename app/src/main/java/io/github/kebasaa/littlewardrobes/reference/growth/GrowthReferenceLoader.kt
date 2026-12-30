package io.github.kebasaa.littlewardrobes.reference.growth

import android.content.res.AssetManager
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthIndicator
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthReference
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthTable
import io.github.kebasaa.littlewardrobes.domain.growth.HeightTable
import io.github.kebasaa.littlewardrobes.domain.growth.Lms
import io.github.kebasaa.littlewardrobes.domain.growth.WeightForHeight
import io.github.kebasaa.littlewardrobes.reference.sizes.CsvRow
import io.github.kebasaa.littlewardrobes.reference.sizes.CsvTable
import kotlin.math.abs

/**
 * Reads the WHO growth tables of `assets/reference/growth` (work_plan.md B5; sources and licence in
 * the `SOURCES.md` there).
 */
object GrowthReferenceLoader {
    /** Reads twelve files, so call it off the main thread. */
    fun load(assets: AssetManager): GrowthReference = load { file ->
        assets.open("reference/$file").bufferedReader().use { it.readText() }
    }

    /**
     * Throws [IllegalArgumentException] if a table has gaps or impossible values. [read] returns
     * the text of a file, named from `assets/reference` on.
     */
    internal fun load(read: (file: String) -> String): GrowthReference = GrowthReference(
        tables = GrowthIndicator.entries.associateWith { indicator ->
            GrowthSex.entries.associateWith { sex ->
                val name = "${fileName(indicator)}_${fileName(sex)}"
                val standards = "growth/who_${name}_0_5y.csv"
                val reference = "growth/who2007_$name.csv"
                GrowthTable(
                    byDay = parse(standards, read(standards), "age_days", firstAge = 0),
                    byMonth = parse(
                        reference,
                        read(reference),
                        "age_months",
                        firstAge = GrowthReference.FIRST_MONTH_OF_REFERENCE,
                    ),
                )
            }
        },
        weightForHeight = WeightForHeight(
            HeightTable.entries.associateWith { table ->
                GrowthSex.entries.associateWith { sex ->
                    val (measured, ages) = when (table) {
                        HeightTable.LENGTH -> "length" to "0_2y"
                        HeightTable.HEIGHT -> "height" to "2_5y"
                    }
                    val file = "growth/who_weight_for_${measured}_${fileName(sex)}_$ages.csv"
                    parse(file, read(file), "${measured}_cm", table)
                }
            },
        ),
    )

    private fun fileName(indicator: GrowthIndicator): String = when (indicator) {
        GrowthIndicator.HEIGHT_FOR_AGE -> "height_for_age"
        GrowthIndicator.WEIGHT_FOR_AGE -> "weight_for_age"
    }

    private fun fileName(sex: GrowthSex): String = when (sex) {
        GrowthSex.BOY -> "boys"
        GrowthSex.GIRL -> "girls"
    }

    /** The ages must follow on from [firstAge] one by one, so that an age is a position in the list. */
    private fun parse(file: String, csv: String, ageColumn: String, firstAge: Int): List<Lms> =
        CsvTable.parse(file, csv, listOf(ageColumn, "L", "M", "S")).rows.mapIndexed { index, row ->
            val age = row.int(ageColumn)
            if (age != firstAge + index) row.fail("$ageColumn is $age, expected ${firstAge + index}")
            row.lms()
        }

    /** The heights must be those of the [table], one every millimetre. */
    private fun parse(file: String, csv: String, heightColumn: String, table: HeightTable): List<Lms> =
        CsvTable.parse(file, csv, listOf(heightColumn, "L", "M", "S")).rows.mapIndexed { index, row ->
            val expected = table.heightAt(index)
            if (abs(row.number(heightColumn) - expected) > 0.001) {
                row.fail("$heightColumn is ${row.text(heightColumn)}, expected $expected")
            }
            row.lms()
        }

    private fun CsvRow.lms(): Lms {
        val lms = Lms(l = number("L"), m = number("M"), s = number("S"))
        if (lms.m <= 0) fail("M is not above 0: ${lms.m}")
        if (lms.s <= 0) fail("S is not above 0: ${lms.s}")
        // The values at 3 SD below and above the median must exist (see Lms).
        if (lms.valueAt(-3.0, restricted = true) == null || lms.valueAt(3.0, restricted = true) == null) {
            fail("L and S do not go together: ${lms.l}, ${lms.s}")
        }
        return lms
    }

    private fun CsvRow.number(column: String): Double =
        text(column).toDoubleOrNull()?.takeIf { it.isFinite() } ?: fail("$column is not a number: ${text(column)}")
}
