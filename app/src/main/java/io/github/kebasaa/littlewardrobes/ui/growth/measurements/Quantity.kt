package io.github.kebasaa.littlewardrobes.ui.growth.measurements

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementDetails
import io.github.kebasaa.littlewardrobes.ui.growth.formatNumber

/** What can be measured (GRO-02), in the order it is shown. Centimetres and kilograms. */
enum class Quantity(
    @param:StringRes val label: Int,
    /** The unit alone, for the fields. */
    @param:StringRes val unit: Int,
    /** A value with its unit. */
    @param:StringRes val withUnit: Int,
) {
    HEIGHT(R.string.growth_height, R.string.growth_unit_cm, R.string.growth_value_cm),
    WEIGHT(R.string.growth_weight, R.string.growth_unit_kg, R.string.growth_value_kg),
    HEAD(R.string.growth_head, R.string.growth_unit_cm, R.string.growth_value_cm),
    ;

    fun of(details: MeasurementDetails): Double? = when (this) {
        HEIGHT -> details.heightCm
        WEIGHT -> details.weightKg
        HEAD -> details.headCm
    }
}

/** "68.5 cm" */
@Composable
internal fun valueText(quantity: Quantity, value: Double): String =
    stringResource(quantity.withUnit, formatNumber(value))
