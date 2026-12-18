package io.github.kebasaa.littlewardrobes.ui.settings.notifications

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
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
 * Settings > Size reminders: all off, one on, and one on while Android shows no notifications. In both themes
 * and with the largest text, in app/build/outputs/screenshots/ (the CI's "screenshots" artifact).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-notnight-xhdpi")
class SizeRemindersScreenshotTest {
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
        app.addChild("Anna")
        app.addChild("Ben")

        openSettings { scenario ->
            compose.waitFor(hasText("Ben") and isToggleable()).performScrollTo()
            scenario.save("size-reminders-off-$name")

            compose.onNode(hasText("Anna") and isToggleable()).performScrollTo().performClick()
            compose.waitFor(hasContentDescription(app.getString(R.string.size_reminders_weeks_more)))
                .performScrollTo()
            scenario.save("size-reminders-on-$name")
        }
        blockSizeReminders(app)
        openSettings { scenario ->
            compose.waitFor(hasContentDescription(app.getString(R.string.size_reminders_weeks_more)))
                .performScrollTo()
            scenario.save("size-reminders-blocked-$name")
        }
    }

    private fun openSettings(test: (ActivityScenario<MainActivity>) -> Unit) {
        compose.launchApp().use { scenario ->
            // From the selection of the two children.
            compose.waitFor(hasContentDescription(app.getString(R.string.more_options))).performClick()
            compose.waitFor(hasText(app.getString(R.string.menu_settings)) and hasClickAction()).performClick()
            test(scenario)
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
