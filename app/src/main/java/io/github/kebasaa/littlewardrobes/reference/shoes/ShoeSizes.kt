package io.github.kebasaa.littlewardrobes.reference.shoes

import android.content.res.AssetManager
import android.content.res.Resources
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.reference.sizes.CsvRow
import io.github.kebasaa.littlewardrobes.reference.sizes.CsvTable
import io.github.kebasaa.littlewardrobes.reference.sizes.InventorySize
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeScale
import kotlin.math.roundToInt

/**
 * A children's shoe size (INV-13): the EU size, the label, with its UK and US equivalents beside it. The database
 * stores only the [key], e.g. `shoe_eu24`. Sources: `assets/reference/shoes/SOURCES.md`.
 */
data class ShoeSize(
    override val key: String,
    val euSize: Int,
    /** As the UK writes it: children's sizes up to 13.5, then adult sizes from 1. */
    val uk: String,
    /** As the US writes it: children's sizes with C, then youth sizes with Y. */
    val us: String,
    /** The inner length of a shoe of this size in mm: its last length, 2/3 cm per size (Paris point). */
    val lengthMm: Int,
) : InventorySize

/** All children's shoe sizes, EU 16 to 40, from `assets/reference/shoes/sizes.csv`. */
class ShoeSizes private constructor(override val all: List<ShoeSize>) : SizeScale {
    private val indexByKey: Map<String, Int> =
        all.withIndex().associate { (index, size) -> size.key to index }

    override operator fun get(key: String): ShoeSize? = indexByKey[key]?.let { all[it] }

    override operator fun contains(key: String): Boolean = key in indexByKey

    override fun indexOf(key: String): Int =
        requireNotNull(indexByKey[key]) { "Unknown shoe size: $key" }

    /**
     * The shoe size for a foot (INV-14): the smallest whose inner length is at least the foot plus
     * [GROWTH_ALLOWANCE_MM]. Null for a foot too long for the largest size.
     */
    fun forFootLength(footCm: Double): ShoeSize? {
        val needed = footCm * 10 + GROWTH_ALLOWANCE_MM
        return all.firstOrNull { it.lengthMm + ROUNDING >= needed }
    }

    companion object {
        /**
         * How much longer than the foot a child's shoe is inside, at least: 12 mm (SOURCES.md, after Kinz and the
         * WMS system).
         */
        const val GROWTH_ALLOWANCE_MM = 12

        /** So that 9.5 cm, read as 94.99999 mm, still counts as 95. */
        private const val ROUNDING = 1e-6

        private const val KEY_PREFIX = "shoe_eu"

        private const val FILE = "shoes/sizes.csv"

        private val COLUMNS = listOf("key", "eu_size", "uk", "us", "length_mm")

        /** No sizes at all, for tests of what does not need them. */
        val NONE: ShoeSizes = ShoeSizes(emptyList())

        /** Whether [key] is that of a shoe size, known here or not. A clothing size never is. */
        fun isShoeSize(key: String): Boolean = key.startsWith(KEY_PREFIX)

        /** Reads a file, so call it off the main thread. */
        fun load(assets: AssetManager): ShoeSizes =
            parse(assets.open("reference/$FILE").bufferedReader().use { it.readText() })

        /** Throws [IllegalArgumentException] if the table has gaps or wrong values. */
        fun parse(csv: String): ShoeSizes {
            var previous: ShoeSize? = null
            val sizes = CsvTable.parse(FILE, csv, COLUMNS).rows.map { row ->
                val size = ShoeSize(
                    key = row.text("key"),
                    euSize = row.int("eu_size"),
                    uk = row.text("uk"),
                    us = row.text("us"),
                    lengthMm = row.int("length_mm"),
                )
                check(row, size, previous)
                previous = size
                size
            }
            return ShoeSizes(sizes)
        }

        private fun check(row: CsvRow, size: ShoeSize, previous: ShoeSize?) {
            if (size.key != "$KEY_PREFIX${size.euSize}") row.fail("key ${size.key} does not match size ${size.euSize}")
            if (size.lengthMm != (size.euSize * 20.0 / 3).roundToInt()) {
                row.fail("size ${size.euSize} must have a length of 2/3 cm per size")
            }
            if (size.uk.toDoubleOrNull() == null) row.fail("not a UK size: ${size.uk}")
            val us = size.us.dropLast(1)
            if (us.toDoubleOrNull() == null || size.us.last() !in "CY") row.fail("not a US size: ${size.us}")
            if (previous != null && size.euSize != previous.euSize + 1) {
                row.fail("size ${size.euSize} does not follow on from ${previous.euSize}")
            }
        }
    }
}

/** "EU 24 · UK 7 · US 7.5C", in the language of [resources]. */
fun ShoeSize.label(resources: Resources): String = resources.getString(R.string.shoes_size_label, euSize, uk, us)
