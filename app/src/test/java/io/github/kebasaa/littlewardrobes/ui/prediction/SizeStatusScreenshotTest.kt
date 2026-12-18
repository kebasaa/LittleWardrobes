package io.github.kebasaa.littlewardrobes.ui.prediction

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.growth.addMeasurement
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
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
import org.robolectric.shadows.ShadowDialog

/**
 * The status card, the marks on the sizes and the question about an outgrown size in both themes and with the
 * largest text, in app/build/outputs/screenshots/ (the CI's "screenshots" artifact), as in
 * ui/theme/ThemeScreenshotTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-notnight-xhdpi")
class SizeStatusScreenshotTest {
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
        app.addMeasurement(child, LocalDate.now(), height = 83.0)
        app.addClothes(child, "clothing.sleepsuit_footed", have = 4, want = 6, sizeKey = "eu80")
        app.addClothes(child, "clothing.sleepsuit_footed", have = 4, want = 6, sizeKey = "eu86")
        app.addClothes(child, "clothing.bodysuit_short", have = 7, want = 7, sizeKey = "eu86")
        app.addClothes(child, "clothing.bodysuit_short", have = 1, want = 7, sizeKey = "eu92")

        compose.launchApp().use { scenario ->
            compose.waitFor(hasText(app.getString(R.string.prediction_now, "86"), substring = true))
            scenario.save("size-question-$name")

            compose.waitFor(hasText(app.getString(R.string.prediction_no)))
                .performSemanticsAction(SemanticsActions.OnClick)
            scenario.save("size-estimate-$name")

            runBlocking { app.container.sizeStatus.setOverride(child, "eu92", LocalDate.now()) }
            compose.waitFor(hasText(app.getString(R.string.prediction_now_set_by_you, "92")))
            scenario.save("size-set-by-you-$name")

            compose.waitFor(hasContentDescription(app.getString(R.string.prediction_set)))
                .performSemanticsAction(SemanticsActions.OnClick)
            compose.waitFor(hasText(app.getString(R.string.prediction_set_title)))
            scenario.save("size-dialog-$name")
        }
    }

    private fun ActivityScenario<MainActivity>.save(name: String) {
        compose.waitForIdle()
        onActivity { activity ->
            val view = activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            view.draw(canvas)
            // A dialog is a window of its own, in the middle of the screen.
            val dialog = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView
            if (dialog != null) {
                canvas.translate((view.width - dialog.width) / 2f, (view.height - dialog.height) / 2f)
                dialog.draw(canvas)
            }
            val dir = File("build/outputs/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
