package io.github.kebasaa.littlewardrobes.ui.children.remove

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Remove a child" in the overflow menu (CHD-10). What it deletes is in ErasureRepositoryTest. */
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

    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodes(matcher).fetchSemanticsNodes().size)
    }

    private fun openFromMenu() {
        compose.waitFor(hasContentDescription(text(R.string.more_options))).performClick()
        compose.waitFor(button(R.string.menu_remove_child)).performClick()
        compose.waitFor(hasText(text(R.string.child_remove_hint))).assertIsDisplayed()
    }

    private fun children(): List<ChildEntity> = runBlocking { app.container.children.children.first() }

    private fun stored(childId: String): ChildEntity? =
        runBlocking { app.container.database.childDao().findById(childId) }

    @Test
    fun theOnlyChildIsDeletedAfterAConfirmation() {
        val anna = app.addChild("Anna").id
        val line = app.addClothes(anna, "clothing.sleepsuit_footed", have = 4, want = 6).id
        compose.launchApp().use {
            openFromMenu()
            compose.waitFor(profile("Anna")).performClick()
            compose.waitFor(question("Anna")).assertIsDisplayed()
            compose.onNode(hasText(text(R.string.child_remove_text_final))).assertIsDisplayed()
            // There is no pregnancy to speak of.
            assertNotShown(hasText(text(R.string.child_remove_text_pregnancy)))
            compose.onNode(button(R.string.child_form_cancel)).performClick()
            assertNotShown(question("Anna"))
            assertEquals(listOf(anna), children().map { it.id })

            compose.onNode(profile("Anna")).performClick()
            compose.waitFor(button(R.string.child_remove_confirm)).performClick()

            compose.waitFor(hasText(text(R.string.children_welcome_title))).assertIsDisplayed()
            // Not even among the archived ones.
            assertNotShown(button(R.string.children_manage))
            assertNull(stored(anna))
            assertNull(runBlocking { app.container.database.inventoryLineDao().findById(line) })
        }
    }

    @Test
    fun theListShowsWhoIsLeft() {
        app.addChild("Anna")
        val ben = app.addChild("Ben").id
        app.addPregnancy()
        compose.launchApp().use {
            compose.waitFor(profile("Ben")).performClick()
            compose.waitForWardrobe()
            openFromMenu()
            compose.waitFor(profile("Baby")).assertIsDisplayed()
            compose.waitFor(profile("Ben")).performClick()
            compose.waitFor(button(R.string.child_remove_confirm)).performClick()

            compose.waitFor(hasText(text(R.string.pregnancy_select_title))).assertIsDisplayed()
            compose.waitFor(profile("Anna")).assertIsDisplayed()
            compose.waitFor(profile("Baby")).assertIsDisplayed()
            assertNotShown(profile("Ben"))
            assertNull(stored(ben))
        }
    }

    @Test
    fun anArchivedChildCanBeDeletedToo() {
        app.addChild("Anna")
        val ben = app.addChild("Ben").id
        runBlocking { app.container.children.archive(ben) }
        compose.launchApp().use {
            openFromMenu()
            compose.waitFor(hasText(text(R.string.children_archived)))
            compose.onNode(profile("Ben")).performScrollTo().performClick()
            compose.waitFor(button(R.string.child_remove_confirm)).performClick()

            compose.waitFor(hasText(text(R.string.children_select_title))).assertIsDisplayed()
            assertNull(stored(ben))
            assertEquals(listOf("Anna"), children().map { it.name })
        }
    }

    @Test
    fun aPregnancyIsDeletedFromItsPage() {
        val id = app.addPregnancy()
        compose.launchApp().use {
            openFromMenu()
            compose.waitFor(profile("Baby")).performClick()
            compose.waitFor(hasText(text(R.string.child_remove_text_expected))).assertIsDisplayed()
            compose.onNode(button(R.string.child_remove_confirm)).performClick()

            compose.waitFor(hasText(text(R.string.children_welcome_title))).assertIsDisplayed()
            assertNull(runBlocking { app.container.database.pregnancyDao().findById(id) })
        }
    }
}
