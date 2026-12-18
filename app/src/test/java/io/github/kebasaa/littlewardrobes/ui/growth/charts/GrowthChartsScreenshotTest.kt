package io.github.kebasaa.littlewardrobes.ui.growth.charts

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import io.github.kebasaa.littlewardrobes.data.repo.ChildDetails
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.growth.addChildWithBirthWeight
import io.github.kebasaa.littlewardrobes.ui.growth.addMeasurement
import io.github.kebasaa.littlewardrobes.ui.growth.chart
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.Quantity
import io.github.kebasaa.littlewardrobes.ui.theme.ThemeMode
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The growth charts in app/build/outputs/screenshots/ (the CI's "screenshots" artifact), as in
 * ui/inventory/InventoryScreenshotTest. The whole Growth tab is in ui/growth/GrowthScreenshotTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w411dp-h891dp-notnight-xhdpi")
class GrowthChartsScreenshotTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    @Test
    fun light() = capture(ThemeMode.LIGHT, "light")

    @Test
    fun dark() = capture(ThemeMode.DARK, "dark")

    @Test
    fun largeText() {
        RuntimeEnvironment.setFontScale(2f)
        capture(ThemeMode.LIGHT, "large-text")
    }

    /** Only the birth weight. */
    @Test
    fun oneValue() {
        app.addChildWithBirthWeight("Anna")
        start(ThemeMode.LIGHT) { scenario ->
            compose.waitFor(app.chart(Quantity.WEIGHT, AgeRange.ONE_YEAR, values = 1))
            scenario.save("growth-chart-one-value")
        }
    }

    /** Vico knows where the values are only once the chart has been drawn. */
    @Test
    fun aTapNearAValueShowsIt() {
        val anna = app.addChildWithBirthWeight("Anna").id
        app.addMeasurement(anna, LocalDate.of(2025, 11, 20), weight = 9.0)
        start(ThemeMode.LIGHT) { scenario ->
            val chart = app.chart(Quantity.WEIGHT, AgeRange.ONE_YEAR, values = 2)
            compose.waitFor(chart)
            compose.waitFor(hasContentDescription(app.getString(R.string.growth_chart_open)))
            scenario.draw()
            // The birth weight is at the very start, after the labels of the axis.
            compose.onNode(chart).performTouchInput { click(Offset(45.dp.toPx(), centerY)) }
            compose.waitFor(hasContentDescription(app.getString(R.string.growth_chart_open_profile)))
            scenario.save("growth-chart-tapped")
        }
    }

    /** Both sets of curves with their steps, and weights after the WHO's curves end. */
    private fun capture(mode: ThemeMode, name: String) {
        val kim = addChild(
            ChildDetails(LocalDate.of(2012, 1, 10), Gender.NEUTRAL, "Kim", referenceSex = ReferenceSex.BOTH),
        )
        listOf(
            Triple(LocalDate.of(2012, 7, 10), 67.0, 7.8),
            Triple(LocalDate.of(2013, 7, 12), 82.0, 11.0),
            Triple(LocalDate.of(2015, 2, 1), 97.5, 14.8),
            Triple(LocalDate.of(2017, 6, 20), 112.0, 20.1),
            Triple(LocalDate.of(2020, 3, 3), 129.5, 27.5),
            Triple(LocalDate.of(2023, 9, 14), 150.0, 41.0),
        ).forEach { (date, height, weight) -> app.addMeasurement(kim.id, date, height = height, weight = weight) }

        start(mode) { scenario ->
            compose.waitFor(app.chart(Quantity.HEIGHT, AgeRange.NINETEEN_YEARS, values = 6))
            scenario.save("growth-chart-both-height-$name")
            compose.onNode(hasText(app.getString(R.string.growth_weight)) and isSelectable()).performClick()
            compose.waitFor(app.chart(Quantity.WEIGHT, AgeRange.NINETEEN_YEARS, values = 6))
            scenario.save("growth-chart-both-weight-$name")
        }
    }

    private fun addChild(details: ChildDetails): ChildEntity = runBlocking { app.container.children.create(details) }

    private fun start(mode: ThemeMode, test: (ActivityScenario<MainActivity>) -> Unit) {
        runBlocking { app.container.appearanceStore.setThemeMode(mode) }
        compose.launchApp().use { scenario ->
            compose.waitForWardrobe()
            compose.onNode(hasText(app.getString(R.string.nav_growth)) and hasClickAction()).performClick()
            test(scenario)
        }
    }

    private fun ActivityScenario<MainActivity>.draw(then: (Bitmap) -> Unit = {}) {
        compose.waitForIdle()
        onActivity { activity ->
            val view = activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            then(bitmap)
        }
    }

    private fun ActivityScenario<MainActivity>.save(name: String) = draw { bitmap ->
        val dir = File("build/outputs/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
