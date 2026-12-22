package io.github.kebasaa.littlewardrobes.ui.growth.report

import io.github.kebasaa.littlewardrobes.ui.growth.charts.GrowthChart
import io.github.kebasaa.littlewardrobes.ui.growth.charts.labelsWithRoom
import io.github.kebasaa.littlewardrobes.ui.growth.charts.monthsOf
import io.github.kebasaa.littlewardrobes.ui.growth.formatNumber

// The pages of the growth report (WP-11.6) as a list of marks: texts, lines and dots at their places on an A4
// page. Plain functions, so that the layout can be tested without drawing; GrowthReportPdf.kt draws the marks.

/** A4 in PostScript points (1/72 inch), the unit of `PdfDocument`. */
internal const val PAGE_WIDTH = 595
internal const val PAGE_HEIGHT = 842

private const val MARGIN = 40f
private const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN

/** The width of a text at a font size, in points: `Paint.measureText` in the app, an estimate in tests. */
internal fun interface TextMeasure {
    fun width(text: String, size: Float, bold: Boolean): Float
}

/** What a mark is drawn with. The colours are those of the app's light scheme: a printed page is light. */
internal enum class Ink { TEXT, MUTED, GRID, FIRST_CURVES, SECOND_CURVES, CHILD }

internal enum class TextAlign { LEFT, CENTER, RIGHT }

internal data class Point(val x: Float, val y: Float)

internal sealed interface Mark

/** [y] is the baseline. */
internal data class TextMark(
    val text: String,
    val x: Float,
    val y: Float,
    val size: Float,
    val bold: Boolean = false,
    val align: TextAlign = TextAlign.LEFT,
    val ink: Ink = Ink.TEXT,
) : Mark

internal data class LineMark(
    val points: List<Point>,
    val width: Float,
    val ink: Ink,
    val dashed: Boolean = false,
) : Mark

internal data class DotMark(val center: Point, val radius: Float, val ink: Ink) : Mark

internal data class ReportPage(val marks: List<Mark>)

/** A table of values: the headers and one row per value, each as long as the headers. */
internal data class ReportTable(val headers: List<String>, val rows: List<List<String>>)

/** One measure, e.g. the height: its chart and its values, the texts in the user's language. */
internal data class ReportSection(
    /** "Height, 0–2 years" */
    val title: String,
    /** Null for a measure without WHO curves in the app (the head circumference): only its values. */
    val chart: GrowthChart?,
    /** "Age in months" or "Age in years", as the chart's range writes them. */
    val ageAxisTitle: String,
    /** "P3", "P50" … by percentile. */
    val curveNames: Map<Double, String>,
    /** What the lines and the points are; without a chart, why there is none. */
    val legend: String,
    val table: ReportTable,
)

/** Everything the report says. */
internal data class ReportContent(
    /** The child's name, or what the app calls a child without one. */
    val name: String,
    /** Below the name: the date of birth and the date of the report. */
    val details: String,
    /** "Little Wardrobes" */
    val appName: String,
    val sections: List<ReportSection>,
    /** At the foot of every page: the corrected age if it applies, the disclaimer and the credits. */
    val notes: List<String>,
    /** "(continued)" after the title of a section whose values go on to another page. */
    val continued: (title: String) -> String,
    /** "Page 1 of 3" */
    val pageNumber: (page: Int, pages: Int) -> String,
)

private const val NAME_SIZE = 16f
private const val SMALL_SIZE = 9f
private const val TITLE_SIZE = 13f
private const val AXIS_SIZE = 8f
private const val TABLE_SIZE = 9f
private const val NOTE_SIZE = 7.5f
private const val LINE_FACTOR = 1.3f

private const val CHART_HEIGHT = 300f
/** Room left of the chart for the values, right of it for the names of the curves. */
private const val VALUE_LABELS = 30f
private const val CURVE_LABELS = 24f
private const val TICK = 3f

/** The share of the table's width where each column starts. */
private val COLUMNS = listOf(0f, 0.2f, 0.6f, 0.76f)
private const val COLUMN_GAP = 8f

/** Lays out the report: for each section a page with the chart and its values, and more pages if they need them. */
internal fun layOutReport(content: ReportContent, measure: TextMeasure): List<ReportPage> {
    val footer = footerLines(content, measure)
    val footerTop = PAGE_HEIGHT - MARGIN - lineHeight(SMALL_SIZE) - footer.size * lineHeight(NOTE_SIZE)
    val pages = content.sections.flatMap { section -> sectionPages(content, section, footerTop, measure) }
    return pages.mapIndexed { index, marks ->
        ReportPage(marks + footerMarks(content, footer, footerTop, index + 1, pages.size))
    }
}

private fun lineHeight(size: Float): Float = size * LINE_FACTOR

