package io.github.kebasaa.littlewardrobes.ui.milestones

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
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
 * The Milestones tab and its forms in both themes and with the largest text, in
 * app/build/outputs/screenshots/ (the CI's "screenshots" artifact), as in
 * ui/inventory/InventoryScreenshotTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w411dp-h891dp-notnight-xhdpi")
class MilestonesScreenshotTest {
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
            compose.waitFor(hasText(app.getString(R.string.milestones_hint)))
            scenario.save("milestones-empty-light")
        }
    }

    private fun start(test: (ActivityScenario<MainActivity>) -> Unit) {
        compose.launchApp().use { scenario ->
            compose.waitForWardrobe()
            compose.onNode(hasText(app.getString(R.string.nav_milestones)) and hasClickAction()).performClick()
            test(scenario)
        }
    }

    private fun capture(mode: ThemeMode, name: String) {
        runBlocking { app.container.appearanceStore.setThemeMode(mode) }
        val child = app.addChild("Anna").id
        val swing = app.addOwnMilestone("First time on a swing", MilestoneDomain.GROSS_MOTOR).id
        app.addMilestone(child, "gross.head_lift", Achieved.OnDate(LocalDate.of(2025, 2, 12)))
        app.addMilestone(child, "gross.roll_tummy_to_back", Achieved.AtAge(5), notes = "On the blue rug")
        app.addMilestone(child, "gross.sit_alone", Achieved.AtAge(6, 8))
        app.addMilestone(child, "social.first_smile", Achieved.OnDate(LocalDate.of(2025, 2, 24)))
        app.addMilestone(child, MilestoneRecordEntity.customKey(swing), Achieved.OnDate(LocalDate.of(2025, 8, 3)))

        start { scenario ->
            compose.waitFor(hasText("Lifting the head"))
            scenario.save("milestones-$name")

            compose.onNode(hasText(app.getString(R.string.milestones_recorded)) and hasClickAction()).performClick()
            compose.waitFor(hasText("First time on a swing"))
            scenario.save("milestones-recorded-$name")

            compose.onNode(hasText("First time on a swing") and hasClickAction()).performClick()
            compose.waitFor(hasText(app.getString(R.string.milestones_form_edit)))
            scenario.save("milestone-form-date-$name")

            compose.waitFor(hasText(app.getString(R.string.milestones_at_age)) and isSelectable())
                .performScrollTo()
                .performClick()
            compose.waitFor(hasText(app.getString(R.string.milestones_age_from)) and hasSetTextAction())
                .performScrollTo()
                .performTextInput("6")
            compose.waitFor(hasText("At about 6 months"))
            scenario.save("milestone-form-age-$name")
            goBack()

            compose.waitFor(hasText(app.getString(R.string.milestones_own_add)) and hasClickAction()).performClick()
            compose.waitFor(hasText(app.getString(R.string.milestones_own_title)))
            scenario.save("own-milestone-$name")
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
