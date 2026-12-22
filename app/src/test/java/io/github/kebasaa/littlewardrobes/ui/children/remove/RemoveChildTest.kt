package io.github.kebasaa.littlewardrobes.ui.children.remove

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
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

/** "Remove child" in the overflow menu of the open profile (CHD-10). What it deletes is in ErasureRepositoryTest. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class RemoveChildTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun profile(label: String): SemanticsMatcher = hasText(label) and hasClickAction()

    private fun question(label: String): SemanticsMatcher = hasText(text(R.string.child_remove_question, label))

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun waitUntilGone(matcher: SemanticsMatcher) {
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun open(label: String) {
        compose.waitFor(profile(label)).performClick()
        compose.waitForWardrobe()
    }

    private fun askToRemove(label: String) {
        compose.waitFor(hasContentDescription(text(R.string.more_options))).performClick()
        compose.waitFor(button(R.string.menu_remove_child)).performClick()
        compose.waitFor(question(label)).assertIsDisplayed()
    }

    private fun confirm() {
        compose.waitFor(button(R.string.child_remove_confirm)).performClick()
    }

    private fun children(): List<ChildEntity> = runBlocking { app.container.children.children.first() }

    private fun storedChild(id: String): ChildEntity? =
        runBlocking { app.container.database.childDao().findById(id) }

    private fun storedPregnancy(id: String): PregnancyEntity? =
        runBlocking { app.container.database.pregnancyDao().findById(id) }

    @Test
    fun theOpenChildIsDeletedAfterAWarning() {
        val anna = app.addChild("Anna").id
        val line = app.addClothes(anna, "clothing.sleepsuit_footed", have = 4, want = 6).id
        compose.launchApp().use {
            askToRemove("Anna")
            compose.waitFor(hasText(text(R.string.child_remove_text))).assertIsDisplayed()
            compose.waitFor(hasText(text(R.string.child_remove_text_final))).assertIsDisplayed()
            // There is no pregnancy to speak of.
            assertNotShown(hasText(text(R.string.child_remove_text_pregnancy)))
            confirm()

            compose.waitFor(hasText(text(R.string.children_welcome_title))).assertIsDisplayed()
            // Not even among the archived ones.
            assertNotShown(button(R.string.children_manage))
            assertNull(storedChild(anna))
            assertNull(runBlocking { app.container.database.inventoryLineDao().findById(line) })
        }
    }

    @Test
    fun cancellingChangesNothing() {
        val anna = app.addChild("Anna")
        compose.launchApp().use {
            askToRemove("Anna")
            compose.onNode(button(R.string.child_form_cancel)).performClick()
            assertNotShown(question("Anna"))
            compose.waitForWardrobe().assertIsDisplayed()
            assertEquals(anna, storedChild(anna.id))
        }
    }

    @Test
    fun theListShowsWhoIsLeft() {
        val anna = app.addChild("Anna").id
        val ben = app.addChild("Ben").id
        app.addPregnancy()
        compose.launchApp().use {
            open("Ben")
            askToRemove("Ben")
            confirm()

            compose.waitFor(hasText(text(R.string.pregnancy_select_title))).assertIsDisplayed()
            waitUntilGone(profile("Ben"))
            compose.waitFor(profile("Anna")).assertIsDisplayed()
            compose.waitFor(profile("Baby")).assertIsDisplayed()
            assertNull(storedChild(ben))
            assertEquals(listOf(anna), children().map { it.id })
        }
    }

    @Test
    fun theOpenPregnancyIsDeletedFromItsPage() {
        val anna = app.addChild("Anna").id
        val id = app.addPregnancy()
        compose.launchApp().use {
            open("Baby")
            askToRemove("Baby")
            compose.waitFor(hasText(text(R.string.child_remove_text_expected))).assertIsDisplayed()
            assertNotShown(hasText(text(R.string.child_remove_text_babies)))
            confirm()

            compose.waitFor(hasText(text(R.string.children_select_title))).assertIsDisplayed()
            compose.waitFor(profile("Anna")).assertIsDisplayed()
            assertNotShown(profile("Baby"))
            assertNull(storedPregnancy(id))
            assertNotNull(storedChild(anna))
        }
    }

    /** From a tab of the pregnancy, which has the top bar of the app. */
    @Test
    fun allBabiesOfAPregnancyGoTogether() {
        val id = app.addPregnancy(PregnancyDetails(babyCount = 2, names = listOf("Ben", "Mia")))
        compose.launchApp().use {
            compose.waitFor(hasText(text(R.string.nav_growth)) and isSelectable()).performClick()
            compose.waitFor(hasText(text(R.string.pregnancy_growth_empty_text)))
            askToRemove("Ben and Mia")
            compose.waitFor(hasText(text(R.string.child_remove_text_babies))).assertIsDisplayed()
            compose.onNode(button(R.string.child_form_cancel)).performClick()
            assertNotShown(question("Ben and Mia"))
            assertNotNull(storedPregnancy(id))

            askToRemove("Ben and Mia")
            confirm()
            compose.waitFor(hasText(text(R.string.children_welcome_title))).assertIsDisplayed()
            assertNull(storedPregnancy(id))
        }
    }

    /** It has to be brought back first: only an open profile can be deleted. */
    @Test
    fun anArchivedChildIsRestoredAndThenDeleted() {
        val anna = app.addChild("Anna").id
        val ben = app.addChild("Ben").id
        app.addChild("Mia")
        runBlocking { app.container.children.archive(ben) }
        compose.launchApp().use {
            compose.waitFor(button(R.string.children_manage)).performScrollTo().performClick()
            compose.waitFor(hasContentDescription(text(R.string.children_restore_description, "Ben")))
                .performScrollTo()
                .performClick()
            compose.waitFor(hasContentDescription(text(R.string.navigate_back))).performClick()
            compose.waitFor(hasText(text(R.string.children_select_title)))
            open("Ben")
            askToRemove("Ben")
            confirm()

            compose.waitFor(hasText(text(R.string.children_select_title))).assertIsDisplayed()
            waitUntilGone(profile("Ben"))
            assertNull(storedChild(ben))
            assertNotNull(storedChild(anna))
        }
    }

    private fun assertNothingToRemoveInTheMenu() {
        compose.waitFor(hasContentDescription(text(R.string.more_options))).performClick()
        compose.waitFor(button(R.string.menu_settings)).assertIsDisplayed()
        assertNotShown(hasText(text(R.string.menu_remove_child)))
    }

    @Test
    fun theListOfTheChildrenDoesNotOfferIt() {
        app.addChild("Anna")
        app.addChild("Ben")
        compose.launchApp().use {
            compose.waitFor(hasText(text(R.string.children_select_title)))
            assertNothingToRemoveInTheMenu()
        }
    }

    @Test
    fun theWelcomeDoesNotOfferIt() {
        compose.launchApp().use {
            compose.waitFor(hasText(text(R.string.children_welcome_title)))
            assertNothingToRemoveInTheMenu()
        }
    }
}
