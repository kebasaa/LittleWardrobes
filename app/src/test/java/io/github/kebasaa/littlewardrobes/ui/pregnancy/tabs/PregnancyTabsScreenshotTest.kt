package io.github.kebasaa.littlewardrobes.ui.pregnancy.tabs

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.repo.BabyValues
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntryDetails
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancyEntry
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
 * The sections of a pregnancy and deleting it, in both themes and with the largest text, in
 * app/build/outputs/screenshots/ (the CI's "screenshots" artifact), as in PregnancyScreenshotTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w411dp-h891dp-notnight-xhdpi")
class PregnancyTabsScreenshotTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int): String = app.getString(id)

    private fun tab(@StringRes label: Int): SemanticsMatcher = hasText(text(label)) and isSelectable()

    @Test
    fun light() = capture(ThemeMode.LIGHT, "light")

    @Test
    fun dark() = capture(ThemeMode.DARK, "dark")

    @Test
    fun largeText() {
        RuntimeEnvironment.setFontScale(2f)
        capture(ThemeMode.LIGHT, "large-text")
    }

    private fun addTwins() {
        val today = LocalDate.now()
        val id = app.addPregnancy(
            PregnancyDetails(dueDate = today.plusDays(60), babyCount = 2, names = listOf(null, "Mia")),
        )
        listOf(12 to 55, 20 to 330, 24 to 650, 28 to 1_050, 31 to 1_600).forEach { (week, value) ->
            val values = if (week == 12) {
                BabyValues(crownRumpMm = value.toDouble())
            } else {
                BabyValues(estimatedWeightG = value, femurLengthMm = week * 1.8)
            }
            app.addPregnancyEntry(
                id,
                PregnancyEntryDetails(
                    date = today.plusDays(60 - 280 + 7L * week),
                    kind = PregnancyEntryKind.ULTRASOUND,
                    babies = mapOf(1 to values),
                ),
            )
        }
        app.addClothes(FixedIds.expectedBaby(id, 1), "clothing.sleepsuit_footed", have = 4, want = 6, sizeKey = "eu56")
    }

    private fun capture(mode: ThemeMode, name: String) {
        runBlocking { app.container.appearanceStore.setThemeMode(mode) }
        addTwins()
        compose.launchApp().use { scenario ->
            compose.onNode(tab(R.string.nav_wardrobe)).performClick()
            compose.waitFor(hasText("Mia") and isSelectable())
            scenario.save("pregnancy-tab-wardrobe-$name")

            compose.onNode(tab(R.string.nav_growth)).performClick()
            compose.waitFor(hasContentDescription(text(R.string.pregnancy_estimated_weight), substring = true))
            // The curves are read from a file.
            compose.waitFor(hasText(text(R.string.pregnancy_growth_lines), substring = true))
            scenario.save("pregnancy-tab-growth-$name")

            compose.onNode(tab(R.string.nav_milestones)).performClick()
            compose.waitFor(hasText(text(R.string.pregnancy_milestones_hint)))
            scenario.save("pregnancy-tab-milestones-$name")

            compose.waitFor(hasContentDescription(text(R.string.more_options))).performClick()
            compose.waitFor(hasText(text(R.string.menu_remove_child)) and hasClickAction()).performClick()
            compose.waitFor(hasText("Baby 1 and Mia") and hasClickAction())
            scenario.save("remove-child-$name")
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