/** Breaks [text] into lines no wider than [width]; a line break in it starts a new line. */
internal fun wrap(text: String, width: Float, size: Float, measure: TextMeasure, bold: Boolean = false): List<String> =
    text.split('\n').flatMap { paragraph ->
        val lines = mutableListOf<String>()
        var line = ""
        paragraph.split(' ').filter { it.isNotEmpty() }.forEach { word ->
            val longer = if (line.isEmpty()) word else "$line $word"
            if (line.isEmpty() || measure.width(longer, size, bold) <= width) {
                line = longer
            } else {
                lines += line
                line = word
            }
        }
        lines + line
    }

private fun footerLines(content: ReportContent, measure: TextMeasure): List<String> =
    content.notes.flatMap { wrap(it, CONTENT_WIDTH, NOTE_SIZE, measure) }

private fun footerMarks(content: ReportContent, lines: List<String>, top: Float, page: Int, pages: Int): List<Mark> {
    val notes = lines.mapIndexed { index, line ->
        TextMark(line, MARGIN, top + (index + 1) * lineHeight(NOTE_SIZE), NOTE_SIZE, ink = Ink.MUTED)
    }
    val bottom = PAGE_HEIGHT - MARGIN
    return notes + listOf(
        TextMark(content.appName, MARGIN, bottom, SMALL_SIZE, ink = Ink.MUTED),
        TextMark(
            content.pageNumber(page, pages),
            PAGE_WIDTH - MARGIN,
            bottom,
            SMALL_SIZE,
            align = TextAlign.RIGHT,
            ink = Ink.MUTED,
        ),
    )
}

/** The name, the dates and the title of the section; returns the marks and where the next one may start. */
private fun header(content: ReportContent, title: String, measure: TextMeasure): Pair<List<Mark>, Float> {
    val marks = mutableListOf<Mark>()
    var y = MARGIN + NAME_SIZE
    marks += TextMark(content.name, MARGIN, y, NAME_SIZE, bold = true)
    wrap(content.details, CONTENT_WIDTH, SMALL_SIZE, measure).forEach { line ->
        y += lineHeight(SMALL_SIZE)
        marks += TextMark(line, MARGIN, y, SMALL_SIZE, ink = Ink.MUTED)
    }
    y += 10f + TITLE_SIZE
    marks += TextMark(title, MARGIN, y, TITLE_SIZE, bold = true)
    return marks to y + 8f
}

private fun sectionPages(
    content: ReportContent,
    section: ReportSection,
    footerTop: Float,
    measure: TextMeasure,
): List<List<Mark>> {
    val (top, chartTop) = header(content, section.title, measure)
    val (chart, chartBottom) =
        section.chart?.let { chartMarks(section, it, chartTop) } ?: (emptyList<Mark>() to chartTop)
    val legendLines = wrap(section.legend, CONTENT_WIDTH, AXIS_SIZE, measure)
    val legend = legendLines.mapIndexed { index, line ->
        TextMark(line, MARGIN, chartBottom + (index + 1) * lineHeight(AXIS_SIZE), AXIS_SIZE, ink = Ink.MUTED)
    }
    val tableTop = chartBottom + legendLines.size * lineHeight(AXIS_SIZE) + 12f
    val pages = mutableListOf<List<Mark>>()
    var rows = section.table.rows
    var marks = top + chart + legend
    var y = tableTop
    do {
        val (table, rest) = tableMarks(section.table.headers, rows, y, footerTop - 8f, measure)
        pages += marks + table
        // Not one row fitted: nothing more would fit on a page of its own either.
        if (rest.size == rows.size && rest.isNotEmpty() && pages.size > 1) break
        rows = rest
        if (rows.isNotEmpty()) {
            val (next, start) = header(content, content.continued(section.title), measure)
            marks = next
            y = start + 4f
        }
    } while (rows.isNotEmpty())
    return pages
}

/**
 * As many [rows] as fit between [top] and [bottom], with the headers; returns them and the rows left over. A text
 * that is wider than its column goes on in the next line, e.g. the percentiles for boys and for girls.
 */
