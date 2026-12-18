package io.github.kebasaa.littlewardrobes.ui.pregnancy.wardrobe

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
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.growth.scrollToAndClick
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.inventory.essentials.addEssential
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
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
 * The wardrobe before the birth in both themes and with the largest text, in
 * app/build/outputs/screenshots/ (the CI's "screenshots" artifact), as in PregnancyScreenshotTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w411dp-h891dp-notnight-xhdpi")
class BabyWardrobeScreenshotTest {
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

    /** One quiet row, until the parents start. */
    @Test
    fun notStarted() {
        runBlocking { app.container.appearanceStore.setThemeMode(ThemeMode.LIGHT) }
        app.addPregnancy(PregnancyDetails(dueDate = LocalDate.now().plusDays(109)))
        compose.launchApp().use { scenario ->
            compose.waitFor(hasText(app.getString(R.string.pregnancy_wardrobe_prepare)))
            scenario.save("baby-wardrobe-not-started-light")
        }
    }

    private fun capture(mode: ThemeMode, name: String) {
        runBlocking { app.container.appearanceStore.setThemeMode(mode) }
        val id = app.addPregnancy(
            PregnancyDetails(
                dueDate = LocalDate.now().plusDays(109),
                babyCount = 2,
                names = listOf(null, "Mia"),
            ),
        )
        val mia = FixedIds.expectedBaby(id, 2)
        app.addClothes(mia, "clothing.sleepsuit_footed", have = 4, want = 6, sizeKey = "eu56")
        app.addClothes(mia, "clothing.bodysuit_short", have = 6, want = 6, sizeKey = "eu56")
        app.addEssential(mia, "essential.hooded_towel", have = 0, want = 2)
        val wardrobe = hasText(app.getString(R.string.pregnancy_wardrobe_of, "Mia")) and hasClickAction()
        compose.launchApp().use { scenario ->
            compose.waitFor(wardrobe)
            compose.scrollTo(wardrobe)
            scenario.save("baby-wardrobe-card-$name")

            compose.scrollToAndClick(wardrobe)
            compose.waitFor(hasText("4/6"))
            scenario.save("baby-wardrobe-$name")

            compose.onNode(hasContentDescription(app.getString(R.string.pregnancy_wardrobe_options))).performClick()
            compose.waitFor(hasText(app.getString(R.string.pregnancy_wardrobe_options_hint)))
            scenario.save("baby-wardrobe-options-$name")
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
