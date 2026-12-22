package io.github.kebasaa.littlewardrobes.ui.pregnancy

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.repo.BabyValues
import io.github.kebasaa.littlewardrobes.data.repo.NewMedia
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntry
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntryDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.growth.addPhoto
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.growth.scrollToAndClick
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The page of a pregnancy and its forms, from adding an entry to closing and reopening the record. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // Real pictures.
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class PregnancyScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun field(@StringRes label: Int): SemanticsMatcher = hasText(text(label)) and hasSetTextAction()

    /** To choose as the profile photo. The tabs of the app are selectable too, but have no description. */
    private val choosablePhoto =
        isSelectable() and SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)

    /** The header above the tabs, which says the name of the current profile. */
    private fun header(name: String): SemanticsMatcher =
        hasContentDescription(text(R.string.child_switcher_description, name))

    /** The "+" in the bottom bar, for an entry of this [kind]. */
    private fun addEntry(@StringRes kind: Int) {
        compose.waitFor(hasContentDescription(text(R.string.add_description, "Baby"))).performClick()
        compose.waitFor(button(kind)).performScrollTo().performClick()
    }

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun start(test: (ActivityScenario<MainActivity>) -> Unit) {
        compose.launchApp().use(test)
    }

    private fun entries(id: String): List<PregnancyEntry> =
        runBlocking { app.container.pregnancies.entries(id).first() }

    /** The profile as the start screen, the switcher and the page show it. */
    private fun profile(): PregnancyProfile =
        runBlocking { app.container.profiles.state.first() }.profiles.filterIsInstance<PregnancyProfile>().single()

    /** Opens the photo picker with the button [add] and chooses a photo in [color]. */
    private fun ActivityScenario<MainActivity>.choosePhoto(@StringRes add: Int, color: Int) {
        compose.waitFor(button(add)).performScrollTo().performClick()
        compose.waitFor(button(R.string.media_choose)).performClick()
        compose.waitForIdle()
        val uri = Uri.parse("content://photos/$color")
        val photo = ByteArrayOutputStream()
        Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
            .compress(Bitmap.CompressFormat.PNG, 100, photo)
        shadowOf(app.contentResolver).registerInputStream(uri, ByteArrayInputStream(photo.toByteArray()))
        onActivity { activity ->
            val request = shadowOf(activity).nextStartedActivityForResult
            shadowOf(activity).receiveResult(request.intent, Activity.RESULT_OK, Intent().setData(uri))
        }
    }

    private fun save() {
        compose.waitFor(button(R.string.pregnancy_save)).performScrollTo().performClick()
    }

    /** Saves an entry and waits for the page. The form has some of the same texts, so it must be gone. */
    private fun saveEntry() {
        save()
        compose.waitFor(hasText(text(R.string.pregnancy_entries)))
        compose.waitForIdle()
    }

    /** "Done when" of WP-5.3 (CHD-08, PREG-14). */
    @Test
    fun anUltrasoundImageCanBeChosenAsTheProfilePhotoButNotAReport() {
        val id = app.addPregnancy()
        start { scenario ->
            compose.scrollTo(button(R.string.pregnancy_entry_add))
            // Nothing to choose yet, so no button.
            assertNotShown(button(R.string.pregnancy_photo_choose))
            compose.onNode(button(R.string.pregnancy_entry_add)).performClick()
            compose.waitFor(button(R.string.pregnancy_kind_ultrasound)).performClick()
            scenario.choosePhoto(R.string.media_add_picture, color = 0xFF336699.toInt())
            compose.waitFor(hasContentDescription(text(R.string.media_picture_position, 1, 1)))
            compose.waitFor(field(R.string.pregnancy_caption)).performScrollTo().performTextInput("Waving")
            saveEntry()

            compose.scrollTo(hasText(text(R.string.pregnancy_kind_ultrasound))).assertIsDisplayed()
            val ultrasound = entries(id).single()
            assertEquals(PregnancyEntryKind.ULTRASOUND, ultrasound.details.kind)
            assertEquals(listOf("Waving"), ultrasound.media.map { it.caption })
            val image = ultrasound.media.single().asset
            assertNull(profile().picture)

            // A report on the same day, so later than the image.
            addEntry(R.string.pregnancy_kind_checkup)
            scenario.choosePhoto(R.string.media_add_report, color = 0xFFFFFFFF.toInt())
            compose.waitFor(hasContentDescription(text(R.string.media_report_position, 1, 1)))
            saveEntry()

            compose.scrollTo(hasText(text(R.string.pregnancy_kind_checkup)))
            assertEquals(listOf(MediaRole.PICTURE, MediaRole.REPORT), entries(id).flatMap { it.media }.map { it.role })
            assertNull(profile().picture)

            compose.scrollTo(button(R.string.pregnancy_photo_choose)).performClick()
            val date = formatDate(ultrasound.details.date)
            compose.waitFor(isSelectable() and hasContentDescription(text(R.string.pregnancy_with_date, "Waving", date)))
                .assertIsNotSelected()
            // The report is not offered.
            assertEquals(1, compose.onAllNodes(choosablePhoto).fetchSemanticsNodes().size)
            compose.onNode(choosablePhoto).performClick()
            compose.waitFor(button(R.string.pregnancy_photo_change))
            assertNotShown(choosablePhoto)
            assertEquals(image, profile().picture)

            compose.onNode(button(R.string.pregnancy_photo_change)).performClick()
            compose.waitFor(choosablePhoto).assertIsSelected()
            compose.onNode(button(R.string.child_photo_remove)).performClick()
            compose.waitFor(button(R.string.pregnancy_photo_choose))
            assertNull(profile().picture)
        }
    }

    @Test
    fun eachTwinHasItsOwnPhoto() {
        val id = app.addPregnancy(PregnancyDetails(babyCount = 2, names = listOf(null, "Mia")))
        val scan = app.addPhoto("aa")
        app.addPregnancyEntry(
            id,
            PregnancyEntryDetails(LocalDate.of(2026, 11, 3), PregnancyEntryKind.ULTRASOUND),
            listOf(NewMedia(scan, MediaRole.PICTURE)),
        )
        start {
            compose.waitFor(hasText(text(R.string.pregnancy_photo_of, "Baby 1")) and hasClickAction())
            compose.onNode(hasText(text(R.string.pregnancy_photo_of, "Mia")) and hasClickAction()).performClick()
            compose.waitFor(choosablePhoto).performClick()
            assertNotShown(choosablePhoto)
            compose.waitUntil(timeoutMillis = 10_000) { profile().picture != null }
            assertEquals(listOf(null, scan), profile().babies.map { it.photo?.id })
        }
    }

    /** PREG-05, PREG-06: the values are folded, and each baby has its own. */
    @Test
    fun valuesAreEnteredForTheMotherAndEachBaby() {
        val id = app.addPregnancy(PregnancyDetails(babyCount = 2, names = listOf(null, "Mia")))
        start {
            compose.scrollTo(button(R.string.pregnancy_entry_add)).performClick()
            compose.waitFor(button(R.string.pregnancy_mother))
            assertNotShown(field(R.string.pregnancy_weight))

            compose.onNode(button(R.string.pregnancy_mother)).performScrollTo().performClick()
            compose.waitFor(field(R.string.pregnancy_weight)).performScrollTo().performTextInput("64200")
            compose.onNode(hasText("Mia") and hasClickAction()).performScrollTo().performClick()
            compose.waitFor(field(R.string.pregnancy_heart_rate)).performScrollTo().performTextInput("152")
            save()

            // Grams for kilograms: a typing error. The text says nothing about the value itself.
            compose.waitFor(hasText(text(R.string.pregnancy_number_check, "kg")))
            assertEquals(0, entries(id).size)
            compose.onNode(field(R.string.pregnancy_weight)).performScrollTo().performTextReplacement("64,2")
            saveEntry()

            compose.scrollTo(hasText("Mother: Weight 64.2\u00A0kg")).assertIsDisplayed()
            compose.onNode(hasText("Mia: Heart rate 152\u00A0bpm")).assertIsDisplayed()
            val details = entries(id).single().details
            assertEquals(64.2, details.motherWeightKg!!, 0.0)
            assertEquals(mapOf(2 to BabyValues(heartRateBpm = 152)), details.babies)
        }
    }

    @Test
    fun everyEntryHasTheAgeOnItsDateAndACorrectedDueDateChangesAll() {
        val today = LocalDate.now()
        val details = PregnancyDetails(dueDate = today.plusDays(109), names = listOf(null))
        val id = app.addPregnancy(details)
        app.addPregnancyEntry(id, PregnancyEntryDetails(today.minusDays(7), PregnancyEntryKind.CHECKUP))
        start {
            compose.waitFor(hasText("Estimate: 24 weeks + 3 days")).assertIsDisplayed()
            compose.scrollTo(hasText("Estimate: 23 weeks + 3 days")).assertIsDisplayed()

            runBlocking {
                app.container.pregnancies.update(id, details, details.copy(dueDate = today.plusDays(107)))
            }
            compose.waitFor(hasText("Estimate: 24 weeks + 5 days"))
            compose.scrollTo(hasText("Estimate: 23 weeks + 5 days")).assertIsDisplayed()
        }
    }

    /** A Swiss phone counts the running week, until the parents choose otherwise in Settings. */
    @Test
    @Config(qualifiers = "en-rCH-w411dp-h891dp-xhdpi")
    fun theWeeksAreCountedAsInTheCountryOrAsChosen() {
        app.addPregnancy(PregnancyDetails(dueDate = LocalDate.now().plusDays(109)))
        start {
            compose.waitFor(hasText("Estimate: week 25 (24 + 3)")).assertIsDisplayed()

            compose.onNode(hasContentDescription(text(R.string.more_options))).performClick()
            compose.waitFor(button(R.string.menu_settings)).performClick()
            compose.waitFor(button(R.string.pregnancy_count_current)).performScrollTo().assertIsSelected()
            compose.onNode(button(R.string.pregnancy_count_completed)).performScrollTo().performClick()
            compose.onNode(hasContentDescription(text(R.string.navigate_back))).performClick()

            compose.waitFor(hasText("Estimate: 24 weeks + 3 days")).assertIsDisplayed()
        }
    }

    @Test
    fun anEntryIsRemovedAndBroughtBack() {
        val id = app.addPregnancy()
        app.addPregnancyEntry(
            id,
            PregnancyEntryDetails(LocalDate.of(2026, 11, 3), PregnancyEntryKind.OTHER, title = "First kicks"),
        )
        start {
            compose.scrollToAndClick(hasText("First kicks"))
            compose.waitFor(button(R.string.pregnancy_entry_remove)).performScrollTo().performClick()
            compose.waitFor(hasText(text(R.string.pregnancy_entry_removed))).assertIsDisplayed()
            compose.waitFor(hasText(text(R.string.pregnancy_empty_title)))
            assertEquals(0, entries(id).size)

            compose.waitFor(button(R.string.growth_undo)).performClick()
            compose.scrollTo(hasText("First kicks")).assertIsDisplayed()
        }
    }

    @Test
    fun theNumberOfBabiesAndANameAreChanged() {
        app.addPregnancy()
        start {
            compose.waitFor(hasContentDescription(text(R.string.pregnancy_edit))).performClick()
            compose.waitFor(hasContentDescription(text(R.string.pregnancy_babies_more)))
                .performScrollTo()
                .performClick()
            compose.waitFor(hasText(text(R.string.pregnancy_name_of, 2)) and hasSetTextAction())
                .performScrollTo()
                .performTextInput("Mia")
            save()
            compose.waitFor(header("Baby 1 and Mia")).assertIsDisplayed()

            compose.onNode(hasContentDescription(text(R.string.pregnancy_edit))).performClick()
            // Minus asks which one, also if it was tapped by mistake.
            compose.waitFor(hasContentDescription(text(R.string.pregnancy_babies_less)))
                .performScrollTo()
                .performClick()
            compose.waitFor(hasText(text(R.string.pregnancy_babies_choose))).assertIsDisplayed()
            compose.onNode(button(R.string.pregnancy_cancel)).performClick()
            assertNotShown(hasText(text(R.string.pregnancy_babies_choose)))
            assertNotShown(hasText(text(R.string.pregnancy_babies_kept)))

            // Baby 1 of 2 is set aside, and Mia stays Mia.
            compose.onNode(hasContentDescription(text(R.string.pregnancy_babies_less)))
                .performScrollTo()
                .performClick()
            compose.waitFor(hasText("Baby 1") and hasClickAction()).performClick()
            assertNotShown(hasText(text(R.string.pregnancy_babies_choose)))
            compose.waitFor(hasText(text(R.string.pregnancy_babies_kept)))
            // There is no baby less than one.
            compose.onNode(hasContentDescription(text(R.string.pregnancy_babies_less))).assertIsNotEnabled()
            save()
            compose.waitFor(header("Mia")).assertIsDisplayed()
            assertEquals(listOf(2), profile().babyNumbers)
        }
    }

    /** PREG-01: girl, boy or unknown, when the pregnancy is added and whenever it is edited. */
    @Test
    fun theGenderIsChosenAndChangedLater() {
        start {
            compose.waitFor(button(R.string.pregnancy_add)).performScrollTo().performClick()
            compose.waitFor(button(R.string.pregnancy_gender_unknown)).performScrollTo().assertIsSelected()
            compose.onNode(button(R.string.child_label_girl)).performScrollTo().performClick()
            compose.waitFor(button(R.string.child_label_girl) and isSelected())
            compose.onNode(button(R.string.pregnancy_gender_unknown)).assertIsNotSelected()
            save()
            compose.waitFor(hasText(text(R.string.pregnancy_empty_title)))
            assertEquals(Gender.GIRL, profile().gender)

            compose.waitFor(hasContentDescription(text(R.string.pregnancy_edit))).performClick()
            compose.waitFor(button(R.string.child_label_girl) and isSelected())
            compose.onNode(button(R.string.child_label_boy)).performScrollTo().performClick()
            save()
            compose.waitFor(hasText(text(R.string.pregnancy_empty_title)))
            compose.waitUntil(timeoutMillis = 10_000) { profile().gender == Gender.BOY }
        }
    }

    /**
     * PREG-11: closed without a date, a note or a question. The app goes on with the child, and the
     * record is in Settings, where it can be opened again.
     */
    @Test
    fun aRecordIsClosedAndReopened() {
        app.addChild("Anna")
        app.addPregnancy()
        start {
            compose.waitFor(hasText("Baby") and hasClickAction()).performClick()
            compose.waitFor(hasContentDescription(text(R.string.pregnancy_edit))).performClick()
            compose.waitFor(button(R.string.pregnancy_close)).performScrollTo().performClick()
            compose.waitFor(button(R.string.pregnancy_close_confirm)).performScrollTo().performClick()

            // Of Anna: the tab of the pregnancy is not selected on its page.
            compose.waitFor(hasText(text(R.string.nav_wardrobe)) and isSelectable() and isSelected())
            val closed = runBlocking { app.container.pregnancies.notOngoing.first() }.single().pregnancy
            assertEquals(PregnancyStatus.CLOSED, closed.status)
            assertNull(closed.endDate)

            compose.onNode(hasContentDescription(text(R.string.more_options))).performClick()
            compose.waitFor(button(R.string.menu_settings)).performClick()
            compose.waitFor(button(R.string.pregnancy_settings_records)).performScrollTo().performClick()
            compose.waitFor(hasText(text(R.string.pregnancy_closed)) and hasClickAction()).performClick()
            compose.waitFor(button(R.string.pregnancy_reopen)).performClick()
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodes(button(R.string.pregnancy_reopen)).fetchSemanticsNodes().isEmpty()
            }
            assertEquals(1, runBlocking { app.container.pregnancies.ongoing.first() }.size)
        }
    }
}
