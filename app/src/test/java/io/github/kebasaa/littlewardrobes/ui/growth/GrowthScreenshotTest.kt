package io.github.kebasaa.littlewardrobes.ui.growth

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.growth.charts.AgeRange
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
 * The Growth tab and its forms in both themes and with the largest text, in
 * app/build/outputs/screenshots/ (the CI's "screenshots" artifact), as in
 * ui/inventory/InventoryScreenshotTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w411dp-h891dp-notnight-xhdpi")
class GrowthScreenshotTest {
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

    @Test
    fun withoutAnything() {
        runBlocking { app.container.appearanceStore.setThemeMode(ThemeMode.LIGHT) }
        app.addChild("Anna")
        start { scenario ->
            compose.waitFor(hasText(app.getString(R.string.growth_empty_title)))
            scenario.save("growth-empty-light")
        }
    }

    private fun start(test: (ActivityScenario<MainActivity>) -> Unit) {
        compose.launchApp().use { scenario ->
            compose.waitForWardrobe()
            compose.onNode(hasText(app.getString(R.string.nav_growth)) and hasClickAction()).performClick()
            test(scenario)
        }
    }

    private fun capture(mode: ThemeMode, name: String) {
        runBlocking { app.container.appearanceStore.setThemeMode(mode) }
        val child = app.addChildWithBirthWeight("Anna", lengthCm = 50.5).id
        val photos = listOf(app.addPhoto("aa"), app.addPhoto("bb"))
        app.addMeasurement(child, LocalDate.of(2025, 2, 12), height = 54.0, weight = 4.3, head = 37.5)
        app.addMeasurement(child, LocalDate.of(2025, 5, 14), height = 62.5, weight = 6.4, note = "At the check-up")
        app.addMeasurement(child, LocalDate.of(2025, 8, 3), height = 68.5, weight = 7.95, photos = photos)
        app.addMeasurement(child, LocalDate.of(2025, 11, 20), height = 73.0)
        app.addSize(child, LocalDate.of(2025, 5, 20), "eu62")
        app.addSize(child, LocalDate.of(2025, 11, 20), "eu74")

        start { scenario ->
            compose.waitFor(app.chart(Quantity.HEIGHT, AgeRange.ONE_YEAR, values = 5))
            scenario.save("growth-$name")
            compose.scrollTo(hasText(app.getString(R.string.growth_value_kg, "3.4"), substring = true))
            scenario.save("growth-list-$name")

            compose.onNode(hasText(app.getString(R.string.growth_add_measurement)) and hasClickAction()).performClick()
            compose.waitFor(hasText(app.getString(R.string.growth_height)) and hasSetTextAction())
                .performTextInput("67.5")
            // With the question about the number.
            compose.waitFor(hasText(app.getString(R.string.growth_value_cm, "67.5"), substring = true))
            scenario.save("measurement-form-$name")
            goBack()

            compose.scrollToAndClick(hasText(app.getString(R.string.growth_size_new)) and hasClickAction())
            compose.waitFor(hasText(app.getString(R.string.growth_size_choose)))
            scenario.save("size-form-$name")
            goBack()

            compose.scrollToAndClick(hasText(app.getString(R.string.growth_size)) and hasClickAction())
            compose.waitFor(hasText(app.getString(R.string.growth_sizes_title)))
            compose.waitFor(hasText(app.getString(R.string.inventory_size_heading, "62", "1–3 months")))
            scenario.save("clothing-sizes-$name")
        }
    }

    private fun goBack() {
        compose.onNode(hasContentDescription(app.getString(R.string.navigate_back))).performClick()
    }

    private fun ActivityScenario<MainActivity>.save(name: String) {
        compose.waitForIdle()
        onActivity { activity ->
            val view = activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val dir = File("build/outputs/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
