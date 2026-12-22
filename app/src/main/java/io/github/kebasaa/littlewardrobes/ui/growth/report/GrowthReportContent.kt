package io.github.kebasaa.littlewardrobes.ui.growth.report

import android.content.res.Resources
import androidx.annotation.StringRes
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.details
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthIndicator
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthReference
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex
import io.github.kebasaa.littlewardrobes.domain.growth.growthSexes
import io.github.kebasaa.littlewardrobes.domain.pregnancy.WeekCount
import io.github.kebasaa.littlewardrobes.ui.children.childLabel
import io.github.kebasaa.littlewardrobes.ui.growth.GrowthState
import io.github.kebasaa.littlewardrobes.ui.growth.ageAt
import io.github.kebasaa.littlewardrobes.ui.growth.charts.AgeRange
import io.github.kebasaa.littlewardrobes.ui.growth.charts.ChartRequest
import io.github.kebasaa.littlewardrobes.ui.growth.charts.GrowthChart
import io.github.kebasaa.littlewardrobes.ui.growth.charts.growthDots
import io.github.kebasaa.littlewardrobes.ui.growth.charts.percentilesText
import io.github.kebasaa.littlewardrobes.ui.growth.charts.quantity
import io.github.kebasaa.littlewardrobes.ui.growth.correctedAgeText
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.growth.formatNumber
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.Quantity
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.birthDetails
import io.github.kebasaa.littlewardrobes.ui.pregnancy.gestationalAgeText
import java.time.LocalDate
import kotlin.math.roundToInt

// What the growth report says (WP-11.6), from what the Growth tab shows: the same values, ages and percentiles as
// its charts (growthDots with the child's AgeBasis), in the user's language.

/**
 * One chart per measure that has values, each over the ages that reach the child's latest one: the range the
 * Growth tab opens on.
 */
internal fun reportRequests(state: GrowthState): List<ChartRequest> {
    val child = state.child
    val measurements = state.measurements.map { it.measurement }
    val sexes = growthSexes(child.gender, child.referenceSex)
    return GrowthIndicator.entries.mapNotNull { indicator ->
        val dots = growthDots(child, measurements, indicator, state.ageBasis)
        if (dots.isEmpty()) null else ChartRequest(indicator, sexes, AgeRange.reaching(dots.last().ageDays), dots)
    }
}

/**
 * The texts of the report around [charts], one for each of [reportRequests]. A page has only the values if none of
 * them is on a curve: those from before the due date, and the head circumference, for which the app has no curves.
 */
internal fun reportContent(
    resources: Resources,
    state: GrowthState,
    charts: List<GrowthChart>,
    today: LocalDate,
): ReportContent {
    val child = state.child
    val name = childLabel(resources, child, number = null, today = today)
    val born = child.birthDate?.let { formatDate(it) } ?: resources.getString(R.string.growth_report_no_percentile)
    return ReportContent(
        name = name,
        details = resources.getString(R.string.growth_report_details, born, formatDate(today)),
        appName = resources.getString(R.string.app_name),
        sections = GrowthIndicator.entries.mapNotNull { indicator ->
            charts.find { it.request.indicator == indicator }?.let { section(resources, state, it, name) }
                ?: valuesSection(resources, state, indicator.quantity, R.string.growth_before_due_date)
        } + listOfNotNull(valuesSection(resources, state, Quantity.HEAD, R.string.growth_report_no_curves)),
        notes = notes(resources, state),
        continued = { resources.getString(R.string.growth_report_continued, it) },
        pageNumber = { page, pages -> resources.getString(R.string.growth_report_page, page, pages) },
    )
}

private fun section(resources: Resources, state: GrowthState, chart: GrowthChart, name: String): ReportSection {
    val request = chart.request
    val quantity = request.indicator.quantity
    val lines = resources.getString(linesText(request.sexes))
    val legend = listOfNotNull(
        lines,
        resources.getString(R.string.growth_report_both_sexes).takeIf { request.sexes.size > 1 },
        resources.getString(R.string.growth_report_points, name),
    ).joinToString(" ")
    return ReportSection(
        title = resources.getString(
            R.string.growth_report_title,
            resources.getString(quantity.label),
            resources.getString(request.range.label),
        ),
        chart = chart,
        ageAxisTitle = resources.getString(
            if (request.range.inYears) R.string.growth_chart_age_years else R.string.growth_chart_age_months,
        ),
        curveNames = GrowthReference.CHART_PERCENTILES.associateWith {
            resources.getString(R.string.growth_chart_line, it.roundToInt())
        },
        legend = legend,
        table = ReportTable(
            headers = listOf(
                resources.getString(R.string.growth_report_date),
                resources.getString(R.string.growth_report_age),
                resources.getString(quantity.label),
                resources.getString(R.string.growth_report_percentile),
            ),
            rows = rows(resources, state, quantity, chart.percentiles),
        ),
    )
}

