package io.github.kebasaa.littlewardrobes.ui.growth.charts

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.growth.addChildWithBirthWeight
import io.github.kebasaa.littlewardrobes.ui.growth.addMeasurement
import io.github.kebasaa.littlewardrobes.ui.growth.chart
import io.github.kebasaa.littlewardrobes.ui.growth.hasClickLabel
import io.github.kebasaa.littlewardrobes.ui.growth.mainChart
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.Quantity
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A tap on a growth chart, which has to be really drawn for it. The rest is in [GrowthChartsTest]. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w411dp-h891dp-notnight-xhdpi")
class GrowthChartTapTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    @Test
    fun aTapNearAValueShowsIt() {
        val anna = app.addChildWithBirthWeight("Anna").id
        app.addMeasurement(anna, LocalDate.of(2025, 11, 20), weight = 9.0)
        // The birth weight is at the very start, after the labels of the axis.
        assertTapShowsTheBirth(R.string.growth_weight, app.chart(Quantity.WEIGHT, AgeRange.ONE_YEAR, values = 2), 45.dp)
    }

    /** The chart goes from 45 to 75 cm, so the birth is before the first fifth of it. */
    @Test
    fun aTapInTheMainChartShowsTheValueOfThatHeight() {
        val anna = app.addChildWithBirthWeight("Anna", lengthCm = 50.5).id
        app.addMeasurement(anna, LocalDate.of(2025, 11, 20), height = 72.0, weight = 9.0)
        assertTapShowsTheBirth(R.string.growth_tab_main, app.mainChart(values = 2), 85.dp)
    }

    /** Vico knows where the values are only once the chart has been drawn. */
    private fun assertTapShowsTheBirth(@StringRes tab: Int, chart: SemanticsMatcher, x: Dp) {
        compose.launchApp().use { scenario ->
            compose.waitForWardrobe()
            compose.onNode(hasText(app.getString(R.string.nav_growth)) and hasClickAction()).performClick()
            compose.waitFor(hasText(app.getString(tab)) and isSelectable()).performClick()
            compose.waitFor(chart)
            compose.waitFor(hasClickLabel(app.getString(R.string.growth_chart_open)))
            compose.waitForIdle()
            scenario.onActivity { activity ->
                val view = activity.window.decorView
                view.draw(Canvas(Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)))
            }
            compose.onNode(chart).performTouchInput { click(Offset(x.toPx(), centerY)) }
            compose.waitFor(hasClickLabel(app.getString(R.string.growth_chart_open_profile)))
        }
    }
}
