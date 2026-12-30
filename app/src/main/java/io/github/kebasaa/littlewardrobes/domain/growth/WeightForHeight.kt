package io.github.kebasaa.littlewardrobes.domain.growth

import kotlin.math.ceil
import kotlin.math.floor

/**
 * The two tables of the WHO's weight by height, from [firstCm] to [lastCm]. They differ in how the children were
 * measured: standing gives about 0.7 cm less than lying down, so the same number of centimetres is not the same child.
 */
enum class HeightTable(val firstCm: Int, val lastCm: Int) {
    /** Weight-for-length: measured lying down, below 2 years. */
    LENGTH(firstCm = 45, lastCm = 110),

    /** Weight-for-height: measured standing, from 2 years until the 5th birthday. */
    HEIGHT(firstCm = 65, lastCm = 120),
    ;

    /** How many values the table has: one every millimetre. */
    internal val size: Int get() = (lastCm - firstCm) * ROWS_PER_CM + 1

    /** The height in cm of a row of the table, the first being 0. */
    internal fun heightAt(row: Int): Double = firstCm + row / ROWS_PER_CM.toDouble()

    companion object {
        internal const val ROWS_PER_CM = 10

        /**
         * The table for an age in days, as in the WHO's own calculation: the app does not ask how a child was measured,
         * so below 2 years it was lying down and from then on standing, like in the curves of height for age. Null
         * from the 5th birthday on, where the WHO has no weight for height.
         */
        fun forAge(ageDays: Int): HeightTable? = when {
            ageDays < 0 -> null
            ageDays <= GrowthReference.LAST_DAY_OF_LENGTH -> LENGTH
            ageDays <= GrowthReference.LAST_DAY_OF_STANDARDS -> HEIGHT
            else -> null
        }
    }
}

/** One point of a curve: the weight at a height. */
data class HeightPoint(val heightCm: Double, val weightKg: Double)

/**
 * The WHO's curves of weight for length and height (GRO-05), a part of the Child Growth Standards. The age only chooses
 * the table ([HeightTable.forAge]). Heights between two rows are interpolated as the WHO does it; outside a table
 * there is no result, never a guess. As for [GrowthReference], everything is an estimate, not a judgement.
 *
 * @param tables one entry per millimetre, for both tables and both sexes.
 */
class WeightForHeight(private val tables: Map<HeightTable, Map<GrowthSex, List<Lms>>>) {
    init {
        HeightTable.entries.forEach { table ->
            GrowthSex.entries.forEach { sex ->
                val rows = requireNotNull(tables[table]?.get(sex)) { "No table for $table, $sex" }
                require(rows.size == table.size) { "${rows.size} heights for $table, $sex, expected ${table.size}" }
            }
        }
    }

    /** The WHO's values at a height; null outside the [table]. */
    fun lmsAt(table: HeightTable, sex: GrowthSex, heightCm: Double): Lms? {
        if (heightCm.isNaN() || heightCm < table.firstCm || heightCm > table.lastCm) return null
        val rows = rows(table, sex)
        val position = (heightCm - table.firstCm) * HeightTable.ROWS_PER_CM
        // 85.3 cm is a row of the table, whatever the last digits of the calculation are.
        val row = floor(position + TINY).toInt()
        val part = position - row
        return if (part < TINY) rows[row] else rows[row].towards(rows[row + 1], part)
    }

    /** The percentile of a weight, from 0 to 100; null outside the [table], or if the weight is not above 0. */
    fun percentile(table: HeightTable, sex: GrowthSex, heightCm: Double, weightKg: Double): Double? =
        lmsAt(table, sex, heightCm)?.zScore(weightKg, restricted = true)
            ?.let { GrowthReference.percentileOfZScore(it) }

    /** The weight at a [percentile] above 0 and below 100, the inverse of [percentile]. */
    fun weightAtPercentile(table: HeightTable, sex: GrowthSex, heightCm: Double, percentile: Double): Double? =
        lmsAt(table, sex, heightCm)?.valueAt(GrowthReference.zScoreOfPercentile(percentile), restricted = true)

    /**
     * The curve of a [percentile] above 0 and below 100, for a chart: from the first row at or above [fromCm] every
     * [stepRows], and always the last row at or below [toCm]. Nothing outside the [table].
     */
    fun curve(
        table: HeightTable,
        sex: GrowthSex,
        percentile: Double,
        fromCm: Double = table.firstCm.toDouble(),
        toCm: Double = table.lastCm.toDouble(),
        stepRows: Int = 1,
    ): List<HeightPoint> {
        require(stepRows > 0) { "Not a step: $stepRows" }
        val zScore = GrowthReference.zScoreOfPercentile(percentile)
        val rows = rows(table, sex)
        fun position(heightCm: Double) = (heightCm - table.firstCm) * HeightTable.ROWS_PER_CM
        val first = ceil(position(fromCm) - TINY).toInt().coerceAtLeast(0)
        val last = floor(position(toCm) + TINY).toInt().coerceAtMost(rows.lastIndex)
        if (first > last) return emptyList()
        return ((first until last step stepRows) + last).mapNotNull { row ->
            rows[row].valueAt(zScore, restricted = true)?.let { HeightPoint(table.heightAt(row), it) }
        }
    }

    private fun rows(table: HeightTable, sex: GrowthSex): List<Lms> = tables.getValue(table).getValue(sex)

    private companion object {
        /** In rows of a table. */
        const val TINY = 1e-6
    }
}
