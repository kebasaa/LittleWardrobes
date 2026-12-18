package io.github.kebasaa.littlewardrobes.reference.sizes

import android.content.res.AssetManager

/**
 * One clothing size (work_plan.md B7): an EU/Swiss length-based size and its approximate age-based
 * equivalent. The database stores only the [key].
 */
data class SizeSlot(
    val key: String,
    val euSize: Int,
    /** Body heights the size is for, in whole cm. */
    val heightFromCm: Int,
    val heightToCm: Int,
    /** The age-based size in English, e.g. "3–6 months". */
    val ageLabel: String,
    /** Ages behind [ageLabel]: from (included) to (not included). */
    val ageFromMonths: Int,
    val ageToMonths: Int,
)

/** All clothing sizes, smallest first, from `assets/reference/sizes/slots.csv`. */
class SizeSlots private constructor(val all: List<SizeSlot>) {
    private val indexByKey: Map<String, Int> =
        all.withIndex().associate { (index, slot) -> slot.key to index }

    operator fun get(key: String): SizeSlot? = indexByKey[key]?.let { all[it] }

    operator fun contains(key: String): Boolean = key in indexByKey

    /** The position of [key] in [all], to compare sizes. */
    fun indexOf(key: String): Int =
        requireNotNull(indexByKey[key]) { "Unknown size slot: $key" }

    /** The next larger size, null after the largest. */
    fun next(key: String): SizeSlot? = all.getOrNull(indexOf(key) + 1)

    /** The next smaller size, null before the smallest. */
    fun previous(key: String): SizeSlot? = all.getOrNull(indexOf(key) - 1)

    /**
     * The size for a body height: the smallest that reaches it, so 56.5 cm gives size 62. Null for
     * a child taller than the largest size.
     */
    fun forHeight(heightCm: Double): SizeSlot? = all.firstOrNull { heightCm <= it.heightToCm }

    /**
     * The size whose age label covers an age in completed months. At 0 months that is `eu56`
     * ("Newborn"), since `eu50` has no months of its own. Null beyond the oldest label.
     */
    fun forAge(ageMonths: Int): SizeSlot? =
        all.firstOrNull { ageMonths >= it.ageFromMonths && ageMonths < it.ageToMonths }

    companion object {
        private const val FILE = "sizes/slots.csv"

        private val COLUMNS = listOf(
            "key", "eu_size", "height_from_cm", "height_to_cm",
            "age_label", "age_from_months", "age_to_months",
        )

        /** Reads a file, so call it off the main thread. */
        fun load(assets: AssetManager): SizeSlots =
            parse(assets.open("reference/$FILE").bufferedReader().use { it.readText() })

        /** Throws [IllegalArgumentException] if the table has gaps, overlaps or wrong values. */
        fun parse(csv: String): SizeSlots {
            var previous: SizeSlot? = null
            val slots = CsvTable.parse(FILE, csv, COLUMNS).rows.map { row ->
                val slot = SizeSlot(
                    key = row.text("key"),
                    euSize = row.int("eu_size"),
                    heightFromCm = row.int("height_from_cm"),
                    heightToCm = row.int("height_to_cm"),
                    ageLabel = row.text("age_label"),
                    ageFromMonths = row.int("age_from_months"),
                    ageToMonths = row.int("age_to_months"),
                )
                check(row, slot, previous)
                previous = slot
                slot
            }
            return SizeSlots(slots)
        }

        private fun check(row: CsvRow, slot: SizeSlot, previous: SizeSlot?) {
            if (slot.key != "eu${slot.euSize}") row.fail("key ${slot.key} does not match size ${slot.euSize}")
            if (slot.heightToCm != slot.euSize) row.fail("size ${slot.euSize} must go up to ${slot.euSize} cm")
            if (slot.heightFromCm >= slot.heightToCm) row.fail("the heights are not increasing")
            if (previous == null) {
                // Only the smallest size may have no months of its own.
                if (slot.ageFromMonths > slot.ageToMonths) row.fail("the ages are not increasing")
                return
            }
            if (slot.heightFromCm != previous.heightToCm + 1) {
                row.fail("the heights do not follow on from ${previous.key}")
            }
            if (slot.ageFromMonths != previous.ageToMonths) {
                row.fail("the ages do not follow on from ${previous.key}")
            }
            if (slot.ageFromMonths >= slot.ageToMonths) row.fail("the ages are not increasing")
        }
    }
}
