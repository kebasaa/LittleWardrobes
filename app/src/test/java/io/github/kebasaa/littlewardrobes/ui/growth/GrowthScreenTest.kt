package io.github.kebasaa.littlewardrobes.ui.growth

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.repo.ChildDetails
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementDetails
import io.github.kebasaa.littlewardrobes.data.repo.details
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Growth tab with its forms, in the app. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class GrowthScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private val day = LocalDate.of(2025, 8, 3)

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun cm(number: String) = text(R.string.growth_value_cm, number)

    private fun kg(number: String) = text(R.string.growth_value_kg, number)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun field(@StringRes label: Int): SemanticsMatcher = hasText(text(label)) and hasSetTextAction()

    private fun saved(childId: String): List<MeasurementDetails> = runBlocking {
        app.container.measurements.measurements(childId).first().map { it.details }
    }

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    /** Starts the app with its only child and opens the Growth tab. */
    private fun start(test: (ActivityScenario<MainActivity>) -> Unit) {
        compose.launchApp().use { scenario ->
            compose.waitForWardrobe()
            compose.onNode(button(R.string.nav_growth)).performClick()
            // Below the chart, if there is one.
            compose.scrollTo(hasText(text(R.string.growth_size)))
            test(scenario)
        }
    }

    /** With the "+" of the bottom bar. */
    private fun addMeasurement() {
        compose.waitFor(hasContentDescription(text(R.string.add_description, "Anna"))).performClick()
        compose.waitFor(button(R.string.add_measurement)).performSemanticsAction(SemanticsActions.OnClick)
    }

    /** The clothing size on its card; the tag is not read out. */
    private fun sizeCard(primary: String, secondary: String): SemanticsMatcher =
        hasText(text(R.string.growth_size)) and
            hasContentDescription(text(R.string.inventory_size_heading, primary, secondary))

    private fun save() {
        compose.waitFor(button(R.string.growth_save)).performScrollTo().performClick()
    }

    @Test
    fun aMeasurementIsAddedWithACommaOrAPoint() {
        val anna = app.addChild("Anna").id
        start {
            compose.waitFor(hasText(text(R.string.growth_empty_title))).assertIsDisplayed()
            compose.onNode(button(R.string.growth_add_measurement)).performClick()
            compose.waitFor(field(R.string.growth_height)).performTextInput("68,5")
            compose.onNode(field(R.string.growth_weight)).performScrollTo().performTextInput("7.9")
            save()

            compose.scrollTo(hasText("${cm("68.5")} · ${kg("7.9")}")).assertIsDisplayed()
            assertEquals(listOf(MeasurementDetails(LocalDate.now(), heightCm = 68.5, weightKg = 7.9)), saved(anna))
        }
    }

    @Test
    fun withoutAnyValueNothingIsSaved() {
        val anna = app.addChild("Anna").id
        start {
            compose.waitFor(button(R.string.growth_add_measurement)).performClick()
            compose.waitFor(field(R.string.growth_note)).performScrollTo().performTextInput("at home")
            save()

            compose.waitFor(hasText(text(R.string.growth_values_missing)))
            assertEquals(emptyList<MeasurementDetails>(), saved(anna))
        }
    }

    /** The question is about the typing, and the number can be saved all the same. */
    @Test
    fun anUnlikelyNumberIsAskedAboutButSaved() {
        val anna = app.addChild("Anna").id
        app.addMeasurement(anna, day, height = 72.0)
        start {
            addMeasurement()
            compose.waitFor(field(R.string.growth_height)).performTextInput("62")
            compose.waitFor(hasText(text(R.string.growth_check_less, cm("62"), cm("72"), formatDate(day))))
            save()

            compose.scrollTo(hasText(cm("62"))).assertIsDisplayed()
            assertEquals(listOf(62.0, 72.0), saved(anna).map { it.heightCm })
        }
    }

    @Test
    fun unsavedInputAndPhotosSurviveARotation() {
        val anna = app.addChild("Anna").id
        app.addMeasurement(anna, day, height = 68.5, photos = listOf(app.addPhoto("aa"), app.addPhoto("bb")))
        start { scenario ->
            compose.scrollToAndClick(hasText(cm("68.5")))
            compose.waitFor(field(R.string.growth_weight)).performScrollTo().performTextInput("7,9")
            compose.waitFor(hasContentDescription(text(R.string.media_picture_position, 2, 2))).performClick()
            compose.waitFor(hasContentDescription(text(R.string.media_remove))).performClick()
            compose.waitFor(hasContentDescription(text(R.string.media_close))).performClick()
            val bringBack = app.resources.getQuantityString(R.plurals.growth_pictures_back, 1, 1)
            compose.waitFor(hasText(bringBack))

            scenario.recreate()

            compose.waitFor(field(R.string.growth_weight) and hasText("7,9"))
            compose.waitFor(hasText(bringBack))
            compose.waitFor(hasContentDescription(text(R.string.media_picture_position, 1, 1)))
            save()
            compose.scrollTo(hasText("${cm("68.5")} · ${kg("7.9")}"))
            val entry = runBlocking { app.container.measurements.history(anna).first() }.single()
            assertEquals(listOf("aa"), entry.media.map { it.asset.sha256 })
        }
    }

    @Test
    fun aMeasurementIsChangedRemovedAndBroughtBack() {
        val anna = app.addChild("Anna").id
        app.addMeasurement(anna, day, height = 68.5, note = "standing")
        start {
            compose.scrollToAndClick(hasText(cm("68.5")))
            compose.waitFor(field(R.string.growth_height)).performTextReplacement("69")
            save()
            compose.scrollToAndClick(hasText(cm("69")))
            compose.waitFor(button(R.string.growth_remove_measurement)).performScrollTo().performClick()

            compose.waitFor(hasText(text(R.string.growth_measurement_removed))).assertIsDisplayed()
            compose.waitFor(hasText(text(R.string.growth_empty_title)))
            assertEquals(emptyList<MeasurementDetails>(), saved(anna))

            compose.waitFor(button(R.string.growth_undo)).performClick()
            compose.scrollTo(hasText(cm("69"))).assertIsDisplayed()
            assertEquals(listOf(MeasurementDetails(day, heightCm = 69.0, note = "standing")), saved(anna))
        }
    }

    /** GRO-01: it belongs to the profile, so that is what opens. */
    @Test
    fun theBirthWeightIsTheFirstEntryAndOpensTheProfile() {
        app.addChildWithBirthWeight("Anna")
        start {
            assertNotShown(hasText(text(R.string.growth_empty_title)))
            compose.scrollToAndClick(hasText(kg("3.4")))
            compose.waitFor(hasText(text(R.string.child_form_title_edit))).assertIsDisplayed()
        }
    }

    @Test
    fun theBirthLengthAndWeightAreOneEntryAfterTheMeasurements() {
        val anna = app.addChildWithBirthWeight("Anna", lengthCm = 50.5).id
        app.addMeasurement(anna, day, height = 68.5)
        start {
            val atBirth = text(R.string.growth_at_birth)
            val birthDay = text(R.string.growth_date_age, formatDate(LocalDate.of(2025, 1, 10)), atBirth)
            compose.scrollTo(hasText("${cm("50.5")} · ${kg("3.4")}") and hasText(birthDay)).assertIsDisplayed()
            compose.scrollTo(hasText(cm("68.5")) and hasClickAction())
            // They are not stored as a measurement.
            assertEquals(listOf(68.5), saved(anna).map { it.heightCm })
        }
    }

    @Test
    fun aBirthLengthAloneIsEnoughForTheHistory() {
        runBlocking {
            app.container.children.create(
                ChildDetails(birthDate = LocalDate.of(2025, 1, 10), gender = Gender.GIRL, birthLengthCm = 49.0),
            )
        }
        start {
            compose.scrollTo(hasText(cm("49")) and hasClickAction()).assertIsDisplayed()
            assertNotShown(hasText(text(R.string.growth_empty_title)))
        }
    }

    @Test
    fun theTabFollowsTheCurrentChild() {
        val anna = app.addChild("Anna").id
        val ben = app.addChild("Ben").id
        app.addMeasurement(anna, day, height = 68.5)
        app.addMeasurement(ben, day, height = 94.0)
        compose.launchApp().use {
            compose.waitFor(hasText("Anna") and hasClickAction()).performClick()
            compose.waitForWardrobe()
            compose.onNode(button(R.string.nav_growth)).performClick()
            compose.scrollTo(hasText(cm("68.5")))

            compose.waitFor(hasContentDescription(text(R.string.child_switcher_description, "Anna"))).performClick()
            compose.waitFor(hasText("Ben") and isSelectable()).performClick()

            compose.scrollTo(hasText(cm("94"))).assertIsDisplayed()
            assertNotShown(hasText(cm("68.5")))
        }
    }

    /** GRO-06: the wardrobe opens on the size just recorded. */
    @Test
    fun aNewSizeReachesTheWardrobe() {
        val anna = app.addChild("Anna").id
        app.addSize(anna, LocalDate.now(), "eu68")
        start {
            compose.waitFor(sizeCard("68", "3–6 months")).performClick()
            compose.waitFor(button(R.string.growth_size_new)).performClick()
            compose.waitFor(size("74", "6–9 months")).performClick()
            save()

            // Both are in the history.
            compose.waitFor(hasText(text(R.string.inventory_size_heading, "74", "6–9 months"))).assertIsDisplayed()
            compose.waitFor(hasText(text(R.string.inventory_size_heading, "68", "3–6 months"))).assertIsDisplayed()
            compose.onNode(hasContentDescription(text(R.string.navigate_back))).performClick()
            compose.waitFor(sizeCard("74", "6–9 months")).assertIsDisplayed()

            compose.waitForWardrobe().performClick()
            compose.waitFor(size("74", "6–9 months") and isSelected()).assertIsDisplayed()
        }
    }

    /** Without a size the card leads to the form at once. */
    @Test
    fun theFirstSizeIsRecordedFromItsCard() {
        app.addChild("Anna")
        start {
            compose.waitFor(hasText(text(R.string.growth_size_none)) and hasClickAction()).performClick()
            compose.waitFor(hasText(text(R.string.growth_size_form_new))).assertIsDisplayed()
        }
    }

    /** Also if the parents looked at another size in the wardrobe before, but not while they do. */
    @Test
    fun aNewSizeWinsOverAnEarlierTapWhenTheWardrobeIsOpenedAgain() {
        val anna = app.addChild("Anna").id
        app.addSize(anna, LocalDate.now(), "eu68")
        start {
            compose.waitForWardrobe().performClick()
            compose.waitFor(size("80", "9–12 months")).performClick()
            compose.waitFor(size("80", "9–12 months") and isSelected())

            // As from the other phone. The card knows it at once, the clothes shown stay.
            app.addSize(anna, LocalDate.now(), "eu74")
            compose.waitFor(hasText(text(R.string.prediction_now, "74"), substring = true)).assertIsDisplayed()
            compose.waitForIdle()
            compose.onNode(size("80", "9–12 months") and isSelected()).assertExists()

            compose.onNode(button(R.string.nav_growth)).performClick()
            compose.waitFor(hasText(text(R.string.growth_size)))
            compose.waitForWardrobe().performClick()
            compose.waitFor(size("74", "6–9 months") and isSelected()).assertIsDisplayed()
        }
    }

    @Test
    fun aSizeIsRemovedAndBroughtBack() {
        val anna = app.addChild("Anna").id
        app.addSize(anna, day, "eu62")
        app.addSize(anna, day.plusMonths(2), "eu68")
        val newer = hasText(text(R.string.inventory_size_heading, "68", "3–6 months"))
        start {
            compose.waitFor(sizeCard("68", "3–6 months")).performClick()
            compose.waitFor(hasText(text(R.string.inventory_size_heading, "62", "1–3 months")))
            compose.waitFor(newer).performClick()
            compose.waitFor(button(R.string.growth_size_remove)).performScrollTo().performClick()

            compose.waitFor(hasText(text(R.string.growth_size_removed))).assertIsDisplayed()
            assertNotShown(newer)
            compose.waitFor(button(R.string.growth_undo)).performClick()
            compose.waitFor(newer).assertIsDisplayed()
        }
    }

    private fun size(primary: String, secondary: String): SemanticsMatcher =
        // In the wardrobe it also says what is needed and whether it is the size in use now.
        hasContentDescription(text(R.string.inventory_size_description, primary, secondary), substring = true)
}
