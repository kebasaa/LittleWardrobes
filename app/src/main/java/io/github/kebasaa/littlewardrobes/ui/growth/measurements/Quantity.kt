package io.github.kebasaa.littlewardrobes.ui.growth.measurements

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementDetails
import io.github.kebasaa.littlewardrobes.ui.growth.formatNumber

/**
 * What can be measured (GRO-02), in the order it is shown. Centimetres and kilograms. The foot length is for the
 * shoe size (INV-14) and has no growth curve.
 */
enum class Quantity(
    @param:StringRes val label: Int,
    /** The unit alone, for the fields. */
    @param:StringRes val unit: Int,
    /** A value with its unit. */
    @param:StringRes val withUnit: Int,
    /**
     * The value with a short name, beside the others, where the unit does not tell it apart ("Head 43 cm"); null
     * where it does.
     */
    @param:StringRes val short: Int?,
) {
    HEIGHT(R.string.growth_height, R.string.growth_unit_cm, R.string.growth_value_cm, null),
    WEIGHT(R.string.growth_weight, R.string.growth_unit_kg, R.string.growth_value_kg, null),
    HEAD(R.string.growth_head, R.string.growth_unit_cm, R.string.growth_value_cm, R.string.growth_head_short),
    FOOT(R.string.shoes_foot_length, R.string.growth_unit_cm, R.string.growth_value_cm, R.string.shoes_foot_short),
    ;

    fun of(details: MeasurementDetails): Double? = when (this) {
        HEIGHT -> details.heightCm
        WEIGHT -> details.weightKg
        HEAD -> details.headCm
        FOOT -> details.footCm
    }
}

/** "68.5 cm" */
@Composable
internal fun valueText(quantity: Quantity, value: Double): String =
    stringResource(quantity.withUnit, formatNumber(value))

/** "68.5 cm", or "Head 43 cm" beside other values where the unit alone does not tell what it is. */
@Composable
internal fun shortValueText(quantity: Quantity, value: Double): String {
    val text = valueText(quantity, value)
    return quantity.short?.let { stringResource(it, text) } ?: text
}
