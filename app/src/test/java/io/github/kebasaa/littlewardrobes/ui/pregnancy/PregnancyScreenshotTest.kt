package io.github.kebasaa.littlewardrobes.ui.pregnancy

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.DueDateBasis
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.repo.BabyValues
import io.github.kebasaa.littlewardrobes.data.repo.NewMedia
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntryDetails
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.growth.addPhoto
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.growth.scrollToAndClick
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
 * The pregnancy screens in both themes and with the largest text, in app/build/outputs/screenshots/
 * (the CI's "screenshots" artifact), as in ui/milestones/MilestonesScreenshotTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w411dp-h891dp-notnight-xhdpi")
class PregnancyScreenshotTest {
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
        app.addPregnancy()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitFor(hasText(app.getString(R.string.pregnancy_empty_title)))
            scenario.save("pregnancy-empty-light")
        }
    }

    @Test
    fun welcome() {
        runBlocking { app.container.appearanceStore.setThemeMode(ThemeMode.LIGHT) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitFor(hasText(app.getString(R.string.pregnancy_add)))
            scenario.save("pregnancy-welcome-light")
        }
    }

    /** Settings > Pregnancies. */
    @Test
    fun settings() {
        runBlocking { app.container.appearanceStore.setThemeMode(ThemeMode.LIGHT) }
        addTwins()
        val closed = app.addPregnancy()
        runBlocking { app.container.pregnancies.close(closed) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitFor(hasContentDescription(app.getString(R.string.more_options))).performClick()
            compose.waitFor(hasText(app.getString(R.string.menu_settings)) and hasClickAction()).performClick()
            compose.waitFor(hasText(app.getString(R.string.pregnancy_settings_records)) and hasClickAction())
                .performScrollTo()
            scenario.save("pregnancy-settings-light")
        }
    }

    private fun addTwins() {
        val today = LocalDate.now()
        val id = app.addPregnancy(
            PregnancyDetails(
                dueDate = today.plusDays(109),
                dueDateBasis = DueDateBasis.LAST_PERIOD,
                babyCount = 2,
                names = listOf(null, "Mia"),
            ),
        )
        app.addPregnancyEntry(
            id,
            PregnancyEntryDetails(today.minusDays(60), PregnancyEntryKind.ULTRASOUND, title = "First scan"),
            listOf(
                NewMedia(app.addPhoto("aa"), MediaRole.PICTURE, "Both at once"),
                NewMedia(app.addPhoto("bb"), MediaRole.PICTURE),
                NewMedia(app.addPhoto("cc"), MediaRole.REPORT, "Report"),
            ),
        )
        app.addPregnancyEntry(
            id,
            PregnancyEntryDetails(
                date = today.minusDays(3),
                kind = PregnancyEntryKind.CHECKUP,
                provider = "Dr Weber",
                notes = "Next appointment in four weeks",
                motherWeightKg = 64.2,
                bloodPressureSystolic = 118,
                bloodPressureDiastolic = 76,
                babies = mapOf(
                    1 to BabyValues(heartRateBpm = 148, position = "head down"),
                    2 to BabyValues(heartRateBpm = 152, estimatedWeightG = 640),
                ),
            ),
        )
    }

    private fun capture(mode: ThemeMode, name: String) {
        runBlocking { app.container.appearanceStore.setThemeMode(mode) }
        app.addChild("Anna")
        addTwins()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitFor(hasText("Baby 1 and Mia"))
            compose.waitFor(hasText("Estimate: 24 weeks + 3 days"))
            scenario.save("pregnancy-selection-$name")

            compose.onNode(hasText("Baby 1 and Mia") and hasClickAction()).performScrollTo().performClick()
            compose.waitFor(hasContentDescription(app.getString(R.string.pregnancy_edit)))
            scenario.save("pregnancy-$name")
            val photoOfMia = hasText(app.getString(R.string.pregnancy_photo_of, "Mia")) and hasClickAction()
            val scan = isSelectable() and hasContentDescription("Both at once", substring = true)
            compose.onNode(photoOfMia).performClick()
            compose.waitFor(scan)
            scenario.save("pregnancy-photos-$name")
            compose.onNode(scan).performClick()
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(scan).fetchSemanticsNodes().isEmpty() }
            compose.scrollTo(hasText("First scan"))
            scenario.save("pregnancy-entries-$name")

            compose.scrollToAndClick(hasText("Dr Weber", substring = true))
            compose.waitFor(hasText(app.getString(R.string.pregnancy_entry_edit)))
            scenario.save("pregnancy-entry-form-$name")
            compose.waitFor(hasText(app.getString(R.string.pregnancy_mother)) and hasClickAction()).performScrollTo()
            scenario.save("pregnancy-entry-values-$name")
            goBack()

            compose.scrollToAndClick(hasText("First scan"))
            compose.waitFor(hasText(app.getString(R.string.pregnancy_entry_edit)))
            compose.waitForIdle()
            compose.waitFor(hasContentDescription(app.getString(R.string.media_picture_position, 1, 3)))
                .performScrollTo()
            scenario.save("pregnancy-entry-pictures-$name")
            goBack()

            compose.waitFor(hasContentDescription(app.getString(R.string.pregnancy_edit))).performClick()
            compose.waitFor(hasText(app.getString(R.string.pregnancy_babies)))
            scenario.save("pregnancy-form-$name")

            compose.waitFor(hasText(app.getString(R.string.pregnancy_close)) and hasClickAction())
                .performScrollTo()
                .performClick()
            compose.waitFor(hasText(app.getString(R.string.pregnancy_close_text)))
            scenario.save("pregnancy-close-$name")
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
            val canvas = Canvas(bitmap)
            view.draw(canvas)
            // A sheet or dialog is a window of its own, in the middle of the screen.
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
