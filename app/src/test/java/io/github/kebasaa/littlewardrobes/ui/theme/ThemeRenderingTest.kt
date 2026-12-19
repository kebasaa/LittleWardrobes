package io.github.kebasaa.littlewardrobes.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The background that the app really draws in each theme mode (Robolectric native graphics): Light and
 * Dark whatever the phone says, System default following the phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class ThemeRenderingTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    @Test
    @Config(qualifiers = "+notnight")
    fun lightOnALightPhone() = checkBackground(ThemeMode.LIGHT, LightColors.background)

    @Test
    @Config(qualifiers = "+night")
    fun lightOnADarkPhone() = checkBackground(ThemeMode.LIGHT, LightColors.background)

    @Test
    @Config(qualifiers = "+notnight")
    fun darkOnALightPhone() = checkBackground(ThemeMode.DARK, DarkColors.background)

    @Test
    @Config(qualifiers = "+notnight")
    fun systemDefaultOnALightPhone() = checkBackground(ThemeMode.SYSTEM, LightColors.background)

    @Test
    @Config(qualifiers = "+night")
    fun systemDefaultOnADarkPhone() = checkBackground(ThemeMode.SYSTEM, DarkColors.background)

    private fun checkBackground(mode: ThemeMode, expected: Color) {
        runBlocking { app.container.appearanceStore.setThemeMode(mode) }
        // The background of the wardrobe, not of the list.
        app.addChild("Anna")
        compose.launchApp().use { scenario ->
            compose.waitForWardrobe()
            compose.waitForIdle()
            scenario.onActivity { activity ->
                val view = activity.window.decorView
                val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                view.draw(Canvas(bitmap))
                // The left edge, halfway down: the main section's background, between the bars.
                assertColor(expected, bitmap.getPixel(4, bitmap.height / 2))
            }
        }
    }

    private fun assertColor(expected: Color, actual: Int) {
        val e = expected.toArgb()
        val close = listOf(16, 8, 0).all { shift -> abs((e shr shift and 0xFF) - (actual shr shift and 0xFF)) <= 3 }
        assertTrue("expected #%06X, drawn #%06X".format(e and 0xFFFFFF, actual and 0xFFFFFF), close)
    }
}
