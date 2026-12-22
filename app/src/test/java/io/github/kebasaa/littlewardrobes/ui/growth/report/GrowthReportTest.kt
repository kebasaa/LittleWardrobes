package io.github.kebasaa.littlewardrobes.ui.growth.report

import android.content.Context
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementEntry
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthIndicator
import io.github.kebasaa.littlewardrobes.reference.growth.GrowthReferenceLoader
import io.github.kebasaa.littlewardrobes.ui.growth.GrowthState
import io.github.kebasaa.littlewardrobes.ui.growth.charts.chart
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.Quantity
import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The layout of the growth report (WP-11.6): what is on its pages and where, not how it looks. */
@RunWith(RobolectricTestRunner::class)
class GrowthReportTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val resources: Resources = context.resources
    private val growth = GrowthReferenceLoader.load(context.assets)

    private val birth = LocalDate.of(2025, 1, 10)
    private val today = LocalDate.of(2026, 12, 21)
    private val mia =
        ChildEntity(id = "mia", name = "Mia", birthDate = birth, birthWeightG = 3400, gender = Gender.GIRL)

    /** About half a point per character and point of size: enough to wrap the texts like a real font. */
    private val measure = TextMeasure { text, size, _ -> text.length * size * 0.5f }

    private var locale: Locale? = null

    @Before
    fun englishNumbers() {
        locale = Locale.getDefault()
        Locale.setDefault(Locale.UK)
    }

    @After
    fun restoreLocale() {
        locale?.let { Locale.setDefault(it) }
    }

    private fun measured(
        id: String,
        date: LocalDate,
        height: Double? = null,
        weight: Double? = null,
        head: Double? = null,
    ) =
        MeasurementEntry(
            MeasurementEntity(id, childId = "mia", date = date, heightCm = height, weightKg = weight, headCm = head),
            media = emptyList(),
        )

    /** Newest first, as the Growth tab has them. */
    private fun state(child: ChildEntity, vararg newestFirst: MeasurementEntry, basis: AgeBasis? = null) =
        GrowthState(child, newestFirst.toList(), currentSize = null, ageBasis = basis ?: AgeBasis(birth))

    private fun pages(state: GrowthState): Pair<ReportContent, List<ReportPage>> {
        val charts = reportRequests(state).map { growth.chart(it) }
        val content = reportContent(resources, state, charts, today)
        return content to layOutReport(content, measure)
    }

    /** The texts of a page in reading order; wrapped lines joined again. */
    private fun ReportPage.text(): String = marks.filterIsInstance<TextMark>().joinToString(" ") { it.text }

    private fun string(id: Int, vararg args: Any): String = resources.getString(id, *args)

    @Test
    fun aPagePerMeasureWithTheChildTheDatesTheDisclaimerAndTheCredits() {
        val state = state(
            mia,
            measured("c", birth.plusDays(200), height = 67.0, weight = 7.6),
            measured("b", birth.plusDays(90), height = 60.5, weight = 5.8),
            measured("a", birth.plusDays(30), height = 54.0),
        )
        val (content, pages) = pages(state)

        assertEquals(
            listOf(GrowthIndicator.HEIGHT_FOR_AGE, GrowthIndicator.WEIGHT_FOR_AGE),
            reportRequests(state).map { it.indicator },
        )
        assertEquals(2, pages.size)
        assertTrue(content.sections[0].title.startsWith(string(R.string.growth_height)))
        assertTrue(content.sections[1].title.startsWith(string(R.string.growth_weight)))
        pages.forEachIndexed { index, page ->
            val text = page.text()
            assertTrue(text, text.contains("Mia"))
            assertTrue(text, text.contains(content.details))
            assertTrue(text, text.contains("2026"))
            assertTrue(text, text.contains(string(R.string.common_comparison_disclaimer)))
            assertTrue(text, text.contains(string(R.string.about_source_who_growth)))
            assertTrue(text, text.contains(string(R.string.growth_report_page, index + 1, 2)))
            assertTrue(text, text.contains("P50"))
            assertFalse(text, text.contains(string(R.string.corrected_age_disclaimer)))
        }
    }

    @Test
    fun theChildsValuesArePointsJoinedByALine() {
        val state = state(
            mia,
            measured("c", birth.plusDays(200), weight = 7.6),
            measured("b", birth.plusDays(90), weight = 5.8),
        )
        val (_, pages) = pages(state)
        val page = pages.single()
        val dots = page.marks.filterIsInstance<DotMark>()
        // The birth weight and the two measurements.
        assertEquals(3, dots.size)
        val line = page.marks.filterIsInstance<LineMark>().single { it.ink == Ink.CHILD }
        assertEquals(dots.map { it.center }, line.points)
        assertEquals(line.points.sortedBy { it.x }, line.points)
        // Heavier is higher up the page.
        assertTrue(line.points.zipWithNext().all { (earlier, later) -> later.y < earlier.y })
        // The WHO's five curves for girls.
        assertEquals(5, page.marks.filterIsInstance<LineMark>().count { it.ink == Ink.FIRST_CURVES })
        assertEquals(0, page.marks.filterIsInstance<LineMark>().count { it.ink == Ink.SECOND_CURVES })
    }

    @Test
    fun aChildWithoutASexIsComparedWithBothAndTheLegendSaysWhichLineIsWhich() {
        val state = state(mia.copy(gender = Gender.NEUTRAL), measured("b", birth.plusDays(90), weight = 5.8))
        val (_, pages) = pages(state)
        val page = pages.single()
        assertEquals(5, page.marks.filterIsInstance<LineMark>().count { it.ink == Ink.SECOND_CURVES && it.dashed })
        assertTrue(page.text().contains(string(R.string.growth_report_both_sexes)))
        assertTrue(page.text().contains(string(R.string.growth_chart_lines_both)))
    }

    /** The percentiles for boys and for girls take more room than the column has. */
    @Test
    fun noTextOfTheTableIsCutOffOrCoversAnother() {
        val state = state(mia.copy(gender = Gender.NEUTRAL), measured("b", birth.plusDays(90), weight = 5.8))
        val (content, pages) = pages(state)
        val percentiles = content.sections.single().table.rows.map { it[3] }
        val texts = pages.single().marks.filterIsInstance<TextMark>()
        texts.forEach { mark ->
            if (mark.align == TextAlign.LEFT) {
                assertTrue("$mark", mark.x + measure.width(mark.text, mark.size, mark.bold) <= PAGE_WIDTH - 39.9f)
            }
        }
        val left = texts.first { percentiles.first().startsWith(it.text) && it.text.length > 1 }.x
        // Below the header of the column, which can have two lines itself.
        val column = texts.filter { it.x == left && !it.bold }
        assertEquals(percentiles.joinToString(" "), column.joinToString(" ") { it.text })
        assertEquals(column.map { it.y }.distinct().size, column.size)
    }

    @Test
    fun valuesFromBeforeTheDueDateAloneHaveAPageWithoutACurve() {
        val due = birth.plusWeeks(8)
        val state = state(
            mia.copy(dueDate = due, birthWeightG = 1900),
            measured("a", birth.plusDays(20), weight = 2.3),
            basis = AgeBasis(birth, correctedFrom = due),
        )
        val (content, pages) = pages(state)
        val section = content.sections.single()
        assertEquals(null, section.chart)
        assertEquals(string(R.string.growth_weight), section.title)
        assertEquals(2, section.table.rows.size)
        assertTrue(pages.single().text().contains(string(R.string.growth_before_due_date)))
        assertTrue(hasValues(state, Quantity.WEIGHT))
        assertFalse(hasValues(state, Quantity.HEAD))
    }

    @Test
    fun onTheDueDateTheCorrectedAgeIsNotABirth() {
        val due = birth.plusWeeks(8)
        val state = state(
            mia.copy(dueDate = due),
            measured("a", due, weight = 3.4),
            basis = AgeBasis(birth, correctedFrom = due),
        )
        val age = pages(state).first.sections.single().table.rows.last()[1]
        assertFalse(age, age.contains(string(R.string.child_age_born_today)))
        assertTrue(age, age.contains("0 days"))
    }

    @Test
    fun everythingIsOnThePage() {
        val many = (1..80).map {
            measured("m$it", birth.plusDays(it * 7L), height = 50.0 + it * 0.4, weight = 3.4 + it * 0.1)
        }
        val (_, pages) = pages(state(mia, *many.asReversed().toTypedArray()))
        pages.flatMap { it.marks }.forEach { mark ->
            val points = when (mark) {
                is TextMark -> {
                    val width = measure.width(mark.text, mark.size, mark.bold)
                    val left = when (mark.align) {
                        TextAlign.LEFT -> mark.x
                        TextAlign.CENTER -> mark.x - width / 2
                        TextAlign.RIGHT -> mark.x - width
                    }
                    listOf(Point(left, mark.y - mark.size), Point(left + width, mark.y))
                }
                is LineMark -> mark.points
                is DotMark -> listOf(mark.center)
            }
            points.forEach {
                assertTrue("$mark", it.x >= 0 && it.x <= PAGE_WIDTH)
                assertTrue("$mark", it.y >= 0 && it.y <= PAGE_HEIGHT)
            }
        }
    }

    @Test
    fun manyValuesGoOnToMorePagesEachOnce() {
        val many = (1..80).map { measured("m$it", birth.plusDays(it * 7L), weight = 3.4 + it * 0.1) }
        val state = state(mia, *many.asReversed().toTypedArray())
        val (content, pages) = pages(state)
        val rows = content.sections.single().table.rows
        // The birth weight and the 80 measurements.
        assertEquals(81, rows.size)
        assertTrue(pages.size > 1)
        val shownDates = pages.flatMap { page -> page.marks.filterIsInstance<TextMark>().map { it.text } }
            .filter { text -> rows.any { it[0] == text } }
        assertEquals(rows.map { it[0] }, shownDates)
        // The values in order, the first one on the first page.
        assertEquals(string(R.string.growth_value_kg, "3.4"), rows.first()[2])
        val continued = string(R.string.growth_report_continued, content.sections.single().title)
        pages.drop(1).forEach { assertTrue(it.text().contains(continued)) }
        pages.forEachIndexed { index, page ->
            assertTrue(page.text().contains(string(R.string.growth_report_page, index + 1, pages.size)))
            assertTrue(page.text().contains(string(R.string.common_comparison_disclaimer)))
        }
        // The chart only on the first page.
        assertEquals(81, pages.first().marks.filterIsInstance<DotMark>().size)
        pages.drop(1).forEach { assertTrue(it.marks.none { mark -> mark is DotMark }) }
    }

    @Test
    fun aChildBornEarlyHasTheCorrectedAgeAndTheValuesFromBeforeTheDueDate() {
        val due = birth.plusWeeks(8)
        val early = mia.copy(dueDate = due)
        val basis = AgeBasis(birth, correctedFrom = due)
        val state = state(
            early,
            measured("b", birth.plusDays(150), weight = 5.9),
            measured("a", birth.plusDays(20), weight = 2.6),
            basis = basis,
        )
        val (content, pages) = pages(state)
        val rows = content.sections.single().table.rows
        val none = string(R.string.growth_report_no_percentile)
        // Birth and the first measurement are before the due date: in the table, not on the chart.
        assertEquals(3, rows.size)
        assertTrue(rows[0][1], rows[0][1].contains("before the due date"))
        assertEquals(none, rows[0][3])
        assertTrue(rows[1][1], rows[1][1].contains("before the due date"))
        assertTrue(rows[2][1], rows[2][1].contains("corrected age"))
        assertTrue(rows[2][3] != none)
        assertEquals(1, pages.single().marks.filterIsInstance<DotMark>().size)
        val text = pages.single().text()
        assertTrue(text, text.contains(string(R.string.corrected_age_disclaimer)))
    }

    @Test
    fun theHeadCircumferenceHasAPageOfValuesWithoutCurves() {
        val state = state(
            mia.copy(birthWeightG = null),
            measured("b", birth.plusDays(90), head = 40.2),
            measured("a", birth.plusDays(30), head = 37.5),
        )
        val (content, pages) = pages(state)
        val section = content.sections.single()
        assertEquals(null, section.chart)
        assertEquals(string(R.string.growth_head), section.title)
        assertEquals(
            listOf(string(R.string.growth_value_cm, "37.5"), string(R.string.growth_value_cm, "40.2")),
            section.table.rows.map { it[2] },
        )
        val page = pages.single()
        assertTrue(page.marks.none { it is DotMark })
        assertTrue(page.marks.filterIsInstance<LineMark>().none { it.ink == Ink.FIRST_CURVES })
        assertTrue(page.text().contains(string(R.string.growth_report_no_curves)))
        assertTrue(page.text().contains(string(R.string.common_comparison_disclaimer)))
    }

    @Test
    fun theFileNameHasTheNameAndTheDate() {
        assertEquals("littlewardrobes-growth-mia-2026-12-21.pdf", reportFileName("Mia", today))
        assertEquals("littlewardrobes-growth-girl-14-months-2026-12-21.pdf", reportFileName("Girl, 14 months", today))
        assertEquals("littlewardrobes-growth-2026-12-21.pdf", reportFileName("…", today))
    }

    @Test
    fun longTextsAreWrapped() {
        val lines = wrap("one two three four five", width = 40f, size = 10f, measure = measure)
        assertEquals(listOf("one two", "three", "four", "five"), lines)
        assertEquals(listOf("a", "", "b"), wrap("a\n\nb", width = 100f, size = 10f, measure = measure))
    }
}