private fun tableMarks(
    headers: List<String>,
    rows: List<List<String>>,
    top: Float,
    bottom: Float,
    measure: TextMeasure,
): Pair<List<Mark>, List<List<String>>> {
    val line = lineHeight(TABLE_SIZE)
    fun wrapped(texts: List<String>, bold: Boolean): List<List<String>> = texts.mapIndexed { index, text ->
        val end = COLUMNS.getOrNull(index + 1)?.let { it * CONTENT_WIDTH - COLUMN_GAP } ?: CONTENT_WIDTH
        wrap(text, end - COLUMNS[index] * CONTENT_WIDTH, TABLE_SIZE, measure, bold)
    }
    fun heightOf(cells: List<List<String>>): Float = cells.maxOf { it.size } * line + 2f
    fun marksOf(cells: List<List<String>>, y: Float, bold: Boolean): List<Mark> = cells.flatMapIndexed { index, lines ->
        lines.mapIndexed { number, text ->
            val x = MARGIN + COLUMNS[index] * CONTENT_WIDTH
            TextMark(text, x, y + number * line + TABLE_SIZE, TABLE_SIZE, bold = bold)
        }
    }

    val marks = mutableListOf<Mark>()
    val header = wrapped(headers, bold = true)
    marks += marksOf(header, top, bold = true)
    var y = top + heightOf(header)
    marks += LineMark(listOf(Point(MARGIN, y - 1f), Point(MARGIN + CONTENT_WIDTH, y - 1f)), 0.5f, Ink.GRID)
    var fitting = 0
    for (row in rows) {
        val cells = wrapped(row, bold = false)
        if (y + heightOf(cells) > bottom) break
        marks += marksOf(cells, y, bold = false)
        y += heightOf(cells)
        fitting++
    }
    return marks to rows.drop(fitting)
}

/** The chart from [top] on: grid, WHO curves, the child's points; returns the marks and the bottom of its labels. */
private fun chartMarks(section: ReportSection, chart: GrowthChart, top: Float): Pair<List<Mark>, Float> {
    val left = MARGIN + VALUE_LABELS
    val right = MARGIN + CONTENT_WIDTH - CURVE_LABELS
    val bottom = top + CHART_HEIGHT
    val axis = chart.axis
    fun x(months: Double): Float = (left + months / chart.endMonths * (right - left)).toFloat()
    fun y(value: Double): Float = (bottom - (value - axis.min) / (axis.max - axis.min) * (bottom - top)).toFloat()

    val marks = mutableListOf<Mark>()
    // The values, with a line across.
    var value = axis.min
    while (value <= axis.max + axis.step / 2) {
        marks += LineMark(listOf(Point(left, y(value)), Point(right, y(value))), 0.3f, Ink.GRID)
        marks += TextMark(
            formatNumber(value),
            left - TICK - 1f,
            y(value) + AXIS_SIZE / 3,
            AXIS_SIZE,
            align = TextAlign.RIGHT,
            ink = Ink.MUTED,
        )
        value += axis.step
    }
    // The ages, with a tick below.
    val range = chart.request.range
    val inYears = range.inYears
    for (months in 0..chart.endMonths step range.tickMonths) {
        val at = x(months.toDouble())
        marks += LineMark(listOf(Point(at, bottom), Point(at, bottom + TICK)), 0.5f, Ink.MUTED)
        val label = if (inYears) (months / 12).toString() else months.toString()
        val labelY = bottom + TICK + AXIS_SIZE + 1f
        marks += TextMark(label, at, labelY, AXIS_SIZE, align = TextAlign.CENTER, ink = Ink.MUTED)
    }
    marks += LineMark(listOf(Point(left, top), Point(left, bottom), Point(right, bottom)), 0.5f, Ink.MUTED)
    val axisTitleY = bottom + TICK + 2 * lineHeight(AXIS_SIZE) + 1f
    val middle = (left + right) / 2
    marks += TextMark(section.ageAxisTitle, middle, axisTitleY, AXIS_SIZE, align = TextAlign.CENTER, ink = Ink.MUTED)

    // The WHO's curves: the first sex solid, the second dashed, the 50th percentile thicker.
    val sexes = chart.request.sexes
    chart.curves.forEach { curve ->
        val first = curve.sex == sexes.first()
        marks += LineMark(
            points = curve.points.map { Point(x(monthsOf(it.ageDays)), y(it.value)) },
            width = if (curve.percentile == 50.0) 1.2f else 0.6f,
            ink = if (first) Ink.FIRST_CURVES else Ink.SECOND_CURVES,
            dashed = !first,
        )
    }
    // Their names at the right end, of the first sex only, where there is room.
    val ends = chart.curves.filter { it.sex == sexes.first() }.map { it.percentile to y(it.points.last().value) }
    labelsWithRoom(ends.map { it.second }, height = AXIS_SIZE).forEach { index ->
        val (percentile, at) = ends[index]
        val name = section.curveNames[percentile] ?: return@forEach
        marks += TextMark(name, right + 2f, at + AXIS_SIZE / 3, AXIS_SIZE, ink = Ink.MUTED)
    }

    // The child's values, joined by a line.
    val points = chart.dots.map { Point(x(it.months), y(it.value)) }
    if (points.size > 1) marks += LineMark(points, 1.2f, Ink.CHILD)
    points.forEach { marks += DotMark(it, 2.2f, Ink.CHILD) }
    return marks to axisTitleY + 4f
}
