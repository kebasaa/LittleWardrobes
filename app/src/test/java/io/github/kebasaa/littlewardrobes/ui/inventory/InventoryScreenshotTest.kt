package io.github.kebasaa.littlewardrobes.ui.inventory

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.growth.scrollToAndClick
import io.github.kebasaa.littlewardrobes.ui.theme.ThemeMode
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The wardrobe in both themes and with the largest text, in app/build/outputs/screenshots/ (the
 * CI's "screenshots" artifact), as in ui/theme/ThemeScreenshotTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-notnight-xhdpi")
class InventoryScreenshotTest {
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

    private fun capture(mode: ThemeMode, name: String) {
        runBlocking { app.container.appearanceStore.setThemeMode(mode) }
        val child = app.addChild("Anna").id
        app.recordSize(child, "eu68")
        app.addClothes(child, "clothing.bodysuit_short", have = 7, want = 7)
        app.addClothes(child, "clothing.bodysuit_long", have = 3, want = 7)
        app.addClothes(child, "clothing.sleepsuit_footed", have = 4, want = 6, note = "With grips, please")
        app.addClothes(child, "clothing.sleepsuit_footless", have = 0, want = 2)
        app.addClothes(child, "clothing.romper_footed", have = 1, want = 0)
        app.addClothes(child, "clothing.pramsuit", have = 0, want = 1, season = Season.WINTER)
        app.addClothes(
            child,
            "clothing.cardigan",
            have = 1,
            want = 3,
            sizeKey = "eu74",
            customName = "Grandma's cardigan",
        )

        compose.launchApp().use { scenario ->
            // With large text, the lines are below the edge of the screen.
            compose.waitFor(hasContentDescription("Size 68", substring = true))
            scenario.save("wardrobe-$name")

            // Opening a line and the other screens need the whole list in view.
            if (name == "large-text") return@use
            compose.scrollToAndClick(hasText("4/6"))
            scenario.save("wardrobe-open-line-$name")

            compose.waitFor(hasText(app.getString(R.string.inventory_season_summer))).performClick()
            compose.waitFor(hasText(app.getString(R.string.inventory_empty_title)))
            scenario.save("wardrobe-empty-$name")

            compose.scrollTo(hasText(app.getString(R.string.inventory_needed_button, 11))).performClick()
            compose.waitFor(hasContentDescription(app.getString(R.string.navigate_back)))
            scenario.save("still-needed-$name")
        }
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
