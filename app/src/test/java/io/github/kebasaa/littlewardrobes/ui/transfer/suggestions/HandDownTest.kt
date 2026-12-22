package io.github.kebasaa.littlewardrobes.ui.transfer.suggestions

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import java.time.LocalDate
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

/** The suggestion in the wardrobe of the younger child, and its three answers (XFER-08). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class HandDownTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private val title = hasText(text(R.string.suggestion_title, "68"))

    /** Only there once the wardrobe has been read, and the suggestion with it. */
    private val wardrobe = hasText(text(R.string.shoes_kind)) and isSelectable()

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    /** With several children the app always starts with the question which one; [child] is the answer. */
    private fun start(child: String? = "Ben", test: (ActivityScenario<MainActivity>) -> Unit) {
        compose.launchApp().use { scenario ->
            if (child != null) compose.waitFor(hasText(child) and hasClickAction()).performClick()
            test(scenario)
        }
    }

    /** Leaves the app and comes back. */
    private fun ActivityScenario<MainActivity>.reopen() {
        moveToState(Lifecycle.State.CREATED)
        moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
    }

    /** Anna has four sleepsuits in the size that Ben wears now. */
    private fun addAnnaAndBen(): Pair<String, String> {
        val anna = app.addSibling("Anna", ageMonths = 40, sizeKey = "eu104")
        val ben = app.addSibling("Ben", ageMonths = 5, sizeKey = "eu68")
        app.addClothes(anna, SLEEPSUIT, have = 4, want = 6, sizeKey = "eu68")
        return anna to ben
    }

    /** Have and want of each line of clothing. */
    private fun clothing(childId: String): List<String> = runBlocking {
        app.container.inventory.lines(childId, InventoryKind.CLOTHING).first()
            .map { "${it.line.haveCount}/${it.line.wantCount}" }
    }

    private fun assertNothingHasChanged(anna: String, ben: String) {
        assertEquals(listOf("4/6"), clothing(anna))
        assertEquals(emptyList<String>(), clothing(ben))
    }

    @Test
    fun aYesLeadsToTheSelectionAndAfterACopyItIsNotSuggestedAgain() {
        val (anna, ben) = addAnnaAndBen()
        start { scenario ->
            compose.waitFor(title).assertIsDisplayed()
            val question = "Anna has 4 pieces of clothing in size 68. Would you like to copy or move them to Ben?"
            compose.onNode(hasText(question)).assertIsDisplayed()

            compose.onNode(button(R.string.suggestion_yes)).performClick()
            compose.waitFor(hasText(text(R.string.transfer_from, "Anna"))).assertIsDisplayed()
            val selected = app.resources.getQuantityString(R.plurals.transfer_selected, 1, 1)
            compose.waitFor(hasText(selected)).assertIsDisplayed()
            assertNothingHasChanged(anna, ben)

            // Back without choosing: it is still there.
            compose.onNode(hasContentDescription(text(R.string.navigate_back))).performClick()
            compose.waitFor(title).assertIsDisplayed()
            assertNothingHasChanged(anna, ben)

            compose.onNode(button(R.string.suggestion_yes)).performClick()
            compose.waitFor(hasText(text(R.string.transfer_next))).performClick()
            // Ben is chosen, but the parents decide whether to copy or to move.
            compose.waitFor(hasText(text(R.string.transfer_move_text, "Ben"))).assertIsDisplayed()
            compose.onNode(hasText(text(R.string.transfer_copy_text, "Ben"))).performClick()
            compose.waitFor(hasText(app.resources.getQuantityString(R.plurals.transfer_copy_confirm, 1, 1)))
                .performClick()
            compose.waitFor(hasText(text(R.string.transfer_done))).performClick()

            compose.waitFor(hasText("4 of 6")).assertIsDisplayed()
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(title).fetchSemanticsNodes().isEmpty() }
            scenario.reopen()
            compose.waitFor(wardrobe)
            assertNotShown(title)
            assertEquals(listOf("4/6"), clothing(anna))
            assertEquals(listOf("4/6"), clothing(ben))
        }
    }

    @Test
    fun anUndoneCopyCanBeSuggestedAgain() {
        val (anna, ben) = addAnnaAndBen()
        start {
            compose.waitFor(button(R.string.suggestion_yes)).performClick()
            compose.waitFor(hasText(text(R.string.transfer_next))).performClick()
            compose.waitFor(hasText(text(R.string.transfer_copy_text, "Ben"))).performClick()
            compose.waitFor(hasText(app.resources.getQuantityString(R.plurals.transfer_copy_confirm, 1, 1)))
                .performClick()
            compose.waitFor(hasText(text(R.string.transfer_undo))).performClick()
            compose.waitFor(hasText(text(R.string.transfer_undone)))
            compose.onNode(hasText(text(R.string.transfer_done))).performClick()

            compose.waitFor(title).assertIsDisplayed()
            assertNothingHasChanged(anna, ben)
        }
    }

    @Test
    fun laterIsForTwoWeeks() = answer(R.string.suggestion_later, isForGood = false)

    @Test
    fun noIsForGood() = answer(R.string.suggestion_no, isForGood = true)

    private fun answer(@StringRes answer: Int, isForGood: Boolean) {
        val (anna, ben) = addAnnaAndBen()
        val today = LocalDate.now()
        fun isSuggested(on: LocalDate) =
            runBlocking { app.container.handDowns.offers(ben, on).first() }.any { it.handDown.sizeKey == "eu68" }
        start {
            compose.waitFor(title)
            assertTrue(isSuggested(today))
            compose.onNode(button(answer)).performClick()
            assertNotShown(title)
            compose.waitUntil(timeoutMillis = 10_000) { !isSuggested(today) }
            assertNothingHasChanged(anna, ben)
            assertEquals(!isForGood, isSuggested(today.plusDays(14)))
        }
        // Also remembered after a new start of the app.
        start {
            compose.waitFor(wardrobe)
            assertNotShown(title)
        }
    }

    /** XFER-08: the others stay unticked, and the parents can still tick them. */
    @Test
    fun aBoyIsShownOnlyTheNeutralClothesOfHisSister() {
        val anna = app.addSibling("Anna", ageMonths = 40, sizeKey = "eu104", gender = Gender.GIRL)
        app.addSibling("Ben", ageMonths = 5, sizeKey = "eu68", gender = Gender.BOY)
        app.addClothes(anna, SLEEPSUIT, have = 4, want = 6)
        val neutral = app.addClothes(anna, "clothing.bodysuit_short", have = 3, want = 3)
        runBlocking { app.container.catalogue.setNeutral(listOf(neutral.id), true) }
        start {
            val question = "Anna has 3 pieces of clothing in size 68. Would you like to copy or move them to Ben?"
            compose.waitFor(hasText(question)).assertIsDisplayed()
            compose.onNode(button(R.string.suggestion_yes)).performClick()
            compose.waitFor(hasText(app.resources.getQuantityString(R.plurals.transfer_selected, 1, 1)))
                .assertIsDisplayed()
        }
    }

    /** XFER-08: the others stay with his sister. */
    @Test
    fun aBoyGetsOnlyTheNeutralPiecesOfALine() {
        val anna = app.addSibling("Anna", ageMonths = 40, sizeKey = "eu104", gender = Gender.GIRL)
        val ben = app.addSibling("Ben", ageMonths = 5, sizeKey = "eu68", gender = Gender.BOY)
        val sleepsuits = app.addClothes(anna, SLEEPSUIT, have = 4, want = 6)
        runBlocking { app.container.catalogue.setNeutralPieces(sleepsuits.id, 3) }
        fun pieces(childId: String) = runBlocking {
            app.container.inventory.lines(childId, InventoryKind.CLOTHING).first().map { it.line.haveCount }
        }
        start {
            val question = "Anna has 3 pieces of clothing in size 68. Would you like to copy or move them to Ben?"
            compose.waitFor(hasText(question)).assertIsDisplayed()
            compose.onNode(button(R.string.suggestion_yes)).performClick()
            val only = text(R.string.suggestion_neutral_only, 3, 4)
            compose.waitFor(hasText(only, substring = true) or hasContentDescription(only, substring = true))
            assertEquals(listOf(4), pieces(anna))
            assertEquals(emptyList<Int>(), pieces(ben))
        }
    }

    /** The question about an outgrown size (PRED-07) comes first, and the suggestion not right after it. */
    @Test
    fun onlyOneQuestionIsShownAtATime() {
        val (_, ben) = addAnnaAndBen()
        app.addClothes(ben, SLEEPSUIT, have = 2, want = 2, sizeKey = "eu62")
        start { scenario ->
            val outgrown = hasText(text(R.string.prediction_remove_title))
            compose.waitFor(outgrown).assertIsDisplayed()
            assertNotShown(title)

            compose.onNode(button(R.string.prediction_no)).performClick()
            assertNotShown(outgrown)
            assertNotShown(title)

            scenario.reopen()
            compose.waitFor(title).assertIsDisplayed()
            assertNotShown(outgrown)
        }
    }

    /** "Remove the outgrown size?" in Anna's wardrobe: "If you keep them for a sibling, choose No." */
    @Test
    fun clothesThatWereTakenOutAreNotSuggested() {
        val (anna, _) = addAnnaAndBen()
        runBlocking { app.container.sizeStatus.removeSize(anna, "eu68") }
        start {
            compose.waitFor(wardrobe)
            assertNotShown(title)
        }
    }

    @Test
    fun theWardrobeOfTheOlderChildSuggestsNothing() {
        val (anna, ben) = addAnnaAndBen()
        app.addClothes(ben, SLEEPSUIT, have = 3, want = 3, sizeKey = "eu104")
        // Without the question about her own outgrown size.
        runBlocking { app.container.sizeStatus.setAnswered(anna, "eu68", true) }
        start("Anna") {
            compose.waitFor(wardrobe)
            assertNotShown(button(R.string.suggestion_yes))
        }
    }

    @Test
    fun anExpectedBabyGetsASuggestionInItsWardrobeOnly() {
        val anna = app.addSibling("Anna", ageMonths = 40, sizeKey = "eu104")
        app.addClothes(anna, SLEEPSUIT, have = 4, want = 6, sizeKey = "eu62")
        app.addClothes(anna, SLEEPSUIT, have = 4, want = 6, sizeKey = "eu68")
        app.addPregnancy(PregnancyDetails(names = listOf("Mia")))
        start(child = null) {
            compose.waitFor(hasText("Mia") and hasClickAction()).performClick()
            compose.waitFor(button(R.string.pregnancy_wardrobe_prepare))
            assertNotShown(button(R.string.suggestion_yes))

            compose.onNode(button(R.string.pregnancy_wardrobe_prepare)).performClick()
            compose.waitFor(hasText(text(R.string.suggestion_title, "62"))).assertIsDisplayed()
            compose.onNode(button(R.string.suggestion_yes)).performClick()
            compose.waitFor(hasText(text(R.string.transfer_next))).performClick()
            compose.waitFor(hasText(text(R.string.transfer_copy_text, "Mia"))).assertIsDisplayed()
        }
    }

    @Test
    fun withLargeTextEveryAnswerCanBeReached() {
        RuntimeEnvironment.setFontScale(2f)
        addAnnaAndBen()
        start {
            val minimum = with(Density(app)) { 48.dp.toPx() }
            listOf(R.string.suggestion_no, R.string.suggestion_later, R.string.suggestion_yes).forEach { answer ->
                val bounds =
                    compose.scrollTo(button(answer)).assertIsDisplayed().fetchSemanticsNode().touchBoundsInRoot
                assertTrue("${bounds.width} x ${bounds.height}", minOf(bounds.width, bounds.height) >= minimum - 1)
            }
        }
    }
}
