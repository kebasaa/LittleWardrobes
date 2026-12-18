package io.github.kebasaa.littlewardrobes.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the app in each theme mode (Robolectric native graphics) and checks the background
 * actually drawn: Light and Dark whatever the phone says, System default following the phone.
 * The images land in app/build/outputs/screenshots/, which the CI offers as the "screenshots"
 * artifact (the WP-0.3 screenshots of both themes).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class ThemeScreenshotTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    @Test
    @Config(qualifiers = "+notnight")
    fun lightOnALightPhone() = renderAndCheck(ThemeMode.LIGHT, LightColors.background, "light")

    @Test
    @Config(qualifiers = "+night")
    fun lightOnADarkPhone() = renderAndCheck(ThemeMode.LIGHT, LightColors.background, null)

    @Test
    @Config(qualifiers = "+notnight")
    fun darkOnALightPhone() = renderAndCheck(ThemeMode.DARK, DarkColors.background, "dark")

    @Test
    @Config(qualifiers = "+notnight")
    fun systemDefaultOnALightPhone() = renderAndCheck(ThemeMode.SYSTEM, LightColors.background, null)

    @Test
    @Config(qualifiers = "+night")
    fun systemDefaultOnADarkPhone() = renderAndCheck(ThemeMode.SYSTEM, DarkColors.background, null)

    /** Sets [mode], starts the app and checks the background; with [name], saves screenshots. */
    private fun renderAndCheck(mode: ThemeMode, expected: Color, name: String?) {
        runBlocking { app.container.appearanceStore.setThemeMode(mode) }
        // The background of the wardrobe, not of the list.
        app.addChild("Anna")
        compose.launchApp().use { scenario ->
            compose.waitForWardrobe()
            compose.waitForIdle()
            var shell: Bitmap? = null
            scenario.onActivity { shell = it.capture() }
            // The left edge, halfway down: the main section's background, between the bars.
            val bitmap = shell!!
            assertColor(expected, bitmap.getPixel(4, bitmap.height / 2))

            if (name != null) {
                save(bitmap, "shell-$name")
                openFromOverflow(R.string.menu_settings)
                // The section appears once the stored settings are read.
                compose.waitUntil(timeoutMillis = 5_000) {
                    compose.onAllNodesWithText(app.getString(R.string.theme_dark)).fetchSemanticsNodes().isNotEmpty()
                }
                scenario.onActivity { save(it.capture(), "settings-$name") }
                compose.onNodeWithContentDescription(app.getString(R.string.navigate_back)).performClick()
                openFromOverflow(R.string.menu_about)
                scenario.onActivity { save(it.capture(), "about-$name") }
            }
        }
    }

    /** The welcome, the form and the selection, as they look in both themes. */
    @Test
    @Config(qualifiers = "+notnight")
    fun childrenScreens() {
        listOf(ThemeMode.LIGHT to "light", ThemeMode.DARK to "dark").forEach { (mode, name) ->
            runBlocking { app.container.appearanceStore.setThemeMode(mode) }
            val children = runBlocking { app.container.children.children.first() }
            runBlocking { children.forEach { app.container.children.archive(it.id) } }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val addChild = compose.waitFor(hasText(app.getString(R.string.children_add)))
                compose.waitForIdle()
                scenario.onActivity { save(it.capture(), "welcome-$name") }
                addChild.performClick()
                compose.waitFor(hasText(app.getString(R.string.child_form_save)))
                compose.waitForIdle()
                scenario.onActivity { save(it.capture(), "child-form-$name") }
            }
            app.addChild("Anna")
            app.addChild(null)
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                compose.waitFor(hasText("Anna"))
                compose.waitForIdle()
                scenario.onActivity { save(it.capture(), "selection-$name") }
            }
        }
    }

    private fun openFromOverflow(@StringRes item: Int) {
        compose.onNodeWithContentDescription(app.getString(R.string.more_options)).performClick()
        compose.onNodeWithText(app.getString(item)).performClick()
        compose.waitForIdle()
    }

    private fun MainActivity.capture(): Bitmap {
        val view = window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val dir = File("build/outputs/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun assertColor(expected: Color, actual: Int) {
        val e = expected.toArgb()
        val close = listOf(16, 8, 0).all { shift -> abs((e shr shift and 0xFF) - (actual shr shift and 0xFF)) <= 3 }
        assertTrue("expected #%06X, drawn #%06X".format(e and 0xFFFFFF, actual and 0xFFFFFF), close)
    }
}
