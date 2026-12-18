package io.github.kebasaa.littlewardrobes.ui.inventory.essentials

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.inventory.recordSize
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
 * The essentials in both themes and with the largest text, in app/build/outputs/screenshots/ (the
 * CI's "screenshots" artifact), as in ui/inventory/InventoryScreenshotTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-notnight-xhdpi")
class EssentialsScreenshotTest {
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

        compose.launchApp().use { scenario ->
            compose.waitFor(hasText(app.getString(R.string.inventory_essentials)) and hasClickAction()).performClick()
            compose.waitFor(hasText(app.getString(R.string.essentials_empty_text)))
            scenario.save("essentials-empty-$name")

            app.addClothes(child, "clothing.sleepsuit_footed", have = 4, want = 6)
            app.addEssential(child, "essential.towel", have = 1, want = 3, note = "Soft ones, please")
            app.addEssential(child, "essential.washcloth", have = 8, want = 8)
            app.addEssential(child, "essential.night_light", have = 0, want = 1)
            app.addEssential(child, "essential.bottle", have = 6, want = 6)
            app.addEssential(child, "essential.stroller", have = 1, want = 1)
            compose.waitFor(hasText("1/3"))
            compose.waitFor(hasText(app.getString(R.string.inventory_needed_button, 5)))
            scenario.save("essentials-$name")

            compose.waitFor(hasText(app.getString(R.string.inventory_needed_button, 5))).performClick()
            compose.waitFor(hasContentDescription(app.getString(R.string.navigate_back)))
            scenario.save("still-needed-essentials-$name")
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
