package io.github.kebasaa.littlewardrobes.domain.pregnancy

/** What the WHO's fetal growth charts describe. */
enum class FetalMeasure {
    /** In grams; the others in mm. */
    WEIGHT,
    BIPARIETAL,
    HEAD,
    ABDOMEN,
    FEMUR,
}

/**
 * The WHO's fetal growth charts (work_plan.md B11), as lines to draw behind the values of the check-ups. There is
 * no calculation of a percentile on purpose: the app assesses no value of a pregnancy (PREG-12).
 */
class FetalGrowthReference(private val curves: Map<FetalMeasure, Map<Double, List<Double>>>) {

    /** The line of one of the [PERCENTILES]: a value for each of the [WEEKS]. */
    fun curve(measure: FetalMeasure, percentile: Double): List<Double> =
        curves.getValue(measure).getValue(percentile)

    companion object {
        /** The completed weeks for which there are curves. */
        val WEEKS: IntRange = 14..40

        /** All that the tables have. */
        val PERCENTILES = listOf(2.5, 5.0, 10.0, 25.0, 50.0, 75.0, 90.0, 95.0, 97.5)

        /** Those that are drawn, from the lowest to the highest. */
        val CHART_PERCENTILES = listOf(2.5, 10.0, 50.0, 90.0, 97.5)
    }
}