/** @param reason why there is no chart. */
private fun valuesSection(
    resources: Resources,
    state: GrowthState,
    quantity: Quantity,
    @StringRes reason: Int,
): ReportSection? {
    val rows = rows(resources, state, quantity, percentiles = emptyMap())
    if (rows.isEmpty()) return null
    return ReportSection(
        title = resources.getString(quantity.label),
        chart = null,
        ageAxisTitle = "",
        curveNames = emptyMap(),
        legend = resources.getString(reason),
        table = ReportTable(
            headers = listOf(
                resources.getString(R.string.growth_report_date),
                resources.getString(R.string.growth_report_age),
                resources.getString(quantity.label),
                "",
            ),
            rows = rows.map { it.dropLast(1) + "" },
        ),
    )
}

/** A value of the table: [key] as in `GrowthDot.key`. */
private data class TableValue(val key: String, val date: LocalDate, val value: Double)

/**
 * All values of a measure, the earliest first, with the birth: also those that are not on the chart
 * because they are from before the due date of a child born early. Their age says so, and they have no percentile.
 */
internal fun rows(
    resources: Resources,
    state: GrowthState,
    quantity: Quantity,
    percentiles: Map<String, List<Double>>,
): List<List<String>> {
    val none = resources.getString(R.string.growth_report_no_percentile)
    return valuesOf(state, quantity).map { row ->
        listOf(
            formatDate(row.date),
            ageOn(resources, state, row.date) ?: none,
            resources.getString(quantity.withUnit, formatNumber(row.value)),
            percentiles[row.key]?.let { percentilesText(resources, it) } ?: none,
        )
    }
}

/** Whether there is anything to list of a measure, on a curve or not. */
internal fun hasValues(state: GrowthState, quantity: Quantity): Boolean = valuesOf(state, quantity).isNotEmpty()

/** The earliest first. */
private fun valuesOf(state: GrowthState, quantity: Quantity): List<TableValue> {
    val child = state.child
    fun shown(value: Double?): Double? = value?.takeIf { it > 0 && it.isFinite() }

    val atBirth = child.birthDate?.let { date ->
        shown(child.birthDetails?.let { quantity.of(it) })?.let { TableValue(BIRTH, date, it) }
    }
    val measured = state.measurements.mapNotNull { entry ->
        val measurement = entry.measurement
        shown(quantity.of(measurement.details))?.let { TableValue(measurement.id, measurement.date, it) }
    }
    return (listOfNotNull(atBirth) + measured.asReversed()).sortedBy { it.date }
}

/** The key of the birth's values in `GrowthDot`. */
private const val BIRTH = "birth"

/** The actual age, and the corrected one where the comparison uses it (GRO-07). */
private fun ageOn(resources: Resources, state: GrowthState, date: LocalDate): String? {
    val actual = ageAt(resources, state.child.birthDate, date) ?: return null
    val basis = state.ageBasis
    return when {
        basis == null || !basis.isCorrectedOn(date) -> actual
        basis.isBeforeDueDate(date) -> resources.getString(R.string.growth_report_age_before_due_date, actual)
        else -> correctedAgeText(resources, basis, date)
            ?.let { resources.getString(R.string.growth_report_age_corrected, actual, it) }
            ?: actual
    }
}

/** The corrected age if it is used, the disclaimer (B6) and the credits of the WHO's curves. */
private fun notes(resources: Resources, state: GrowthState): List<String> {
    val basis = state.ageBasis
    val gestation = if (basis != null && basis.isCorrected) basis.gestation else null
    val corrected = gestation?.let {
        val born = gestationalAgeText(resources, it, WeekCount.COMPLETED)
        resources.getString(R.string.corrected_age_note, born) + " " +
            resources.getString(R.string.corrected_age_disclaimer)
    }
    return listOfNotNull(
        corrected,
        resources.getString(R.string.common_comparison_disclaimer),
        resources.getString(R.string.about_source_who_growth),
    )
}

private fun linesText(sexes: List<GrowthSex>): Int = when (sexes.singleOrNull()) {
    GrowthSex.BOY -> R.string.growth_chart_lines_boys
    GrowthSex.GIRL -> R.string.growth_chart_lines_girls
    null -> R.string.growth_chart_lines_both
}

/** "littlewardrobes-growth-mia-2026-12-21.pdf": letters and digits of the name only. */
internal fun reportFileName(name: String, today: LocalDate): String {
    val readable = name.lowercase()
        .map { if (it.isLetterOrDigit()) it else '-' }
        .joinToString("")
        .split('-').filter { it.isNotEmpty() }
        .joinToString("-")
        .take(MAX_NAME)
        .trimEnd('-')
    val named = if (readable.isEmpty()) "" else "$readable-"
    return "littlewardrobes-growth-$named$today.pdf"
}

private const val MAX_NAME = 40
