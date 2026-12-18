package io.github.kebasaa.littlewardrobes.ui.timeline.pregnancy

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.repo.BabyValues
import io.github.kebasaa.littlewardrobes.data.repo.NewMedia
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntryDetails
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.growth.addMeasurement
import io.github.kebasaa.littlewardrobes.ui.growth.addPhoto
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.growth.scrollToAndClick
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancyEntry
import io.github.kebasaa.littlewardrobes.ui.pregnancy.birth.recordBirth
import io.github.kebasaa.littlewardrobes.ui.theme.ThemeMode
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The pregnancy in the timeline of the child (PREG-09), in the app. The screenshots are in
 * app/build/outputs/screenshots/, as in ui/timeline/feed/TimelineScreenshotTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w411dp-h891dp-notnight-xhdpi")
class PregnancyInTimelineTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private val birth = LocalDate.of(2025, 1, 10)

    private val scan = hasText("Second scan") and hasClickAction()

    private val measurement = hasText(text(R.string.growth_value_cm, "62")) and hasClickAction()

    private val chip = hasText(text(R.string.pregnancy_title)) and
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)

    private val heading = hasText(text(R.string.pregnancy_title)) and
        SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodes(matcher).fetchSemanticsNodes().size)
    }

    private fun waitUntilGone(matcher: SemanticsMatcher) {
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    /** Ben and Mia, with a scan 109 days before the due date, and a measurement of each. */
    private fun addTwins() {
        val id = app.addPregnancy(
            PregnancyDetails(dueDate = birth.plusDays(9), babyCount = 2, names = listOf("Ben", "Mia")),
        )
        app.addPregnancyEntry(
            id,
            PregnancyEntryDetails(birth.minusDays(180), PregnancyEntryKind.CHECKUP, notes = "Both are well hidden"),
        )
        app.addPregnancyEntry(
            id,
            PregnancyEntryDetails(
                date = birth.minusDays(100),
                kind = PregnancyEntryKind.ULTRASOUND,
                title = "Second scan",
                provider = "Dr Weber",
                babies = mapOf(1 to BabyValues(heartRateBpm = 148), 2 to BabyValues(heartRateBpm = 152)),
            ),
            listOf(NewMedia(app.addPhoto("aa"), MediaRole.PICTURE)),
        )
        app.recordBirth(id, 1 to birth, 2 to birth).forEach { child ->
            app.addMeasurement(child.id, birth.plusMonths(4), height = 62.0)
        }
    }

    private fun startWith(name: String, test: (ActivityScenario<MainActivity>) -> Unit) {
        compose.launchApp().use { scenario ->
            compose.waitFor(hasText(name) and hasClickAction()).performScrollTo().performClick()
            compose.waitForWardrobe()
            compose.onNode(button(R.string.nav_timeline)).performClick()
            compose.waitFor(measurement)
            test(scenario)
        }
    }

    /** For twins, only the values of the child whose timeline it is. */
    @Test
    fun theEntriesAreInAPartOfTheirOwnWithTheGestationalAge() {
        addTwins()
        startWith("Mia") {
            compose.scrollTo(heading).assertIsDisplayed()
            compose.scrollTo(scan and hasText("Estimate: 24 weeks + 3 days") and hasText("Dr Weber"))
            compose.waitFor(scan and hasText("Mia: Heart rate 152\u00A0bpm")).assertIsDisplayed()
            assertNotShown(hasText("148", substring = true))
            // One label for the whole card, with the picture.
            compose.waitFor(scan and hasContentDescription(text(R.string.timeline_with_picture), substring = true))
            compose.scrollTo(hasText(text(R.string.pregnancy_kind_checkup)) and hasText("Both are well hidden"))
                .assertIsDisplayed()
        }
    }

    @Test
    fun theyCanBeFilteredOpenedRemovedAndBroughtBack() {
        addTwins()
        startWith("Ben") {
            compose.waitFor(chip).performScrollTo().performClick()
            waitUntilGone(measurement)
            compose.waitFor(scan).performClick()

            compose.waitFor(hasText(text(R.string.pregnancy_entry_edit)))
            compose.waitFor(button(R.string.pregnancy_entry_remove)).performScrollTo().performClick()
            compose.waitFor(hasText(text(R.string.timeline_removed))).assertIsDisplayed()
            waitUntilGone(scan)
            compose.waitFor(button(R.string.growth_undo)).performClick()
            compose.waitFor(scan).assertIsDisplayed()

            compose.waitFor(chip).performScrollTo().performClick()
            compose.waitFor(measurement).assertIsDisplayed()
        }
    }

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
        addTwins()
        startWith("Mia") { scenario ->
            compose.scrollTo(hasText("Both are well hidden"))
            scenario.save("timeline-pregnancy-$name")
            compose.waitFor(chip).performScrollTo().performClick()
            compose.waitFor(chip and isSelected())
            scenario.save("timeline-pregnancy-filtered-$name")
            compose.scrollToAndClick(scan)
            compose.waitFor(hasText(text(R.string.pregnancy_entry_edit)))
            scenario.save("timeline-pregnancy-entry-$name")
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
