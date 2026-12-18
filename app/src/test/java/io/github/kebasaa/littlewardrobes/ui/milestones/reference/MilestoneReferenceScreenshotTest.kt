package io.github.kebasaa.littlewardrobes.ui.milestones.reference

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.data.repo.ChildDetails
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.milestones.addMilestone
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
 * The typical ages in both themes and with the largest text, in app/build/outputs/screenshots/ (the
 * CI's "screenshots" artifact), as in ui/milestones/MilestonesScreenshotTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w411dp-h891dp-notnight-xhdpi")
class MilestoneReferenceScreenshotTest {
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

    /** A child of 13 months: a date in the range, an approximate age across its edge, two sources without one. */
    private fun capture(mode: ThemeMode, name: String) {
        runBlocking { app.container.appearanceStore.setThemeMode(mode) }
        val birth = LocalDate.now().minusDays(400)
        val kim = runBlocking {
            app.container.children.create(ChildDetails(birthDate = birth, gender = Gender.NEUTRAL, name = "Kim"))
        }.id
        app.addMilestone(kim, "gross.sit_alone", Achieved.AtAge(9))
        app.addMilestone(kim, "gross.crawl", Achieved.OnDate(birth.plusDays(290)))
        app.addMilestone(kim, "fine.pincer_grip", Achieved.AtAge(9, 10))

        compose.launchApp().use { scenario ->
            compose.waitForWardrobe()
            compose.onNode(hasText(app.getString(R.string.nav_milestones)) and hasClickAction()).performClick()
            compose.waitFor(hasText(app.getString(R.string.milestones_typical_around)) and hasClickAction())
                .performClick()
            compose.waitFor(hasText(app.getString(R.string.milestones_typical_around_intro)))
            scenario.save("milestones-around-$name")

            listOf(
                Triple("sitting without", "Sitting without support", "approximate"),
                Triple("hands and", "Crawling on hands and knees", "date"),
                Triple("pincer", "Pincer grip", "no-range"),
            ).forEach { (query, milestone, label) ->
                compose.waitFor(hasSetTextAction()).performTextReplacement(query)
                compose.waitFor(hasText(milestone) and hasClickAction()).performClick()
                compose.waitFor(hasText(app.getString(R.string.milestones_typical_title)))
                // The end of the typical ages, so that as much as possible of them is in the picture.
                compose.waitFor(hasText(app.getString(R.string.milestones_typical_about_sources)) and hasClickAction())
                    .performScrollTo()
                scenario.save("milestone-typical-$label-$name")
                compose.onNode(hasContentDescription(app.getString(R.string.navigate_back))).performClick()
                compose.waitFor(hasSetTextAction() and hasText(query))
            }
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
