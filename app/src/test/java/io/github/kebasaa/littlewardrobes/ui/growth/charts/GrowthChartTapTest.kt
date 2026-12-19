package io.github.kebasaa.littlewardrobes.ui.growth.charts

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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

    /** Vico knows where the values are only once the chart has been drawn. */
    @Test
    fun aTapNearAValueShowsIt() {
        val anna = app.addChildWithBirthWeight("Anna").id
        app.addMeasurement(anna, LocalDate.of(2025, 11, 20), weight = 9.0)
        compose.launchApp().use { scenario ->
            compose.waitForWardrobe()
            compose.onNode(hasText(app.getString(R.string.nav_growth)) and hasClickAction()).performClick()
            val chart = app.chart(Quantity.WEIGHT, AgeRange.ONE_YEAR, values = 2)
            compose.waitFor(chart)
            compose.waitFor(hasContentDescription(app.getString(R.string.growth_chart_open)))
            compose.waitForIdle()
            scenario.onActivity { activity ->
                val view = activity.window.decorView
                view.draw(Canvas(Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)))
            }
            // The birth weight is at the very start, after the labels of the axis.
            compose.onNode(chart).performTouchInput { click(Offset(45.dp.toPx(), centerY)) }
            compose.waitFor(hasContentDescription(app.getString(R.string.growth_chart_open_profile)))
        }
    }
}
