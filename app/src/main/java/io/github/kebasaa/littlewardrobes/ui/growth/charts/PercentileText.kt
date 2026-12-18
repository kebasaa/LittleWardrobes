package io.github.kebasaa.littlewardrobes.ui.growth.charts

import android.content.res.Resources
import androidx.annotation.StringRes
import io.github.kebasaa.littlewardrobes.R
import kotlin.math.roundToInt

/**
 * "around the 60th percentile". Beyond the 1st and the 99th it gives no number: the WHO's curves
 * are not made for more than that. Words only, never a judgement.
 *
 * @param percentile from 0 to 100.
 */
internal fun percentileText(resources: Resources, percentile: Double): String = when {
    percentile < 1 -> resources.getString(R.string.growth_percentile_below_1)
    percentile > 99 -> resources.getString(R.string.growth_percentile_above_99)
    else -> percentile.roundToInt().let { resources.getString(ordinalText(it), it) }
}

/**
 * The percentiles of one value, compared with one or with both sexes (boys first, as
 * `growthSexes` orders them); null if there are none.
 */
internal fun percentilesText(resources: Resources, percentiles: List<Double>): String? =
    when (percentiles.size) {
        0 -> null
        1 -> percentileText(resources, percentiles.single())
        else -> resources.getString(
            R.string.growth_percentile_both,
            percentileText(resources, percentiles[0]),
            percentileText(resources, percentiles[1]),
        )
    }

/** The ending of an English ordinal: 1st, 2nd, 3rd, 4th, but 11th, 12th, 13th. */
@StringRes
private fun ordinalText(number: Int): Int = when {
    number % 100 in 11..13 -> R.string.growth_percentile_th
    number % 10 == 1 -> R.string.growth_percentile_st
    number % 10 == 2 -> R.string.growth_percentile_nd
    number % 10 == 3 -> R.string.growth_percentile_rd
    else -> R.string.growth_percentile_th
}
