package io.github.kebasaa.littlewardrobes.ui.pregnancy.birth

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.notifications.PhotoReminderNotification
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.growth.addMeasurement
import io.github.kebasaa.littlewardrobes.ui.growth.addSize
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.growth.scrollToAndClick
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** From a pregnancy to the child, in the app: the birth, the reminder of it, and linking afterwards. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class BirthScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private val today = LocalDate.now()

    private val twins = PregnancyDetails(babyCount = 2, names = listOf(null, "Mia"))

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun field(@StringRes label: Int): SemanticsMatcher = hasText(text(label)) and hasSetTextAction()

    private fun reminder(names: String): SemanticsMatcher = hasText(text(R.string.birth_reminder_title, names))

    private fun switchOf(name: String): SemanticsMatcher = hasText(name) and isToggleable()

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun waitUntilGone(matcher: SemanticsMatcher) {
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun start(test: (ActivityScenario<MainActivity>) -> Unit) {
        compose.launchApp().use(test)
    }

    private fun goBack() {
        compose.waitFor(hasContentDescription(text(R.string.navigate_back))).performClick()
    }

    private fun children(): List<ChildEntity> = runBlocking { app.container.children.children.first() }

    private fun pregnancy(id: String): PregnancyProfile =
        runBlocking { checkNotNull(app.container.pregnancies.pregnancy(id).first()) }

    private fun clothes(childId: String): List<InventoryLineDetails> =
        runBlocking { app.container.inventory.lines(childId, InventoryKind.CLOTHING).first() }

    private fun chooseToday() {
        compose.waitFor(button(R.string.child_form_birth_date)).performScrollTo().performClick()
        // A part of the calendar can be out of sight.
        compose.waitFor(hasText("Today, ", substring = true)).performSemanticsAction(SemanticsActions.OnClick)
        compose.onNode(button(R.string.pregnancy_ok)).performClick()
        waitUntilGone(button(R.string.pregnancy_ok))
    }

    private fun save() {
        compose.waitFor(button(R.string.pregnancy_save)).performScrollTo().performClick()
    }

    private fun openProfileOf(name: String) {
        compose.waitForWardrobe()
        compose.waitFor(hasContentDescription(text(R.string.child_switcher_description, name))).performClick()
        compose.waitFor(button(R.string.children_manage)).performClick()
        compose.waitFor(hasText(name) and hasClickAction()).performClick()
    }

    /** "Done when" of WP-5.4: the same profile, and the wardrobe is as it was prepared. */
    @Test
    fun theBabyIsBornWithItsWardrobe() {
        val id = app.addPregnancy()
        val baby = FixedIds.expectedBaby(id, 1)
        app.addClothes(baby, "clothing.sleepsuit_footed", have = 4, want = 6, sizeKey = "eu56")
        val prepared = clothes(baby)
        start { scenario ->
            compose.scrollToAndClick(button(R.string.birth_card))
            compose.waitFor(hasText(text(R.string.birth_hint))).assertIsDisplayed()
            // The only baby has no switch.
            assertNotShown(isToggleable())
            compose.waitFor(field(R.string.pregnancy_name)).performScrollTo().performTextInput("Mia")
            scenario.recreate()
            compose.waitFor(field(R.string.pregnancy_name) and hasText("Mia"))

            // Only the date is needed, and it is never suggested.
            save()
            compose.waitFor(hasText(text(R.string.child_form_birth_date_missing)))
            assertEquals(emptyList<ChildEntity>(), children())

            chooseToday()
            compose.waitFor(hasText(text(R.string.child_label_girl)) and isSelectable())
                .performScrollTo()
                .performClick()
            compose.waitFor(field(R.string.child_form_birth_weight)).performScrollTo().performTextInput("3400")
            save()

            compose.waitForWardrobe()
            compose.waitFor(hasContentDescription(text(R.string.child_switcher_description, "Mia"))).assertIsDisplayed()
            val child = children().single()
            assertEquals(baby, child.id)
            assertEquals(today, child.birthDate)
            assertEquals(Gender.GIRL, child.gender)
            assertEquals(3400, child.birthWeightG)
            assertNull(child.birthLengthCm)
            assertEquals(prepared, clothes(baby))
            assertEquals(PregnancyStatus.BORN, pregnancy(id).pregnancy.status)
        }
    }

    /** Entering only one of them is no dead end: the other one can follow at any time. */
    @Test
    fun theBirthOfASecondBabyCanBeEnteredLater() {
        val id = app.addPregnancy(twins)
        app.addClothes(FixedIds.expectedBaby(id, 2), "clothing.sleepsuit_footed", have = 4, want = 6, sizeKey = "eu56")
        start {
            compose.scrollToAndClick(button(R.string.birth_card_several))
            compose.waitFor(hasText(text(R.string.birth_hint_several))).assertIsDisplayed()
            compose.waitFor(switchOf("Baby 1")).performScrollTo().performClick()
            compose.waitFor(switchOf("Mia")).performScrollTo().performClick()
            compose.waitFor(hasText(text(R.string.birth_none)))
            compose.onNode(button(R.string.pregnancy_save)).assertIsNotEnabled()

            compose.onNode(switchOf("Baby 1")).performScrollTo().performClick()
            compose.waitFor(hasText(text(R.string.birth_set_aside)))
            chooseToday()
            save()
            compose.waitForWardrobe()
            assertEquals(listOf(FixedIds.expectedBaby(id, 1)), children().map { it.id })

            openProfileOf("Baby")
            compose.waitFor(button(R.string.pregnancy_title)).performScrollTo().performClick()

            // Her wardrobe stays on the page of the pregnancy.
            compose.waitFor(hasText(text(R.string.pregnancy_wardrobe_of, "Mia")) and hasClickAction()).performClick()
            compose.waitFor(hasText("4 of 6")).assertIsDisplayed()
            goBack()
            val needed = app.resources.getQuantityString(R.plurals.pregnancy_wardrobe_needed, 2, 2)
            compose.waitFor(hasText(needed) and hasClickAction()).performClick()
            compose.waitFor(hasContentDescription(text(R.string.inventory_have_more, "Sleepsuit (footed)", 4)))
            goBack()

            compose.waitFor(hasContentDescription(text(R.string.pregnancy_edit))).performClick()
            compose.waitFor(button(R.string.birth_enter_another)).performScrollTo().performClick()
            compose.waitFor(field(R.string.pregnancy_name) and hasText("Mia"))
            chooseToday()
            save()
            compose.waitFor(hasContentDescription(text(R.string.child_switcher_description, "Mia")))
            assertEquals(listOf(null, "Mia"), children().map { it.name })
            assertEquals(listOf(1, 2), pregnancy(id).babyNumbers)
        }
    }

    /** Both dates are kept, but the corrected age would be of no use (GRO-07). */
    @Test
    fun aBirthFarFromTheDueDateSaysThatTheCorrectedAgeIsNotUsed() {
        app.addPregnancy(PregnancyDetails(dueDate = today.plusDays(200)))
        start {
            compose.scrollToAndClick(button(R.string.birth_card))
            compose.waitFor(hasText(text(R.string.birth_hint)))
            assertNotShown(hasText(text(R.string.birth_far_from_due_date)))
            chooseToday()
            compose.waitFor(hasText(text(R.string.birth_far_from_due_date)))
            save()
            compose.waitForWardrobe()
        }
    }

    /** With baby 1 of 2 set aside, everything on the page means baby 2. */
    @Test
    fun theWholePageMeansTheBabyThatIsCounted() {
        val both = PregnancyDetails(dueDate = today, babyCount = 2, names = listOf("Ben", "Mia"))
        val id = app.addPregnancy(both)
        val mia = FixedIds.expectedBaby(id, 2)
        app.addClothes(FixedIds.expectedBaby(id, 1), "clothing.sleepsuit_footed", have = 0, want = 5, sizeKey = "eu56")
        app.addClothes(mia, "clothing.sleepsuit_footed", have = 4, want = 6, sizeKey = "eu56")
        runBlocking {
            val onlyMia = PregnancyDetails(dueDate = today, names = listOf("Mia"), setAside = setOf(1))
            app.container.pregnancies.update(id, both, onlyMia)
        }
        start {
            compose.waitFor(reminder("Mia")).assertIsDisplayed()
            compose.onNode(button(R.string.birth_reminder_later)).performClick()
            waitUntilGone(reminder("Mia"))

            val needed = app.resources.getQuantityString(R.plurals.pregnancy_wardrobe_needed, 2, 2)
            compose.waitFor(hasText(needed)).assertIsDisplayed()
            assertNotShown(button(R.string.birth_card_several))
            compose.scrollToAndClick(button(R.string.birth_card))
            compose.waitFor(field(R.string.pregnancy_name) and hasText("Mia"))
            assertNotShown(hasText("Ben"))
            chooseToday()
            save()

            compose.waitForWardrobe()
            assertEquals(listOf(mia), children().map { it.id })
            val ben = runBlocking {
                app.container.database.childDao().observeById(FixedIds.expectedBaby(id, 1)).first()
            }
            assertNull(ben?.birthDate)
            assertNotNull(ben?.archivedAt)
        }
    }

    /** From the profile of the child back to the page of the pregnancy, and everything is still there. */
    @Test
    fun aBirthEnteredByMistakeIsUndone() {
        val id = app.addPregnancy()
        val baby = FixedIds.expectedBaby(id, 1)
        app.addClothes(baby, "clothing.sleepsuit_footed", have = 4, want = 6, sizeKey = "eu56")
        app.recordBirth(id, 1 to today)
        val prepared = clothes(baby)
        start {
            openProfileOf("Baby")
            compose.waitFor(button(R.string.birth_undo)).performScrollTo().performClick()
            compose.waitFor(hasText(text(R.string.birth_undo_text))).assertIsDisplayed()
            compose.onNode(button(R.string.pregnancy_cancel)).performClick()
            assertNotShown(hasText(text(R.string.birth_undo_text)))
            assertEquals(listOf(baby), children().map { it.id })

            compose.onNode(button(R.string.birth_undo)).performScrollTo().performClick()
            compose.waitFor(button(R.string.birth_undo_confirm)).performClick()
            compose.waitFor(button(R.string.birth_card))
            compose.waitFor(hasContentDescription(text(R.string.pregnancy_edit))).assertIsDisplayed()
            // It is the only profile again, not a screen on top of another one.
            assertNotShown(hasContentDescription(text(R.string.navigate_back)))
            assertEquals(emptyList<ChildEntity>(), children())
            assertEquals(PregnancyStatus.ONGOING, pregnancy(id).pregnancy.status)
            assertEquals(prepared, clothes(baby))
        }
    }

    /** The question names what is hidden, but only if there is any. */
    @Test
    fun theQuestionSaysWhatIsHidden() {
        val id = app.addPregnancy(twins)
        val mia = app.recordBirth(id, 1 to today.minusDays(60), 2 to today.minusDays(60)).last().id
        // Of the other child: the birth is undone for both.
        app.addMeasurement(mia, today.minusDays(30), height = 55.0)
        start {
            compose.waitFor(hasText("Baby 1") and hasClickAction()).performClick()
            openProfileOf("Baby 1")
            compose.waitFor(button(R.string.birth_undo)).performScrollTo().performClick()
            val question = text(R.string.birth_undo_text_several) + "\n\n" + text(R.string.birth_undo_records)
            compose.waitFor(hasText(question)).assertIsDisplayed()
        }
    }

    /** As after a sync with the other phone: the form stays, and back leads to no screen of the child. */
    @Test
    fun aBirthIsUndoneWhileAFormOfTheChildIsOpen() {
        val id = app.addPregnancy()
        app.recordBirth(id, 1 to today)
        app.addSize(FixedIds.expectedBaby(id, 1), today, "eu56")
        start {
            compose.waitForWardrobe()
            compose.onNode(button(R.string.nav_growth)).performClick()
            compose.waitFor(hasText(text(R.string.growth_size_since, formatDate(today)))).performClick()
            compose.waitFor(hasText(text(R.string.growth_sizes_title)))
            compose.waitFor(button(R.string.growth_size_new)).performClick()
            compose.waitFor(hasText(text(R.string.growth_size_form_new)))

            runBlocking { app.container.pregnancies.undoBirth(id) }
            compose.waitForIdle()
            compose.onNode(hasText(text(R.string.growth_size_form_new))).assertIsDisplayed()

            goBack()
            compose.waitFor(button(R.string.birth_card))
            assertNotShown(hasText(text(R.string.growth_sizes_title)))
            assertNotShown(hasContentDescription(text(R.string.navigate_back)))
        }
    }

    // The reminder

    @Test
    fun theReminderLeadsToTheFormAndDoesNotComeBackOnTheSameDay() {
        app.addPregnancy(PregnancyDetails(dueDate = today.plusDays(14)))
        start { scenario ->
            compose.waitFor(reminder("Baby")).assertIsDisplayed()
            compose.onNode(button(R.string.birth_reminder_enter)).performClick()
            compose.waitFor(hasText(text(R.string.birth_hint))).assertIsDisplayed()
            assertNotShown(reminder("Baby"))

            goBack()
            compose.waitFor(button(R.string.birth_card))
            assertNotShown(reminder("Baby"))
            scenario.recreate()
            compose.waitFor(button(R.string.birth_card))
            assertNotShown(reminder("Baby"))
        }
    }

    @Test
    fun theReminderCanBeSwitchedOff() {
        val id = app.addPregnancy(PregnancyDetails(dueDate = today.minusDays(14)))
        start {
            compose.waitFor(reminder("Baby"))
            compose.onNode(button(R.string.birth_reminder_never)).performClick()
            waitUntilGone(reminder("Baby"))
            val answers = runBlocking { app.container.birthReminderStore.answers.first { it.switchedOff.isNotEmpty() } }
            assertEquals(BirthReminderAnswers(switchedOff = setOf(id)), answers)
        }
    }

    @Test
    fun withTwoPregnanciesThereIsOneReminderAtATime() {
        app.addPregnancy(PregnancyDetails(dueDate = today, names = listOf("Mia")))
        app.addPregnancy(PregnancyDetails(dueDate = today, names = listOf("Ben")))
        start {
            compose.waitFor(reminder("Mia"))
            assertNotShown(reminder("Ben"))
            compose.onNode(button(R.string.birth_reminder_later)).performClick()
            compose.waitFor(reminder("Ben"))
            assertNotShown(reminder("Mia"))
            compose.onNode(button(R.string.birth_reminder_later)).performClick()
            waitUntilGone(reminder("Ben"))
        }
    }

    /** What is being typed comes first. The reminder waits until the form is closed. */
    @Test
    fun theReminderNeverCoversAForm() {
        val far = PregnancyDetails(dueDate = today.plusDays(100), names = listOf(null))
        val id = app.addPregnancy(far)
        start { scenario ->
            compose.waitFor(hasContentDescription(text(R.string.pregnancy_edit))).performClick()
            compose.waitFor(field(R.string.pregnancy_note)).performScrollTo().performTextInput("half a")
            // As if the other phone had corrected it meanwhile.
            runBlocking { app.container.pregnancies.update(id, far, far.copy(dueDate = today)) }
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)

            compose.waitFor(field(R.string.pregnancy_note) and hasText("half a"))
            assertNotShown(reminder("Baby"))
            goBack()
            compose.waitFor(reminder("Baby")).assertIsDisplayed()
        }
    }

    @Test
    fun thePhotoReminderComesFirst() {
        val anna = app.addChild("Anna").id
        app.addPregnancy(PregnancyDetails(dueDate = today))
        ActivityScenario.launch<MainActivity>(PhotoReminderNotification.intent(app, anna)).use {
            compose.waitFor(hasText(text(R.string.photos_form_new))).assertIsDisplayed()
            assertNotShown(reminder("Baby"))
            goBack()
            waitUntilGone(hasText(text(R.string.photos_form_new)))
            assertNotShown(reminder("Baby"))
        }
    }

    // A child who already has a profile

    /** PREG-08, and the way back. */
    @Test
    fun aPregnancyIsAddedToAChildAndUnlinked() {
        val anna = app.addChild("Anna")
        start {
            openProfileOf("Anna")
            compose.waitFor(button(R.string.birth_link_add)).performScrollTo().performClick()
            compose.waitFor(hasText(text(R.string.birth_link_hint))).assertIsDisplayed()
            // There is nothing to choose from.
            assertNotShown(hasText(text(R.string.birth_link_which)))
            save()

            val born = text(R.string.pregnancy_born_on, formatDate(checkNotNull(anna.birthDate)))
            compose.waitFor(hasContentDescription(text(R.string.pregnancy_edit)))
            compose.waitFor(hasText(born) and !hasClickAction()).assertIsDisplayed()
            // Born already, so there is nothing to enter, and no profile beside Anna.
            assertNotShown(button(R.string.birth_card))
            assertNotShown(button(R.string.birth_undo))
            val id = checkNotNull(children().single().pregnancyId)
            assertEquals(1, runBlocking { app.container.profiles.state.first() }.profiles.size)

            goBack()
            compose.waitFor(button(R.string.pregnancy_title) and hasText(born)).performScrollTo()
            compose.onNode(button(R.string.birth_unlink)).performScrollTo().performClick()
            compose.waitFor(button(R.string.birth_unlink_confirm)).performClick()
            compose.waitFor(button(R.string.birth_link_add))
            assertNull(children().single().pregnancyId)
            assertEquals(PregnancyStatus.CLOSED, pregnancy(id).pregnancy.status)
        }
    }

    /** The due date that the parents have entered for the corrected age need not be entered again. */
    @Test
    fun theNewPregnancyHasTheDueDateOfTheChild() {
        val anna = app.addChild("Anna")
        val dueDate = checkNotNull(anna.birthDate).plusWeeks(6)
        runBlocking {
            with(app.container) { writer.update(tables.children, anna.id) { it.copy(dueDate = dueDate) } }
        }
        start {
            openProfileOf("Anna")
            compose.waitFor(button(R.string.birth_link_add)).performScrollTo().performClick()
            compose.waitFor(hasText(text(R.string.birth_link_hint)))
            save()

            compose.waitFor(hasContentDescription(text(R.string.pregnancy_edit)))
            assertEquals(dueDate, pregnancy(checkNotNull(children().single().pregnancyId)).pregnancy.dueDate)
        }
    }

    /** A profile that began as a pregnancy stays with it. */
    @Test
    fun onlyWhatWasLinkedCanBeUnlinked() {
        val id = app.addPregnancy()
        app.recordBirth(id, 1 to today)
        start {
            openProfileOf("Baby")
            compose.waitFor(button(R.string.pregnancy_title)).performScrollTo()
            assertNotShown(button(R.string.birth_unlink))
            assertNotShown(button(R.string.birth_link_add))
        }
    }

    @Test
    fun aChildIsLinkedToAPregnancyThatIsThere() {
        val details = PregnancyDetails(dueDate = LocalDate.of(2025, 1, 14), names = listOf("Mia"))
        val id = app.addPregnancy(details)
        // Too long after the birth.
        app.addPregnancy(PregnancyDetails(dueDate = today.plusDays(100), names = listOf("Ben")))
        runBlocking { app.container.pregnancies.close(id) }
        val anna = app.addChild("Anna").id
        start {
            compose.waitFor(hasText("Anna") and hasClickAction()).performClick()
            openProfileOf("Anna")
            compose.waitFor(button(R.string.birth_link_add)).performScrollTo().performClick()
            compose.waitFor(hasText(text(R.string.birth_link_which))).assertIsDisplayed()
            assertNotShown(hasText("Ben"))
            compose.onNode(hasText("Mia") and isSelectable()).performClick()
            // Only for a new record.
            waitUntilGone(button(R.string.pregnancy_due_date))
            save()

            compose.waitFor(hasContentDescription(text(R.string.pregnancy_edit)))
            assertEquals(listOf(id), children().map { it.pregnancyId })
            assertEquals(anna, children().single().id)
            assertEquals(PregnancyStatus.BORN, pregnancy(id).pregnancy.status)
        }
    }
}
