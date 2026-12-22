package io.github.kebasaa.littlewardrobes.ui.inventory.essentials

import androidx.activity.compose.setContent
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.repo.InventoryPlace
import io.github.kebasaa.littlewardrobes.data.repo.ItemCategory
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.inventory.AddItemsRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.InventoryLinks
import io.github.kebasaa.littlewardrobes.ui.inventory.InventoryScreen
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.inventory.recordSize
import io.github.kebasaa.littlewardrobes.ui.theme.LittleWardrobesTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val TOWEL_KEY = "essential.towel"
private const val TOWEL = "Towels"
private const val HOODED_TOWEL = "Hooded towels"

/** The everyday essentials as the parents use them. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class EssentialsViewTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun plural(@PluralsRes id: Int, count: Int): String = app.resources.getQuantityString(id, count, count)

    private fun addAnna(): String = app.addChild("Anna").id.also { app.recordSize(it, "eu68") }

    private fun start(test: (ActivityScenario<MainActivity>) -> Unit) {
        compose.launchApp().use(test)
    }

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun tap(@StringRes label: Int, vararg args: Any) {
        compose.waitFor(hasText(text(label, *args)) and hasClickAction()).performClick()
    }

    private fun tapDescribed(@StringRes description: Int, vararg args: Any) {
        compose.waitFor(hasContentDescription(text(description, *args))).performClick()
    }

    @Test
    fun anItemIsAddedCountedAndRenamed() {
        addAnna()
        start {
            tap(R.string.inventory_essentials)
            compose.waitFor(hasText(text(R.string.essentials_empty_text))).assertIsDisplayed()

            // Searched for, since the suggestions depend on how old Anna is today.
            tap(R.string.inventory_add_items)
            compose.waitFor(hasSetTextAction()).performTextInput("hooded")
            compose.waitFor(hasText(HOODED_TOWEL) and isToggleable()).performClick()
            compose.waitFor(hasText(HOODED_TOWEL) and isToggleable() and isOn())
            tapDescribed(R.string.navigate_back)

            // Back in the essentials, with the suggested number wanted.
            compose.waitFor(hasText("0 of 2")).assertIsDisplayed()
            compose.onNode(hasText("Bath time")).assertIsDisplayed()
            tapDescribed(R.string.inventory_have_more, HOODED_TOWEL, 0)
            compose.waitFor(hasText("1 of 2")).performClick()

            tap(R.string.customise_rename)
            compose.waitFor(hasSetTextAction()).performTextReplacement("Bear towels")
            tap(R.string.customise_save)
            compose.waitFor(hasText("Bear towels")).assertIsDisplayed()
            compose.onNode(hasText("1 of 2")).assertIsDisplayed()
            assertNotShown(hasText(HOODED_TOWEL))
        }
    }

    @Test
    fun aCategoryIsRenamedNotedAndRemovedWithUndo() {
        app.addEssential(addAnna(), TOWEL_KEY, have = 1, want = 3)
        start {
            tap(R.string.inventory_essentials)
            tapDescribed(R.string.common_category_actions, "Bath time")
            tap(R.string.customise_rename)
            compose.waitFor(hasSetTextAction()).performTextReplacement("Splash time")
            tap(R.string.customise_save)

            tapDescribed(R.string.common_category_actions, "Splash time")
            tap(R.string.customise_note_add)
            compose.waitFor(hasSetTextAction()).performTextReplacement("only soft ones")
            tap(R.string.customise_save)
            compose.waitFor(hasText("only soft ones")).assertIsDisplayed()

            // It is in one place only, so there is nothing to ask.
            tapDescribed(R.string.common_category_actions, "Splash time")
            tap(R.string.customise_remove)
            compose.waitFor(hasText(text(R.string.customise_removed, "Splash time"))).assertIsDisplayed()
            compose.waitFor(hasText(text(R.string.essentials_empty_text))).assertIsDisplayed()

            tap(R.string.customise_undo)
            compose.waitFor(hasText("1 of 3")).assertIsDisplayed()
            compose.onNode(hasText("only soft ones")).assertIsDisplayed()
        }
    }

    @Test
    fun ownItemsInOwnCategoriesAreShownToo() {
        val anna = addAnna()
        runBlocking {
            app.container.catalogue.createItem(
                childId = anna,
                name = "Cowbell",
                category = ItemCategory.New("For the parade"),
                illustration = "ill_custom",
                place = InventoryPlace(),
            )
        }
        start {
            tap(R.string.inventory_essentials)
            compose.waitFor(hasText("For the parade")).assertIsDisplayed()
            compose.onNode(hasText("Cowbell")).assertIsDisplayed()
        }
    }

    @Test
    fun stillNeededHasClothingAndEssentialsAndAsManyPiecesAsTheButtonSays() {
        val anna = addAnna()
        app.addClothes(anna, "clothing.sleepsuit_footed", have = 5, want = 6)
        // From a newer version of the app: neither listed nor counted.
        app.addClothes(anna, "clothing.sleepsuit_footed", have = 0, want = 100, sizeKey = "eu999")
        app.addEssential(anna, TOWEL_KEY, have = 1, want = 3)
        app.addEssential(anna, "essential.washcloth", have = 8, want = 8)
        start {
            // The same in both views.
            compose.scrollTo(hasText(plural(R.plurals.inventory_needed_button, 3))).assertIsDisplayed()
            tap(R.string.inventory_essentials)
            compose.waitFor(hasText("8 of 8"))
            compose.scrollTo(hasText(plural(R.plurals.inventory_needed_button, 3)) and hasClickAction()).performClick()

            compose.waitFor(hasText(text(R.string.inventory_needed_title)))
            compose.waitForIdle()
            compose.waitFor(hasText("5 of 6")).assertIsDisplayed()
            compose.onNode(hasText(text(R.string.inventory_essentials))).assertIsDisplayed()
            compose.onNode(hasText("1 of 3")).assertIsDisplayed()
            assertNotShown(hasText("8 of 8"))
            assertNotShown(hasText("0 of 100"))

            // A completed line stays until the screen is left.
            tapDescribed(R.string.inventory_have_more, TOWEL, 1)
            tapDescribed(R.string.inventory_have_more, TOWEL, 2)
            compose.waitFor(hasText("3 of 3")).assertIsDisplayed()

            tapDescribed(R.string.navigate_back)
            compose.scrollTo(hasText(plural(R.plurals.inventory_needed_button, 1))).assertIsDisplayed()
            compose.scrollTo(hasText(plural(R.plurals.inventory_needed_button, 1)) and hasClickAction()).performClick()
            compose.waitFor(hasText(text(R.string.inventory_needed_title)))
            compose.waitForIdle()
            compose.waitFor(hasText("5 of 6")).assertIsDisplayed()
            assertNotShown(hasText("3 of 3"))
            assertNotShown(hasText(text(R.string.inventory_essentials)))
        }
    }

    /** As WP-5.5 opens it. */
    @Test
    fun anExpectedBabyHasEssentialsToo() {
        val baby = runBlocking {
            app.container.writer.add(
                app.container.tables.children,
                ChildEntity("baby", pregnancyId = "p", babyIndex = 1),
            )
        }
        val added = mutableListOf<AddItemsRoute>()
        val links = InventoryLinks(onStillNeeded = {}, onAddItems = { added += it })
        start { scenario ->
            scenario.onActivity { activity ->
                activity.setContent { LittleWardrobesTheme { InventoryScreen(baby.id, links, hasAddButton = true) } }
            }
            tap(R.string.inventory_essentials)
            compose.waitFor(hasText(text(R.string.essentials_empty_text)))
            tap(R.string.inventory_add_items)

            app.addEssential(baby.id, "essential.cot", have = 0, want = 1)
            compose.waitFor(hasText("0 of 1")).assertIsDisplayed()
            tap(R.string.inventory_add_items)
            compose.waitForIdle()
            assertEquals(List(2) { AddItemsRoute("baby") }, added)

            tapDescribed(R.string.inventory_have_more, "Cot", 0)
            compose.waitFor(hasText("1 of 1")).assertIsDisplayed()
        }
    }
}
