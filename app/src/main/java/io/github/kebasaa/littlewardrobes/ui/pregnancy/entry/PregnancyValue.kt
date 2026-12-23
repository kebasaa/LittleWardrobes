package io.github.kebasaa.littlewardrobes.ui.pregnancy.entry

import android.content.res.Resources
import androidx.annotation.StringRes
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.repo.BabyValues
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntryDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.ui.growth.formatNumber
import io.github.kebasaa.littlewardrobes.ui.growth.parseNumber
import io.github.kebasaa.littlewardrobes.ui.pregnancy.babyLabel

/**
 * The numbers of an entry (PREG-05).
 *
 * @param max only catches typing errors, such as grams for kilograms. It is far above every possible
 *   value and says nothing about one (PREG-12).
 */
internal enum class PregnancyValue(
    @param:StringRes val label: Int,
    @param:StringRes val unit: Int,
    val isWhole: Boolean,
    private val max: Int,
) {
    MOTHER_WEIGHT(R.string.pregnancy_weight, R.string.pregnancy_unit_kg, isWhole = false, max = 500),
    SYSTOLIC(R.string.pregnancy_systolic, R.string.pregnancy_unit_mmhg, isWhole = true, max = 400),
    DIASTOLIC(R.string.pregnancy_diastolic, R.string.pregnancy_unit_mmhg, isWhole = true, max = 400),
    FUNDAL_HEIGHT(R.string.pregnancy_fundal_height, R.string.pregnancy_unit_cm, isWhole = false, max = 100),

    HEART_RATE(R.string.pregnancy_heart_rate, R.string.pregnancy_unit_bpm, isWhole = true, max = 500),
    ESTIMATED_WEIGHT(R.string.pregnancy_estimated_weight, R.string.pregnancy_unit_g, isWhole = true, max = 9_999),
    CROWN_RUMP(R.string.pregnancy_crown_rump, R.string.pregnancy_unit_mm, isWhole = false, max = 999),
    BIPARIETAL(R.string.pregnancy_biparietal, R.string.pregnancy_unit_mm, isWhole = false, max = 999),
    HEAD(R.string.pregnancy_head, R.string.pregnancy_unit_mm, isWhole = false, max = 999),
    ABDOMINAL(R.string.pregnancy_abdominal, R.string.pregnancy_unit_mm, isWhole = false, max = 999),
    FEMUR(R.string.pregnancy_femur, R.string.pregnancy_unit_mm, isWhole = false, max = 999),
    ;

    /** The number in [text]; null if it is none, or not a possible one. */
    fun read(text: String): Double? =
        parseNumber(text)?.takeIf { it > 0.0 && it <= max.toDouble() && (!isWhole || it % 1.0 == 0.0) }

    companion object {
        val OF_MOTHER = listOf(MOTHER_WEIGHT, SYSTOLIC, DIASTOLIC, FUNDAL_HEIGHT)
        val OF_BABY = listOf(HEART_RATE, ESTIMATED_WEIGHT, CROWN_RUMP, BIPARIETAL, HEAD, ABDOMINAL, FEMUR)
    }
}

/** The mother's value; null if it was not entered, or is one of a baby. */
internal fun PregnancyEntryDetails.numberOf(value: PregnancyValue): Double? = when (value) {
    PregnancyValue.MOTHER_WEIGHT -> motherWeightKg
    PregnancyValue.SYSTOLIC -> bloodPressureSystolic?.toDouble()
    PregnancyValue.DIASTOLIC -> bloodPressureDiastolic?.toDouble()
    PregnancyValue.FUNDAL_HEIGHT -> fundalHeightCm
    else -> null
}

/** The baby's value; null if it was not entered, or is one of the mother. */
internal fun BabyValues.numberOf(value: PregnancyValue): Double? = when (value) {
    PregnancyValue.HEART_RATE -> heartRateBpm?.toDouble()
    PregnancyValue.ESTIMATED_WEIGHT -> estimatedWeightG?.toDouble()
    PregnancyValue.CROWN_RUMP -> crownRumpMm
    PregnancyValue.BIPARIETAL -> biparietalMm
    PregnancyValue.HEAD -> headCircumferenceMm
    PregnancyValue.ABDOMINAL -> abdominalCircumferenceMm
    PregnancyValue.FEMUR -> femurLengthMm
    else -> null
}

@get:StringRes
internal val PregnancyEntryKind.label: Int
    get() = when (this) {
        PregnancyEntryKind.CHECKUP -> R.string.pregnancy_kind_checkup
        PregnancyEntryKind.ULTRASOUND -> R.string.pregnancy_kind_ultrasound
        PregnancyEntryKind.TEST -> R.string.pregnancy_kind_test
        PregnancyEntryKind.OTHER -> R.string.pregnancy_kind_other
    }

private const val SEPARATOR = " · "

/**
 * The values of an entry in words, one line for the mother and one for each baby: "Mother: Weight
 * 64.2 kg · Blood pressure 120/80 mmHg". Only what was entered, as it was entered (PREG-12).
 */
internal fun valueLines(
    resources: Resources,
    details: PregnancyEntryDetails,
    profile: PregnancyProfile,
): List<String> {
    val ofMother = listOfNotNull(
        details.motherWeightKg
            ?.let { valueText(resources, PregnancyValue.MOTHER_WEIGHT, formatNumber(it)) },
        bloodPressureText(resources, details),
        details.fundalHeightCm
            ?.let { valueText(resources, PregnancyValue.FUNDAL_HEIGHT, formatNumber(it)) },
    )
    val lines = mutableListOf<String>()
    if (ofMother.isNotEmpty()) {
        lines += lineOf(resources, resources.getString(R.string.pregnancy_mother), ofMother)
    }
    for ((index, baby) in details.babies.toSortedMap()) {
        val ofBaby = PregnancyValue.OF_BABY.mapNotNull { value ->
            baby.numberOf(value)?.let { valueText(resources, value, formatNumber(it)) }
        } + listOfNotNull(
            baby.position?.let {
                resources.getString(R.string.pregnancy_values_of, resources.getString(R.string.pregnancy_position), it)
            },
        )
        if (ofBaby.isNotEmpty()) lines += lineOf(resources, babyLabel(resources, profile, index), ofBaby)
    }
    return lines
}

private fun lineOf(resources: Resources, owner: String, values: List<String>): String =
    resources.getString(R.string.pregnancy_values_of, owner, values.joinToString(SEPARATOR))

private fun valueText(
    resources: Resources,
    value: PregnancyValue,
    number: String,
    @StringRes label: Int = value.label,
): String =
    resources.getString(R.string.pregnancy_value, resources.getString(label), number, resources.getString(value.unit))

/** "Blood pressure 120/80 mmHg", also with only one of the two. */
private fun bloodPressureText(resources: Resources, details: PregnancyEntryDetails): String? {
    val systolic = details.bloodPressureSystolic?.let { formatNumber(it.toDouble()) }
    val diastolic = details.bloodPressureDiastolic?.let { formatNumber(it.toDouble()) }
    if (systolic == null && diastolic == null) return null
    val missing = resources.getString(R.string.pregnancy_not_entered)
    val pair = resources.getString(
        R.string.pregnancy_blood_pressure_pair,
        systolic ?: missing,
        diastolic ?: missing,
    )
    return valueText(resources, PregnancyValue.SYSTOLIC, pair, R.string.pregnancy_blood_pressure)
}
