package io.github.kebasaa.littlewardrobes.ui.transfer

import androidx.activity.compose.setContent
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.inventory.TransferRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.inventory.essentials.addEssential
import io.github.kebasaa.littlewardrobes.ui.inventory.recordSize
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import io.github.kebasaa.littlewardrobes.ui.theme.LittleWardrobesTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val SLEEPSUIT = "clothing.sleepsuit_footed"
private const val BODYSUIT = "clothing.bodysuit_short"

/** Copying and moving as the parents do it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class TransferScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private val copyToBen = "Copy these items to Ben. The original inventory will remain unchanged."
    private val moveToBen = "Move these items to Ben. They will be removed from the original inventory."

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun count(@PluralsRes id: Int, count: Int, vararg args: Any): String =
        app.resources.getQuantityString(id, count, count, *args)

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun addChild(name: String): String = app.addChild(name).id.also { app.recordSize(it, "eu68") }

    /** Have and want of each line of clothing, as "4/6". */
    private fun clothing(childId: String): List<String> = runBlocking {
        app.container.inventory.lines(childId, InventoryKind.CLOTHING).first()
            .map { "${it.line.haveCount}/${it.line.wantCount}" }
    }

    /** The screen alone, as a button somewhere in the app opens it. */
    private fun open(route: TransferRoute, test: () -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    LittleWardrobesTheme { TransferScreen(route, onAddChild = {}, onBack = {}) }
                }
            }
            test()
        }
    }

    private fun next() {
        compose.waitFor(hasText(text(R.string.transfer_next))).performClick()
    }

    @Test
    fun aCopyIsConfirmedAndCanBeUndone() {
        val anna = addChild("Anna")
        val ben = addChild("Ben")
        app.addClothes(anna, SLEEPSUIT, have = 4, want = 6)
        app.addClothes(anna, BODYSUIT, have = 2, want = 3)
        app.addClothes(ben, SLEEPSUIT, have = 1, want = 2)
        open(TransferRoute(anna, sizeKey = "eu68")) {
            compose.waitFor(hasText(count(R.plurals.transfer_selected, 2))).assertIsDisplayed()
            next()

            // The only other child is chosen already, but neither copying nor moving is.
            compose.waitFor(hasText(moveToBen)).assertIsDisplayed()
            compose.onNode(hasText(copyToBen)).assertIsDisplayed().performClick()

            compose.waitFor(hasText(count(R.plurals.transfer_copy_confirm, 2))).assertIsEnabled()
            compose.onNode(hasText(copyToBen)).assertIsDisplayed()
            compose.onNode(hasText(text(R.string.transfer_merged_title, "Ben"))).assertIsDisplayed()
            compose.scrollTo(hasText("1/2 + 4/6 → 5/6")).assertIsDisplayed()
            compose.scrollTo(hasText("2 of 3")).assertIsDisplayed()
            // Nothing has happened so far.
            assertEquals(listOf("1/2"), clothing(ben))

            compose.onNode(hasText(count(R.plurals.transfer_copy_confirm, 2))).performClick()
            compose.waitFor(hasText(count(R.plurals.transfer_copied, 2, "Ben"))).assertIsDisplayed()
            assertEquals(listOf("2/3", "4/6"), clothing(anna).sorted())
            assertEquals(listOf("2/3", "5/6"), clothing(ben).sorted())

            compose.onNode(hasText(text(R.string.transfer_undo))).performClick()
            compose.waitFor(hasText(text(R.string.transfer_undone))).assertIsDisplayed()
            compose.onNode(hasText(text(R.string.transfer_undone_text))).assertIsDisplayed()
            assertNotShown(hasText(text(R.string.transfer_undo)))
            assertEquals(listOf("1/2"), clothing(ben))
        }
    }

    @Test
    fun aMoveIsConfirmedAndCanBeUndone() {
        val anna = addChild("Anna")
        val ben = addChild("Ben")
        val line = app.addClothes(anna, SLEEPSUIT, have = 4, want = 6)
        app.addClothes(anna, BODYSUIT, have = 2, want = 3)
        open(TransferRoute(anna, lineId = line.id)) {
            compose.waitFor(hasText(count(R.plurals.transfer_selected, 1)))
            next()
            compose.waitFor(hasText(moveToBen)).performClick()

            compose.waitFor(hasText(count(R.plurals.transfer_move_confirm, 1)))
            compose.onNode(hasText(moveToBen)).assertIsDisplayed()
            compose.onNode(hasText(count(R.plurals.transfer_move_confirm, 1))).performClick()
            compose.waitFor(hasText(count(R.plurals.transfer_moved, 1, "Ben"))).assertIsDisplayed()
            assertEquals(listOf("2/3"), clothing(anna))
            assertEquals(listOf("4/6"), clothing(ben))

            compose.onNode(hasText(text(R.string.transfer_undo))).performClick()
            compose.waitFor(hasText(text(R.string.transfer_undone)))
            assertEquals(listOf("2/3", "4/6"), clothing(anna).sorted())
            assertEquals(emptyList<String>(), clothing(ben))
        }
    }

    @Test
    fun theSelectionCanBeExtendedAndReduced() {
        val anna = addChild("Anna")
        addChild("Ben")
        app.addClothes(anna, SLEEPSUIT, have = 4, want = 6)
        app.addClothes(anna, BODYSUIT, have = 2, want = 3, season = Season.WINTER)
        app.addClothes(anna, BODYSUIT, have = 0, want = 3, sizeKey = "eu74", season = Season.WINTER)
        app.addEssential(anna, "essential.hooded_towel", have = 1, want = 2)
        open(TransferRoute(anna)) {
            compose.waitFor(hasText(count(R.plurals.transfer_selected, 0))).assertIsDisplayed()
            compose.onNode(hasText(text(R.string.transfer_next))).assertIsNotEnabled()

            // A season in all sizes.
            val winter = text(R.string.transfer_all_sizes_description, text(R.string.inventory_season_winter))
            compose.onNode(hasContentDescription("$winter, ${count(R.plurals.transfer_items, 2)}")).performClick()
            compose.waitFor(hasText(count(R.plurals.transfer_selected, 2)))

            // A whole size, of which one line is selected already.
            val size68 = text(R.string.inventory_size_heading, "68", "3–6 months")
            val oneOfTwo = app.resources.getQuantityString(R.plurals.transfer_selected_of, 2, 1, 2)
            compose.scrollTo(hasContentDescription("$size68, $oneOfTwo")).performClick()
            compose.waitFor(hasText(count(R.plurals.transfer_selected, 3)))

            // One line of it goes again.
            compose.scrollTo(hasContentDescription(text(R.string.transfer_show_items, size68))).performClick()
            compose.scrollTo(hasContentDescription("Sleepsuit (footed), 4 of 6")).performClick()
            compose.waitFor(hasText(count(R.plurals.transfer_selected, 2)))

            // All essentials.
            val essentials = text(R.string.inventory_essentials)
            compose.scrollTo(hasContentDescription("$essentials, ${count(R.plurals.transfer_items, 1)}"))
                .performClick()
            compose.waitFor(hasText(count(R.plurals.transfer_selected, 3)))
            compose.onNode(hasText(text(R.string.transfer_next))).assertIsEnabled()
        }
    }

    /** As WP-7.2 opens it: with the younger child chosen. */
    @Test
    fun theOtherChildCanBeChosenBeforehandOrHere() {
        val anna = addChild("Anna")
        addChild("Ben")
        val clara = addChild("Clara")
        app.addClothes(anna, SLEEPSUIT, have = 4, want = 6)
        open(TransferRoute(anna, sizeKey = "eu68", toChildId = clara)) {
            next()
            compose.waitFor(hasText(text(R.string.transfer_copy_text, "Clara"))).assertIsDisplayed()

            compose.onNode(hasText("Ben") and isSelectable()).performClick()
            compose.waitFor(hasText(copyToBen)).assertIsDisplayed()
            compose.onNode(hasText(moveToBen)).assertIsDisplayed()
        }
    }

    @Test
    fun eachExpectedBabyCanReceive() {
        val anna = addChild("Anna")
        app.addPregnancy(PregnancyDetails(babyCount = 2, names = listOf(null, "Mia")))
        app.addClothes(anna, SLEEPSUIT, have = 4, want = 6)
        open(TransferRoute(anna, sizeKey = "eu68")) {
            next()
            val mia = compose.waitFor(hasText("Mia") and isSelectable())
            assertEquals(2, compose.onAllNodes(isSelectable()).fetchSemanticsNodes().size)
            // Copying and moving name the child, so they wait for it.
            assertNotShown(hasText(text(R.string.transfer_copy)))

            mia.performClick()
            compose.waitFor(hasText(text(R.string.transfer_copy_text, "Mia"))).performClick()
            compose.waitFor(hasText(count(R.plurals.transfer_copy_confirm, 1))).performClick()
            compose.waitFor(hasText(count(R.plurals.transfer_copied, 1, "Mia"))).assertIsDisplayed()
        }
    }

    @Test
    fun withoutAnotherChildTheScreenOffersToAddOne() {
        val anna = addChild("Anna")
        app.addClothes(anna, SLEEPSUIT, have = 4, want = 6)
        open(TransferRoute(anna, sizeKey = "eu68")) {
            compose.waitFor(hasText(text(R.string.transfer_no_receiver_title))).assertIsDisplayed()
            compose.onNode(hasText(text(R.string.children_add))).assertIsDisplayed()
            assertNotShown(hasText(text(R.string.transfer_next)))
        }
    }

    @Test
    fun theWardrobeLeadsHereAndTurningThePhoneKeepsTheSelection() {
        val anna = addChild("Anna")
        addChild("Ben")
        app.addClothes(anna, SLEEPSUIT, have = 4, want = 6)
        app.addClothes(anna, BODYSUIT, have = 2, want = 3)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitFor(hasText("Anna") and hasClickAction()).performClick()
            compose.waitForWardrobe()
            val season = text(R.string.inventory_season_year_round)
            compose.waitFor(hasContentDescription(text(R.string.inventory_season_actions, season))).performClick()
            compose.waitFor(hasText(text(R.string.inventory_transfer_season))).performClick()

            compose.waitFor(hasText(count(R.plurals.transfer_selected, 2)))
            compose.scrollTo(hasContentDescription("Sleepsuit (footed), 4 of 6")).performClick()
            compose.waitFor(hasText(count(R.plurals.transfer_selected, 1)))
            scenario.recreate()
            compose.waitFor(hasText(count(R.plurals.transfer_selected, 1))).assertIsDisplayed()

            next()
            compose.waitFor(hasText(copyToBen)).performClick()
            compose.waitFor(hasText(count(R.plurals.transfer_copy_confirm, 1)))
            scenario.recreate()
            compose.waitFor(hasText(count(R.plurals.transfer_copy_confirm, 1))).performClick()

            compose.waitFor(hasText(text(R.string.transfer_done))).performClick()
            compose.waitForWardrobe()
        }
    }

    @Test
    fun backGoesOneStepBack() {
        val anna = addChild("Anna")
        addChild("Ben")
        app.addClothes(anna, SLEEPSUIT, have = 4, want = 6)
        open(TransferRoute(anna, sizeKey = "eu68")) {
            next()
            compose.waitFor(hasText(copyToBen)).performClick()
            compose.waitFor(hasText(count(R.plurals.transfer_copy_confirm, 1)))

            val back = hasContentDescription(text(R.string.navigate_back))
            compose.onNode(back).performClick()
            compose.waitFor(hasText(text(R.string.transfer_to)))
            compose.onNode(back).performClick()
            compose.waitFor(hasText(text(R.string.transfer_next))).assertIsDisplayed()
            compose.onNode(hasText(count(R.plurals.transfer_selected, 1))).assertIsDisplayed()
        }
    }

    @Test
    fun withLargeTextEverythingCanBeReached() {
        RuntimeEnvironment.setFontScale(2f)
        val anna = addChild("Anna")
        addChild("Ben")
        app.addClothes(anna, SLEEPSUIT, have = 4, want = 6)
        open(TransferRoute(anna, sizeKey = "eu68")) {
            val next = compose.waitFor(hasText(text(R.string.transfer_next))).assertIsDisplayed()
            val bounds = next.fetchSemanticsNode().touchBoundsInRoot
            val minimum = with(Density(app)) { 48.dp.toPx() }
            assertTrue("${bounds.width} x ${bounds.height}", minOf(bounds.width, bounds.height) >= minimum - 1)
            next.performClick()

            compose.waitFor(hasText(moveToBen)).performScrollTo().assertIsDisplayed().performClick()
            compose.waitFor(hasText(count(R.plurals.transfer_move_confirm, 1))).assertIsDisplayed()
        }
    }
}
