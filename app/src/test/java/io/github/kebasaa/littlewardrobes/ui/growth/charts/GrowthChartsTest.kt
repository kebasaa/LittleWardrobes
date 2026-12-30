package io.github.kebasaa.littlewardrobes.ui.growth.charts

import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import io.github.kebasaa.littlewardrobes.data.repo.ChildDetails
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementDetails
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthIndicator
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthIndicator.HEIGHT_FOR_AGE
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthIndicator.WEIGHT_FOR_AGE
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex.BOY
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex.GIRL
import io.github.kebasaa.littlewardrobes.domain.growth.HeightTable
import io.github.kebasaa.littlewardrobes.domain.growth.growthAgeInDays
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.growth.addChildWithBirthWeight
import io.github.kebasaa.littlewardrobes.ui.growth.addMeasurement
import io.github.kebasaa.littlewardrobes.ui.growth.addPhoto
import io.github.kebasaa.littlewardrobes.ui.growth.chart
import io.github.kebasaa.littlewardrobes.ui.growth.hasClickLabel
import io.github.kebasaa.littlewardrobes.ui.growth.mainChart
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.Quantity
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The charts in the Growth tab of the app. All children here are born on 10 January 2025. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class GrowthChartsTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    /** Day 33 and day 205. */
    private val early = LocalDate.of(2025, 2, 12)
    private val late = LocalDate.of(2025, 8, 3)

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun described(@StringRes id: Int, vararg args: Any): SemanticsMatcher =
        hasContentDescription(text(id, *args))

    /** The value above the chart, by its percentile among [sexes]. */
    private fun estimate(
        indicator: GrowthIndicator,
        ageDays: Int,
        value: Double,
        sexes: List<GrowthSex> = listOf(GIRL),
    ): SemanticsMatcher {
        val growth = runBlocking { app.container.growthReference.await() }
        val percentiles = sexes.map { growth.percentile(indicator, it, ageDays, value)!! }
        return hasContentDescription(
            text(R.string.common_estimate, percentilesText(app.resources, percentiles)!!),
            substring = true,
        )
    }

    /** The same in the main chart, for a weight at a height. */
    private fun estimateByHeight(table: HeightTable, height: Double, weight: Double): SemanticsMatcher {
        val growth = runBlocking { app.container.growthReference.await() }
        val percentile = growth.weightForHeight.percentile(table, GIRL, height, weight)!!
        return hasContentDescription(
            text(R.string.common_estimate, percentileText(app.resources, percentile)),
            substring = true,
        )
    }

    private fun tab(@StringRes label: Int): SemanticsMatcher = hasText(text(label)) and isSelectable()

    /** The tab opens on the main chart. */
    private fun openTab(@StringRes label: Int) {
        compose.waitFor(tab(label)).performClick()
        compose.waitFor(tab(label) and isSelected())
    }

    private fun start(test: () -> Unit) {
        compose.launchApp().use {
            compose.waitForWardrobe()
            compose.onNode(button(R.string.nav_growth)).performClick()
            test()
        }
    }

    private fun assertNoChart() {
        compose.waitForIdle()
        val disclaimer = hasText(text(R.string.common_comparison_disclaimer))
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(disclaimer).fetchSemanticsNodes().isEmpty() }
    }

    /** Also that it is not above the top of the list, which was shorter before. */
    @Test
    fun theFirstMeasurementBringsTheChart() {
        app.addChild("Anna")
        start {
            compose.waitFor(button(R.string.growth_add_measurement))
            assertNoChart()
            compose.onNode(button(R.string.growth_add_measurement)).performClick()
            compose.waitFor(hasText(text(R.string.growth_height)) and hasSetTextAction()).performTextInput("68.5")
            compose.onNode(hasText(text(R.string.growth_weight)) and hasSetTextAction())
                .performScrollTo()
                .performTextInput("7.9")
            compose.waitFor(button(R.string.growth_save)).performScrollTo().performClick()
            compose.waitFor(app.mainChart(values = 1)).assertIsDisplayed()

            // The form suggests today.
            openTab(R.string.growth_height)
            val range = AgeRange.reaching(growthAgeInDays(LocalDate.of(2025, 1, 10), LocalDate.now())!!)
            compose.waitFor(app.chart(Quantity.HEIGHT, range, values = 1)).assertIsDisplayed()
            compose.waitFor(hasText(text(R.string.common_comparison_disclaimer)))
        }
    }

    /** GRO-05: the weight by height comes first, then the values by age. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun theWeightByHeightIsTheFirstChart() {
        val anna = app.addChildWithBirthWeight("Anna", lengthCm = 50.5).id
        app.addMeasurement(anna, early, height = 54.0)
        app.addMeasurement(anna, late, height = 68.5, weight = 7.9)
        start {
            val main = app.mainChart(values = 2)
            compose.waitFor(tab(R.string.growth_tab_main) and isSelected()).assertIsDisplayed()
            compose.waitFor(main).assertIsDisplayed()
            val latest = estimateByHeight(HeightTable.LENGTH, 68.5, 7.9)
            compose.waitFor(latest).assertIsDisplayed()
            // Both numbers are read out with it. The list below has them too, but without the percentile.
            val height = valueRead(R.string.growth_height, R.string.growth_value_cm, "68.5")
            val weight = valueRead(R.string.growth_weight, R.string.growth_value_kg, "7.9")
            compose.waitFor(latest and height and weight).assertIsDisplayed()
            compose.waitFor(hasText(text(R.string.common_comparison_disclaimer)))

            // The height without a weight is not among them.
            compose.onNode(main).performCustomAccessibilityActionWithLabel(text(R.string.growth_chart_earlier))
            compose.waitFor(estimateByHeight(HeightTable.LENGTH, 50.5, 3.4)).assertIsDisplayed()
            compose.waitFor(hasClickLabel(text(R.string.growth_chart_open_profile))).assertIsDisplayed()
        }
    }

    /** "Height 68.5 cm" */
    private fun valueRead(@StringRes name: Int, @StringRes unit: Int, number: String): SemanticsMatcher =
        hasContentDescription(text(R.string.growth_value_description, text(name), text(unit, number)), substring = true)

    @Test
    fun withoutAPairTheMainChartSaysWhatToEnter() {
        val anna = app.addChildWithBirthWeight("Anna").id
        app.addMeasurement(anna, late, height = 68.5)
        start {
            compose.waitFor(hasText(text(R.string.growth_main_empty))).assertIsDisplayed()
            assertNoChart()
            openTab(R.string.growth_height)
            compose.waitFor(estimate(HEIGHT_FOR_AGE, 205, 68.5)).assertIsDisplayed()
            openTab(R.string.growth_tab_main)
            compose.waitFor(hasText(text(R.string.growth_main_empty))).assertIsDisplayed()
        }
    }

    /** The WHO's weights by height end at 5 years. */
    @Test
    fun fromFiveYearsOnTheMainChartHasOnlyThePoints() {
        val child = runBlocking {
            app.container.children.create(
                ChildDetails(birthDate = LocalDate.of(2012, 1, 10), gender = Gender.BOY, name = "Ben"),
            )
        }
        app.addMeasurement(child.id, LocalDate.of(2018, 1, 10), height = 116.0, weight = 21.0)
        start {
            compose.waitFor(app.mainChart(values = 1)).assertIsDisplayed()
            compose.waitFor(hasContentDescription(text(R.string.growth_main_no_curve), substring = true))
                .assertIsDisplayed()
        }
    }

    /** They have no WHO curve here, and nothing is said about them. */
    @Test
    fun headAndFootAreShownAsEntered() {
        val anna = app.addChild("Anna").id
        app.addMeasurement(anna, early, height = 54.0, head = 37.5)
        runBlocking {
            app.container.measurements.create(anna, MeasurementDetails(late, headCm = 43.0, footCm = 10.5), emptyList())
        }
        start {
            openTab(R.string.growth_height)
            compose.waitFor(app.chart(Quantity.HEIGHT, AgeRange.ONE_YEAR, values = 1)).assertIsDisplayed()
            openTab(R.string.growth_tab_head)
            compose.waitFor(app.chart(Quantity.HEAD, AgeRange.ONE_YEAR, values = 2)).assertIsDisplayed()
            compose.waitFor(asEntered(R.string.growth_chart_as_entered_head)).assertIsDisplayed()

            openTab(R.string.growth_tab_foot)
            compose.waitFor(app.chart(Quantity.FOOT, AgeRange.ONE_YEAR, values = 1)).assertIsDisplayed()
            compose.waitFor(asEntered(R.string.growth_chart_as_entered_foot)).assertIsDisplayed()
        }
    }

    private fun asEntered(@StringRes id: Int) = hasContentDescription(text(id), substring = true)

    /** Without curves there is nothing to draw then. */
    @Test
    fun aFootLengthOutsideTheChosenAgesIsNotDrawn() {
        val anna = app.addChild("Anna").id
        val details = MeasurementDetails(LocalDate.of(2026, 3, 10), footCm = 12.5)
        runBlocking { app.container.measurements.create(anna, details, emptyList()) }
        start {
            openTab(R.string.growth_tab_foot)
            compose.waitFor(app.chart(Quantity.FOOT, AgeRange.TWO_YEARS, values = 1)).assertIsDisplayed()
            val twoYears = text(R.string.growth_chart_range_2)
            compose.waitFor(described(R.string.growth_chart_range_description, twoYears)).performClick()
            compose.waitFor(button(R.string.growth_chart_range_1)).performClick()
            compose.waitFor(hasText(text(R.string.growth_chart_no_values))).assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun theLatestValueIsShownUntilAnotherIsChosen() {
        val anna = app.addChild("Anna").id
        app.addMeasurement(anna, early, height = 54.0)
        app.addMeasurement(anna, late, height = 68.5, photos = listOf(app.addPhoto("aa")))
        start {
            openTab(R.string.growth_height)
            val chart = app.chart(Quantity.HEIGHT, AgeRange.ONE_YEAR, values = 2)
            compose.waitFor(estimate(HEIGHT_FOR_AGE, 205, 68.5)).assertIsDisplayed()
            compose.waitFor(chart)
                .performCustomAccessibilityActionWithLabel(text(R.string.growth_chart_earlier))
            compose.waitFor(estimate(HEIGHT_FOR_AGE, 33, 54.0)).assertIsDisplayed()
            compose.onNode(chart)
                .performCustomAccessibilityActionWithLabel(text(R.string.growth_chart_later))
            compose.waitFor(estimate(HEIGHT_FOR_AGE, 205, 68.5))

            // The arrows beside the value do the same, and end with the last one.
            compose.onNode(described(R.string.growth_chart_later)).assertIsNotEnabled()
            compose.onNode(described(R.string.growth_chart_earlier)).performClick()
            compose.waitFor(estimate(HEIGHT_FOR_AGE, 33, 54.0)).assertIsDisplayed()
            compose.onNode(described(R.string.growth_chart_later)).performClick()
            compose.waitFor(estimate(HEIGHT_FOR_AGE, 205, 68.5))

            compose.onNode(hasClickLabel(text(R.string.growth_chart_open))).performClick()
            compose.waitFor(hasText("68.5") and hasSetTextAction()).assertIsDisplayed()
        }
    }

    @Test
    fun theBirthWeightLeadsToTheProfile() {
        app.addChildWithBirthWeight("Anna")
        start {
            openTab(R.string.growth_weight)
            compose.waitFor(estimate(WEIGHT_FOR_AGE, 0, 3.4)).assertIsDisplayed()
            compose.onNode(hasClickLabel(text(R.string.growth_chart_open_profile))).performClick()
            compose.waitFor(hasText(text(R.string.child_form_title_edit))).assertIsDisplayed()
        }
    }

    /** Without any measurement: all three charts have their point. */
    @Test
    fun theBirthLengthIsInTheHeightChart() {
        app.addChildWithBirthWeight("Anna", lengthCm = 50.5)
        start {
            compose.waitFor(app.mainChart(values = 1)).assertIsDisplayed()
            compose.waitFor(estimateByHeight(HeightTable.LENGTH, 50.5, 3.4)).assertIsDisplayed()
            openTab(R.string.growth_height)
            compose.waitFor(app.chart(Quantity.HEIGHT, AgeRange.ONE_YEAR, values = 1)).assertIsDisplayed()
            compose.waitFor(estimate(HEIGHT_FOR_AGE, 0, 50.5)).assertIsDisplayed()
            openTab(R.string.growth_weight)
            compose.waitFor(estimate(WEIGHT_FOR_AGE, 0, 3.4)).assertIsDisplayed()
        }
    }

    @Test
    fun heightAndWeightAndTheAgesCanBeChosen() {
        val anna = app.addChildWithBirthWeight("Anna").id
        app.addMeasurement(anna, late, height = 68.5, weight = 7.9)
        start {
            openTab(R.string.growth_height)
            compose.waitFor(app.chart(Quantity.HEIGHT, AgeRange.ONE_YEAR, values = 1))
            openTab(R.string.growth_weight)
            compose.waitFor(app.chart(Quantity.WEIGHT, AgeRange.ONE_YEAR, values = 2))
            compose.waitFor(estimate(WEIGHT_FOR_AGE, 205, 7.9))

            val firstYear = text(R.string.growth_chart_range_1)
            compose.onNode(described(R.string.growth_chart_range_description, firstYear)).performClick()
            compose.waitFor(button(R.string.growth_chart_range_5)).performClick()
            compose.waitFor(app.chart(Quantity.WEIGHT, AgeRange.FIVE_YEARS, values = 2))
        }
    }

    /** GRO-05: a swipe leads to the next chart, and the tabs above follow. */
    @Test
    fun aSwipeChangesBetweenTheCharts() {
        val anna = app.addChildWithBirthWeight("Anna").id
        app.addMeasurement(anna, early, height = 54.0, weight = 4.3)
        app.addMeasurement(anna, late, height = 68.5, weight = 7.9)
        start {
            val height = app.chart(Quantity.HEIGHT, AgeRange.ONE_YEAR, values = 2)
            val weight = app.chart(Quantity.WEIGHT, AgeRange.ONE_YEAR, values = 3)

            compose.waitFor(app.mainChart(values = 2)).performTouchInput { swipeLeft() }
            compose.waitFor(height).assertIsDisplayed()
            compose.waitFor(tab(R.string.growth_height) and isSelected())
            compose.onNode(height).performTouchInput { swipeLeft() }
            compose.waitFor(weight).assertIsDisplayed()
            compose.waitFor(tab(R.string.growth_weight) and isSelected())
            compose.waitFor(estimate(WEIGHT_FOR_AGE, 205, 7.9)).assertIsDisplayed()

            compose.onNode(weight).performTouchInput { swipeRight() }
            compose.waitFor(height).assertIsDisplayed()
            compose.waitFor(tab(R.string.growth_height) and isSelected())
            compose.waitFor(estimate(HEIGHT_FOR_AGE, 205, 68.5)).assertIsDisplayed()

            compose.onNode(height).performTouchInput { swipeRight() }
            compose.waitFor(app.mainChart(values = 2)).assertIsDisplayed()
            compose.waitFor(tab(R.string.growth_tab_main) and isSelected())
        }
    }

    /** Also if the parents are just looking at the chart whose only value goes. */
    @Test
    fun aChartGoesWithItsLastValue() {
        val anna = app.addChild("Anna").id
        app.addMeasurement(anna, early, height = 54.0)
        val weighed = app.addMeasurement(anna, late, weight = 7.9).id
        start {
            openTab(R.string.growth_weight)
            compose.waitFor(estimate(WEIGHT_FOR_AGE, 205, 7.9)).assertIsDisplayed()

            runBlocking { app.container.measurements.remove(weighed) }
            compose.waitFor(estimate(HEIGHT_FOR_AGE, 33, 54.0)).assertIsDisplayed()
            compose.waitFor(app.chart(Quantity.HEIGHT, AgeRange.ONE_YEAR, values = 1)).assertIsDisplayed()
        }
    }

    /** CHD-03: a neutral child can be compared with both. */
    @Test
    fun bothSexesHaveAPercentile() {
        val child = runBlocking {
            app.container.children.create(
                ChildDetails(
                    birthDate = LocalDate.of(2025, 1, 10),
                    gender = Gender.NEUTRAL,
                    referenceSex = ReferenceSex.BOTH,
                    name = "Kim",
                ),
            )
        }
        app.addMeasurement(child.id, late, height = 68.5)
        start {
            openTab(R.string.growth_height)
            compose.waitFor(estimate(HEIGHT_FOR_AGE, 205, 68.5, listOf(BOY, GIRL))).assertIsDisplayed()
            compose.waitFor(hasText(text(R.string.growth_chart_lines_both)))
        }
    }

    /** The WHO's weights end at 10 years. */
    @Test
    fun aWeightWithoutACurveSaysSo() {
        val child = runBlocking {
            app.container.children.create(
                ChildDetails(birthDate = LocalDate.of(2012, 1, 10), gender = Gender.BOY, name = "Ben"),
            )
        }
        app.addMeasurement(child.id, LocalDate.of(2024, 1, 10), weight = 41.0)
        start {
            openTab(R.string.growth_weight)
            compose.waitFor(app.chart(Quantity.WEIGHT, AgeRange.NINETEEN_YEARS, values = 1))
            compose.waitFor(hasContentDescription(text(R.string.growth_chart_no_curve), substring = true))
                .assertIsDisplayed()
            compose.scrollTo(hasText(text(R.string.growth_value_kg, "41"))).assertIsDisplayed()
        }
    }
}
