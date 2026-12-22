package io.github.kebasaa.littlewardrobes.ui.inventory.customise

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.repo.InventoryPlace
import io.github.kebasaa.littlewardrobes.data.repo.ItemCategory
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.inventory.recordSize
import io.github.kebasaa.littlewardrobes.ui.transfer.suggestions.addSibling
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SLEEPSUIT_KEY = "clothing.sleepsuit_footed"
private const val SLEEPSUIT = "Sleepsuit (footed)"

/** Renaming, notes and removing in the wardrobe. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class CustomiseTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun plural(@PluralsRes id: Int, count: Int): String = app.resources.getQuantityString(id, count, count)

    private fun addAnna(): String = app.addChild("Anna").id.also { app.recordSize(it, "eu68") }

    private fun sizes(childId: String): List<String?> = runBlocking {
        app.container.inventory.lines(childId, InventoryKind.CLOTHING).first().map { it.line.sizeKey }
    }

    private fun start(test: () -> Unit) {
        compose.launchApp().use { test() }
    }

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun tap(@StringRes label: Int, vararg args: Any) {
        compose.waitFor(hasText(text(label, *args))).performClick()
    }

    private fun openCategoryMenu(name: String) {
        compose.waitFor(hasContentDescription(text(R.string.common_category_actions, name))).performClick()
    }

    @Test
    fun anItemIsRenamedAndGetsItsStandardNameBack() {
        app.addClothes(addAnna(), SLEEPSUIT_KEY, have = 4, want = 6)
        start {
            compose.waitFor(hasText("4/6")).performClick()
            tap(R.string.customise_rename)
            assertNotShown(hasText(text(R.string.customise_reset_name_to, SLEEPSUIT)))
            compose.waitFor(hasSetTextAction()).performTextReplacement("Night suit")
            tap(R.string.customise_save)
            compose.waitFor(hasText("Night suit")).assertIsDisplayed()
            assertNotShown(hasText(SLEEPSUIT))

            tap(R.string.customise_rename)
            tap(R.string.customise_reset_name_to, SLEEPSUIT)
            compose.waitFor(hasText(SLEEPSUIT)).assertIsDisplayed()
            assertNotShown(hasText("Night suit"))
        }
    }

    /** What TalkBack reads for a line with the neutral mark. */
    private val marked = hasContentDescription(", " + text(R.string.suggestion_neutral), substring = true)

    /** XFER-08: so that the clothes are suggested for every younger sibling. */
    @Test
    fun clothesAreMarkedAsNeutralWithUndoAndTheMarkIsRemovedAgain() {
        app.addClothes(addAnna(), SLEEPSUIT_KEY, have = 1, want = 6)
        start {
            compose.waitFor(hasText("1/6")).performClick()
            assertNotShown(marked)
            tap(R.string.suggestion_neutral_mark)
            compose.waitFor(hasText(text(R.string.suggestion_neutral_marked))).assertIsDisplayed()
            compose.waitFor(marked).assertIsDisplayed()
            assertNotShown(hasText(text(R.string.suggestion_neutral_mark)))

            tap(R.string.customise_undo)
            compose.waitFor(hasText(text(R.string.suggestion_neutral_mark)))
            assertNotShown(marked)

            // The same button then makes them girls' clothes again, as Anna's are.
            tap(R.string.suggestion_neutral_mark)
            tap(R.string.suggestion_neutral_to_girl)
            compose.waitFor(hasText(text(R.string.suggestion_neutral_now_girl))).assertIsDisplayed()
            compose.waitFor(hasText(text(R.string.suggestion_neutral_mark)))
            assertNotShown(marked)

            tap(R.string.customise_undo)
            compose.waitFor(marked).assertIsDisplayed()
        }
    }

    /** In the menu of a category too, for all its clothes in this size. */
    @Test
    fun neutralClothesOfABoyAreChangedToBoysClothes() {
        val ben = app.addSibling("Ben", ageMonths = 5, sizeKey = "eu68", gender = Gender.BOY)
        val sleepsuits = app.addClothes(ben, SLEEPSUIT_KEY, have = 4, want = 6)
        val rompers = app.addClothes(ben, "clothing.romper_footed", have = 1, want = 2)
        runBlocking { app.container.catalogue.setNeutral(listOf(sleepsuits.id, rompers.id), true) }
        start {
            openCategoryMenu("One-pieces")
            tap(R.string.suggestion_neutral_to_boy)
            compose.waitFor(hasText(text(R.string.suggestion_neutral_now_boy))).assertIsDisplayed()
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(marked).fetchSemanticsNodes().isEmpty() }
            val lines = runBlocking { app.container.inventory.lines(ben, InventoryKind.CLOTHING).first() }
            assertEquals(listOf(false, false), lines.map { it.line.isNeutral })
        }
    }

    /** With several pieces, the parents say how many of them are neutral. */
    @Test
    fun onlySomePiecesAreMarkedAsNeutral() {
        app.addClothes(addAnna(), SLEEPSUIT_KEY, have = 4, want = 6)
        val twoMarked = hasContentDescription(", " + plural(R.plurals.suggestion_neutral_some, 2), substring = true)
        start {
            compose.waitFor(hasText("4/6")).performClick()
            tap(R.string.suggestion_neutral_mark)
            // All of them, until the parents say otherwise.
            compose.waitFor(hasText(text(R.string.suggestion_neutral_question, 4))).assertIsDisplayed()
            compose.onNode(hasContentDescription(plural(R.plurals.suggestion_neutral_more, 4))).assertIsNotEnabled()
            compose.onNode(hasContentDescription(plural(R.plurals.suggestion_neutral_less, 4))).performClick()
            compose.waitFor(hasContentDescription(plural(R.plurals.suggestion_neutral_less, 3))).performClick()
            tap(R.string.customise_save)
            compose.waitFor(hasText(text(R.string.suggestion_neutral_marked))).assertIsDisplayed()
            compose.waitFor(twoMarked).assertIsDisplayed()

            tap(R.string.suggestion_neutral_or_girl)
            compose.waitFor(hasContentDescription(plural(R.plurals.suggestion_neutral_more, 2))).performClick()
            compose.waitFor(hasContentDescription(plural(R.plurals.suggestion_neutral_more, 3))).performClick()
            tap(R.string.customise_save)
            compose.waitFor(marked).assertIsDisplayed()
            assertNotShown(twoMarked)

            tap(R.string.suggestion_neutral_or_girl)
            tap(R.string.suggestion_neutral_to_girl)
            compose.waitFor(hasText(text(R.string.suggestion_neutral_now_girl))).assertIsDisplayed()
            compose.waitFor(hasText(text(R.string.suggestion_neutral_mark)))
            assertNotShown(marked)
        }
    }

    @Test
    fun aCategoryIsMarkedAsNeutralInThisSizeOnly() {
        val anna = addAnna()
        val already = app.addClothes(anna, SLEEPSUIT_KEY, have = 4, want = 6)
        app.addClothes(anna, "clothing.romper_footed", have = 1, want = 2)
        app.addClothes(anna, "clothing.t_shirt", have = 1, want = 3)
        app.addClothes(anna, SLEEPSUIT_KEY, have = 2, want = 5, sizeKey = "eu74")
        runBlocking { app.container.catalogue.setNeutral(listOf(already.id), true) }
        fun neutral() = runBlocking {
            app.container.inventory.lines(anna, InventoryKind.CLOTHING).first().map { it.line }
                .filter { it.isNeutral }
                .map { "${it.haveCount}/${it.wantCount}" }
                .toSet()
        }
        start {
            openCategoryMenu("One-pieces")
            tap(R.string.suggestion_neutral_mark)
            compose.waitFor(hasText(text(R.string.suggestion_neutral_marked)))
            assertEquals(setOf("4/6", "1/2"), neutral())

            // The one that was marked before stays marked.
            tap(R.string.customise_undo)
            compose.waitUntil(timeoutMillis = 10_000) { neutral() == setOf("4/6") }
        }
    }

    @Test
    fun theNeutralMarkIsNotOfferedForANeutralChild() {
        val ben = app.addSibling("Ben", ageMonths = 5, sizeKey = "eu68", gender = Gender.NEUTRAL)
        app.addClothes(ben, SLEEPSUIT_KEY, have = 4, want = 6)
        start {
            compose.waitFor(hasText("4/6")).performClick()
            compose.waitFor(hasText(text(R.string.customise_note_add))).assertIsDisplayed()
            assertNotShown(hasText(text(R.string.suggestion_neutral_mark)))
        }
        // With no line open, the menu is the only place with these buttons.
        start {
            openCategoryMenu("One-pieces")
            compose.waitFor(hasText(text(R.string.customise_remove)) and hasClickAction())
            assertNotShown(hasText(text(R.string.suggestion_neutral_mark)))
        }
    }

    /** A mark that came along from a sibling can be taken away, in the line and in the category's menu. */
    @Test
    fun aMarkThatCameAlongToANeutralChildCanBeRemoved() {
        val ben = app.addSibling("Ben", ageMonths = 5, sizeKey = "eu68", gender = Gender.NEUTRAL)
        val sleepsuits = app.addClothes(ben, SLEEPSUIT_KEY, have = 4, want = 6)
        val rompers = app.addClothes(ben, "clothing.romper_footed", have = 1, want = 2)
        runBlocking { app.container.catalogue.setNeutral(listOf(sleepsuits.id, rompers.id), true) }
        fun neutral() = runBlocking {
            app.container.inventory.lines(ben, InventoryKind.CLOTHING).first().map { it.line }
                .filter { it.isNeutral }
                .map { "${it.haveCount}/${it.wantCount}" }
                .toSet()
        }
        start {
            compose.waitFor(hasText("4/6")).performClick()
            assertNotShown(hasText(text(R.string.suggestion_neutral_mark)))
            tap(R.string.suggestion_neutral_remove)
            compose.waitFor(hasText(text(R.string.suggestion_neutral_removed))).assertIsDisplayed()
            compose.waitUntil(timeoutMillis = 10_000) { neutral() == setOf("1/2") }

            openCategoryMenu("One-pieces")
            tap(R.string.suggestion_neutral_remove)
            compose.waitUntil(timeoutMillis = 10_000) { neutral().isEmpty() }
        }
    }

    /** "Cape" in the category "Dressing up". */
    private fun addCape(childId: String) = runBlocking {
        app.container.catalogue.createItem(
            childId = childId,
            name = "Cape",
            category = ItemCategory.New("Dressing up"),
            illustration = "ill_custom",
            place = InventoryPlace("eu68", Season.YEAR_ROUND),
        )
    }

    @Test
    fun anOwnCategoryCannotGoWithoutAName() {
        addCape(addAnna())
        start {
            openCategoryMenu("Dressing up")
            tap(R.string.customise_rename)
            compose.waitFor(hasSetTextAction()).performTextReplacement(" ")
            compose.onNode(hasText(text(R.string.customise_save))).assertIsNotEnabled()
            assertNotShown(hasText(text(R.string.customise_reset_name)))
        }
    }

    @Test
    fun anOwnItemGetsAnotherNameCategoryAndPicture() {
        val anna = addAnna()
        addCape(anna)
        start {
            compose.waitFor(hasText("0/0")).performClick()
            assertNotShown(hasText(text(R.string.customise_rename)))
            tap(R.string.customise_edit)

            compose.waitFor(hasText(text(R.string.own_item_edit_title)))
            compose.waitFor(hasSetTextAction() and hasText("Cape")).performTextReplacement("Cloak")
            compose.onNode(hasText("Dressing up") and hasClickAction()).performClick()
            compose.waitFor(hasText("Tops") and hasClickAction()).performScrollTo().performClick()
            compose.waitFor(hasContentDescription("T-shirt") and isSelectable()).performClick()
            compose.onNode(hasText(text(R.string.customise_save))).performScrollTo().performClick()

            // In the wardrobe, not in the field of the form.
            compose.waitFor(hasText("Cloak") and !hasSetTextAction()).assertIsDisplayed()
            compose.waitForIdle()
            compose.onNode(hasText("Tops")).assertIsDisplayed()
            assertNotShown(hasText("Dressing up"))
            val item = runBlocking { app.container.catalogue.items(anna).first().single() }
            assertEquals("ill_t_shirt", item.illustrationKey)

            // The same form from "Add items".
            tap(R.string.inventory_add_items)
            val menu = hasContentDescription(text(R.string.add_items_actions, "Cloak"))
            compose.waitFor(hasSetTextAction())
            compose.waitForIdle()
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(menu)
            compose.onNode(menu).performClick()
            tap(R.string.customise_edit)
            compose.waitFor(hasSetTextAction() and hasText("Cloak")).assertIsDisplayed()
        }
    }

    @Test
    fun notesAreShownOnTheLineAndTheCategory() {
        app.addClothes(addAnna(), SLEEPSUIT_KEY, have = 4, want = 6)
        start {
            compose.waitFor(hasText("4/6")).performClick()
            tap(R.string.customise_note_add)
            compose.waitFor(hasSetTextAction()).performTextReplacement("with grips")
            tap(R.string.customise_save)
            compose.waitFor(hasText("with grips")).assertIsDisplayed()
            compose.onNode(hasText(text(R.string.customise_note_edit))).assertIsDisplayed()

            openCategoryMenu("One-pieces")
            tap(R.string.customise_note_add)
            compose.waitFor(hasSetTextAction()).performTextReplacement("zips, please")
            tap(R.string.customise_save)
            compose.waitFor(hasText("zips, please")).assertIsDisplayed()
        }
    }

    @Test
    fun aLineIsRemovedWithoutAskingAndComesBackWithUndo() {
        val anna = addAnna()
        app.addClothes(anna, SLEEPSUIT_KEY, have = 4, want = 6, note = "with grips")
        start {
            compose.waitFor(hasText("4/6")).performClick()
            tap(R.string.customise_remove)
            compose.waitFor(hasText(text(R.string.customise_removed, SLEEPSUIT))).assertIsDisplayed()
            assertNotShown(hasText("4/6"))
            assertEquals(emptyList<String?>(), sizes(anna))

            tap(R.string.customise_undo)
            compose.waitFor(hasText("4/6")).assertIsDisplayed()
            compose.onNode(hasText("with grips")).assertIsDisplayed()
        }
    }

    @Test
    fun withOtherSizesItAsksFromWhereToRemove() {
        val anna = addAnna()
        app.addClothes(anna, SLEEPSUIT_KEY, have = 4, want = 6)
        app.addClothes(anna, SLEEPSUIT_KEY, have = 1, want = 1, sizeKey = "eu74")
        app.addClothes(anna, "clothing.pramsuit", have = 0, want = 2)
        start {
            compose.waitFor(hasText("4/6")).performClick()
            tap(R.string.customise_remove)
            tap(R.string.customise_remove_here)
            compose.waitFor(hasText(text(R.string.customise_undo)))
            assertNotShown(hasText("4/6"))
            assertEquals(listOf("eu68", "eu74"), sizes(anna).sortedBy { it })

            openCategoryMenu("One-pieces")
            tap(R.string.customise_remove)
            tap(R.string.customise_remove_everywhere)
            compose.waitFor(hasText(text(R.string.customise_removed, "One-pieces")))
            assertNotShown(hasText("0/2"))
            assertEquals(emptyList<String?>(), sizes(anna))

            // Only the last removal is undone.
            tap(R.string.customise_undo)
            compose.waitFor(hasText("0/2"))
            assertEquals(listOf("eu68", "eu74"), sizes(anna).sortedBy { it })
            assertNotShown(hasText("4/6"))
        }
    }

    @Test
    fun theLastLineOfStillNeededCanBeBroughtBack() {
        app.addClothes(addAnna(), SLEEPSUIT_KEY, have = 4, want = 6)
        start {
            compose.waitFor(hasText(plural(R.plurals.inventory_needed_button, 2))).performClick()
            compose.waitFor(hasText(text(R.string.inventory_needed_title)))
            compose.waitForIdle()
            compose.waitFor(hasText("4/6")).performClick()
            tap(R.string.customise_remove)
            compose.waitFor(hasText(text(R.string.inventory_needed_none_title))).assertIsDisplayed()
            tap(R.string.customise_undo)
            compose.waitFor(hasText("4/6")).assertIsDisplayed()
        }
    }
}
