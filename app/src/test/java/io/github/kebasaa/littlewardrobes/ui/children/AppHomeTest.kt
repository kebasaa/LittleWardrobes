package io.github.kebasaa.littlewardrobes.ui.children

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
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
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntryDetails
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.inventory.recordSize
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancyEntry
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The start of the app without a child and on the list of them, and what follows from there. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class AppHomeTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    /** Of the bottom bar, which a child and a pregnancy have. */
    private fun tab(@StringRes label: Int): SemanticsMatcher = hasText(text(label)) and isSelectable()

    private fun avatarOf(label: String): SemanticsMatcher =
        hasContentDescription(text(R.string.child_switcher_description, label))

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun start(test: (ActivityScenario<MainActivity>) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use(test)
    }

    private fun ActivityScenario<MainActivity>.pressBack() {
        onActivity { it.onBackPressedDispatcher.onBackPressed() }
    }

    @Test
    fun withoutAChildTheWelcomeLeadsToCreatingOne() = start { scenario ->
        compose.waitFor(hasText(text(R.string.children_welcome_title))).assertIsDisplayed()
        assertNotShown(button(R.string.nav_wardrobe))

        // Neither a name nor a photo, a weight or a length: only the date of birth and the gender.
        compose.onNode(button(R.string.children_add)).performClick()
        compose.waitFor(button(R.string.child_form_birth_date)).performClick()
        compose.waitFor(hasText("Today, ", substring = true)).performClick()
        compose.onNode(button(R.string.child_form_ok)).performClick()
        compose.waitFor(hasText(text(R.string.child_label_girl)) and isSelectable()).performScrollTo().performClick()
        compose.onNode(button(R.string.child_form_save)).performScrollTo().performClick()

        compose.waitForWardrobe().assertIsSelected()
        compose.waitFor(avatarOf("Girl, born today")).assertIsDisplayed()
        val child = runBlocking { app.container.children.children.first() }.single()
        assertNull(child.name)
        assertNull(child.photoAssetId)
        assertNull(child.birthWeightG)
        assertNull(child.birthLengthCm)
        assertEquals(LocalDate.now(), child.birthDate)

        // Back leads to the list that there is now, not to the welcome again.
        scenario.pressBack()
        compose.waitFor(hasText(text(R.string.app_name))).assertIsDisplayed()
        assertNotShown(hasText(text(R.string.children_welcome_title)))
    }

    @Test
    fun theFormSaysWhatIsMissing() = start {
        compose.waitFor(button(R.string.children_add)).performClick()
        compose.waitFor(button(R.string.child_form_save)).performScrollTo().performClick()

        compose.waitFor(hasText(text(R.string.child_form_birth_date_missing)))
        compose.waitFor(hasText(text(R.string.child_form_gender_missing)))
        assertEquals(0, runBlocking { app.container.children.children.first() }.size)
    }

    @Test
    fun unsavedInputSurvivesARotation() = start { scenario ->
        compose.waitFor(button(R.string.children_add)).performClick()
        compose.waitFor(hasText(text(R.string.child_form_name)) and hasSetTextAction()).performTextInput("Anna")
        compose.onNode(hasText(text(R.string.child_label_girl)) and isSelectable()).performScrollTo().performClick()

        scenario.recreate()

        compose.waitFor(hasSetTextAction() and hasText("Anna"))
        compose.onNode(hasText(text(R.string.child_label_girl)) and isSelectable()).assertIsSelected()
    }

    @Test
    fun theListIsTheStartWithOneChildToo() {
        app.addChild("Anna")
        start { scenario ->
            compose.waitFor(hasText(text(R.string.app_name))).assertIsDisplayed()
            compose.waitFor(button(R.string.start_add)).assertIsDisplayed()
            assertNotShown(tab(R.string.nav_wardrobe))

            compose.onNode(hasText("Anna") and hasClickAction()).performClick()
            compose.waitForWardrobe().assertIsSelected()
            compose.waitFor(avatarOf("Anna")).assertIsDisplayed()

            // Another section first leads back to the wardrobe.
            compose.onNode(tab(R.string.nav_growth)).performClick()
            compose.waitFor(tab(R.string.nav_growth) and isSelected())
            scenario.pressBack()
            compose.waitFor(tab(R.string.nav_wardrobe) and isSelected())
            scenario.pressBack()
            compose.waitFor(hasText(text(R.string.app_name))).assertIsDisplayed()
        }
    }

    /** One button below the cards, which asks whether it is a child or a pregnancy. */
    @Test
    fun anotherChildOrAPregnancyIsAddedInTheList() {
        app.addChild("Anna")
        start { scenario ->
            compose.addOnStart(R.string.children_add)
            compose.waitFor(button(R.string.child_form_save))
            scenario.pressBack()
            compose.waitFor(hasText("Anna") and hasClickAction()).assertIsDisplayed()

            compose.addOnStart(R.string.pregnancy_add)
            compose.waitFor(button(R.string.pregnancy_save))
            scenario.pressBack()
            compose.waitFor(hasText("Anna") and hasClickAction()).assertIsDisplayed()
        }
    }

    /** WP-12.2: the card says what is still to get in the size now, and shows it with the next one. */
    @Test
    fun theCardSaysWhatIsStillToGet() {
        val anna = app.addChild("Anna")
        app.recordSize(anna.id, "eu68")
        app.addClothes(anna.id, "clothing.sleepsuit_footed", have = 4, want = 6)
        val ben = app.addChild("Ben")
        app.recordSize(ben.id, "eu68")
        app.addClothes(ben.id, "clothing.sleepsuit_footed", have = 6, want = 6)
        start {
            val toGet = app.resources.getQuantityString(R.plurals.start_to_get, 2, 2, "68")
            compose.waitFor(hasText("Anna") and hasText(toGet) and hasClickAction()).assertIsDisplayed()
            val nothing = text(R.string.start_all_there, "68")
            compose.waitFor(hasText("Ben") and hasText(nothing) and hasClickAction()).assertIsDisplayed()
        }
    }

    @Test
    fun theCardOfAPregnancySaysWhenTheNextCheckupIs() {
        val id = app.addPregnancy()
        val date = LocalDate.now().plusDays(9)
        app.addPregnancyEntry(id, PregnancyEntryDetails(date, PregnancyEntryKind.CHECKUP))
        start {
            val next = text(R.string.start_next_checkup, formatDate(date))
            compose.waitFor(hasText("Baby") and hasText(next) and hasClickAction()).assertIsDisplayed()
        }
    }

    /** NAV-02: one below the other over the whole width, and then the button. */
    @Test
    fun theButtonIsBelowTheCardsOfTheChildren() {
        app.addChild("Anna")
        app.addChild("Ben")
        start {
            val ben = compose.waitFor(hasText("Ben") and hasClickAction()).getUnclippedBoundsInRoot()
            val anna = compose.onNode(hasText("Anna") and hasClickAction()).getUnclippedBoundsInRoot()
            val add = compose.onNode(button(R.string.start_add)).getUnclippedBoundsInRoot()
            listOf(anna to ben, ben to add).forEach { (above, below) ->
                assertTrue("$above, $below", above.bottom <= below.top)
                assertEquals(above.left, below.left)
                assertEquals(above.right, below.right)
            }
        }
    }

    @Test
    fun severalChildrenOpenTheSelection() {
        app.addChild("Anna")
        val ben = app.addChild("Ben")
        // Also if one of them was open the last time.
        runBlocking { app.container.profiles.select(ProfileKey(ProfileKind.CHILD, ben.id)) }
        start {
            compose.waitFor(hasText(text(R.string.app_name))).assertIsDisplayed()
            assertNotShown(tab(R.string.nav_wardrobe))

            compose.waitFor(hasText("Anna") and hasClickAction()).performClick()

            compose.waitForWardrobe().assertIsSelected()
            compose.waitFor(avatarOf("Anna")).assertIsDisplayed()
        }
    }

    @Test
    fun theSwitcherChangesTheChildAndStaysOnTheSection() {
        app.addChild("Anna")
        app.addChild("Ben")
        start {
            compose.waitFor(hasText("Anna") and hasClickAction()).performClick()
            compose.waitForWardrobe()
            compose.onNode(button(R.string.nav_growth)).performClick()

            compose.waitFor(avatarOf("Anna")).performClick()
            compose.waitFor(hasText("Anna") and isSelectable()).assertIsSelected()
            compose.onNode(hasText("Ben") and isSelectable()).performClick()

            compose.waitFor(avatarOf("Ben")).assertIsDisplayed()
            compose.onNode(button(R.string.nav_growth)).assertIsSelected()
        }
    }

    /** PREG-01: nothing has to be filled in, and the app is then at home on the pregnancy (B11). */
    @Test
    fun theWelcomeLeadsToAPregnancyToo() = start {
        compose.waitFor(button(R.string.pregnancy_add)).performScrollTo().performClick()
        compose.waitFor(button(R.string.pregnancy_save)).performScrollTo().performClick()

        compose.waitFor(hasText(text(R.string.pregnancy_empty_title))).assertIsDisplayed()
        compose.waitFor(avatarOf("Baby")).assertIsDisplayed()
        compose.onNode(tab(R.string.nav_timeline)).assertIsSelected()
    }

    /** On its timeline (PREG-10); the other tabs are in PregnancyTabsTest. */
    @Test
    fun theListLeadsToTheOnlyPregnancy() {
        app.addPregnancy()
        start {
            compose.waitFor(hasText(text(R.string.app_name))).assertIsDisplayed()
            compose.waitFor(hasText("Baby") and hasClickAction()).performClick()

            compose.waitFor(hasText(text(R.string.pregnancy_empty_title))).assertIsDisplayed()
            compose.waitFor(avatarOf("Baby")).assertIsDisplayed()
            compose.onNode(tab(R.string.nav_timeline)).assertIsSelected()
        }
    }

    @Test
    fun aChildAndAPregnancyOpenTheSelection() {
        app.addChild("Anna")
        app.addPregnancy(PregnancyDetails(babyCount = 2))
        start {
            compose.waitFor(hasText(text(R.string.app_name))).assertIsDisplayed()
            compose.waitFor(hasText("Anna") and hasClickAction()).assertIsDisplayed()

            compose.onNode(hasText("Baby 1 and Baby 2") and hasClickAction()).performClick()

            compose.waitFor(avatarOf("Baby 1 and Baby 2")).assertIsDisplayed()
            // The page reads its entries itself, after the bar above it is there.
            compose.waitFor(hasText(text(R.string.pregnancy_empty_title))).assertIsDisplayed()
        }
    }

    /** As in the list, from wherever the parents are. */
    @Test
    fun aFamilyWithOneChildAddsAPregnancyInTheSwitcher() {
        app.addChild("Anna")
        start {
            compose.openOnlyProfile()
            compose.waitFor(avatarOf("Anna")).performClick()
            compose.waitFor(button(R.string.pregnancy_add)).performClick()
            compose.waitFor(button(R.string.pregnancy_save)).performScrollTo().performClick()

            compose.waitFor(hasText(text(R.string.pregnancy_empty_title))).assertIsDisplayed()
            compose.waitFor(avatarOf("Baby")).assertIsDisplayed()
        }
    }

    /** The sections of the other kind are left, for the one on which the profile opens. */
    @Test
    fun theSwitcherLeadsFromAChildToAPregnancyAndBack() {
        app.addChild("Anna")
        app.addPregnancy()
        start {
            compose.waitFor(hasText("Anna") and hasClickAction()).performClick()
            compose.waitForWardrobe()
            compose.onNode(button(R.string.nav_growth)).performClick()

            compose.waitFor(avatarOf("Anna")).performClick()
            compose.waitFor(hasText("Baby") and isSelectable()).performClick()
            compose.waitFor(hasText(text(R.string.pregnancy_empty_title))).assertIsDisplayed()
            compose.onNode(tab(R.string.nav_timeline)).assertIsSelected()

            compose.waitFor(avatarOf("Baby")).performClick()
            compose.waitFor(hasText("Anna") and isSelectable()).performClick()
            compose.waitFor(tab(R.string.nav_wardrobe) and isSelected())
            compose.waitFor(avatarOf("Anna")).assertIsDisplayed()
        }
    }

    /** E.g. the other parent archives the child, and the sync brings the change. */
    @Test
    fun ifTheCurrentChildDisappearsTheStartScreensTakeOver() {
        val anna = app.addChild("Anna")
        start {
            compose.openOnlyProfile()
            runBlocking { app.container.children.archive(anna.id) }
            compose.waitFor(hasText(text(R.string.children_welcome_title)))
            compose.waitFor(button(R.string.children_manage)).assertIsDisplayed()

            runBlocking { app.container.children.unarchive(anna.id) }
            compose.waitFor(hasText("Anna") and hasClickAction()).assertIsDisplayed()
            assertNotShown(hasText(text(R.string.children_welcome_title)))
        }
    }

    @Test
    fun aChildCanBeArchivedAndRestored() {
        app.addChild("Anna")
        start {
            compose.openOnlyProfile()
            compose.waitFor(avatarOf("Anna")).performClick()
            compose.waitFor(button(R.string.children_manage)).performClick()
            compose.waitFor(hasText("Anna") and hasClickAction()).performClick()
            compose.waitFor(button(R.string.child_archive)).performScrollTo().performClick()
            compose.waitFor(button(R.string.child_archive_confirm)).performClick()

            val restore = hasContentDescription(text(R.string.children_restore_description, "Anna"))
            compose.waitFor(restore).performClick()
            compose.waitFor(hasText("Anna") and hasClickAction()).assertIsDisplayed()
            assertNotShown(restore)
        }
    }
}
