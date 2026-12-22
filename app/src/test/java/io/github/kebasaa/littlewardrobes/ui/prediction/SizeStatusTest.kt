package io.github.kebasaa.littlewardrobes.ui.prediction

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineEntity
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.growth.scrollToAndClick
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.inventory.closeSheet
import io.github.kebasaa.littlewardrobes.ui.inventory.recordSize
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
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
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val SLEEPSUIT = "clothing.sleepsuit_footed"
private const val BODYSUIT = "clothing.bodysuit_short"

/** What the wardrobe says about the size, the size "set by you" and the question about an outgrown one, in the app. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class SizeStatusTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun shows(@StringRes id: Int, vararg args: Any): SemanticsMatcher =
        hasText(text(id, *args), substring = true)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    /** What is said about the size, below the sizes; a tap opens the sheet where it is set. */
    private val note = SemanticsMatcher("shows what the size comes from") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == text(R.string.prediction_explain)
    }

    private val setButton = button(R.string.prediction_set)

    /** A size in the row of the wardrobe or of the dialog, with what TalkBack says about it. */
    private fun tile(size: String, @StringRes mark: Int? = null): SemanticsMatcher {
        val tile = hasContentDescription("Size $size,", substring = true) and isSelectable()
        return if (mark == null) tile else tile and hasContentDescription(text(mark), substring = true)
    }

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun start(test: () -> Unit) {
        compose.launchApp().use { test() }
    }

    private fun addAnna(size: String = "eu74"): String = app.addChild("Anna").id.also { app.recordSize(it, size) }

    /** Every line in the wardrobe, with everything that is stored about it. */
    private fun lines(childId: String): Set<InventoryLineEntity> = runBlocking {
        app.container.inventory.lines(childId, InventoryKind.CLOTHING).first().map { it.line }.toSet()
    }

    /** How many the family has and wants, by size. */
    private fun counts(childId: String): Map<String?, Pair<Int, Int>> =
        lines(childId).associate { it.sizeKey to (it.haveCount to it.wantCount) }

    private fun answered(childId: String): Set<String> = runBlocking {
        app.container.sizeStatus.answered(childId).first()
    }

    // The note and the marks

    @Test
    fun theNoteSaysWhichSizeIsInUseAndWhichComesNext() {
        val anna = addAnna()
        app.addClothes(anna, SLEEPSUIT, have = 4, want = 6, sizeKey = "eu74")
        app.addClothes(anna, SLEEPSUIT, have = 0, want = 3, sizeKey = "eu80")
        start {
            compose.waitFor(hasText("Estimate: size 74 now · 80 likely needed", substring = true)).assertIsDisplayed()
            compose.onNode(tile("74", R.string.prediction_mark_now_description)).assertIsSelected()
            compose.onNode(tile("80", R.string.prediction_mark_next_description)).assertIsDisplayed()

            compose.onNode(note).performClick()
            compose.waitFor(hasText("From the clothing size recorded on", substring = true)).assertIsDisplayed()
            compose.waitFor(setButton).assertIsDisplayed()
            compose.closeSheet()

            compose.scrollTo(hasText("Clothing still needed: 2 in size 74, 3 in size 80")).performClick()
            compose.waitFor(hasText(text(R.string.inventory_needed_title))).assertIsDisplayed()
        }
    }

    @Test
    fun anExpectedBabyHasNeitherEstimateNorMarks() {
        app.addPregnancy()
        start {
            compose.waitFor(button(R.string.pregnancy_wardrobe_prepare)).performClick()
            compose.waitFor(tile("56")).assertIsSelected()
            listOf(
                note,
                shows(R.string.prediction_now, "56"),
                hasContentDescription(text(R.string.prediction_mark_now_description), substring = true),
                hasContentDescription(text(R.string.prediction_mark_next_description), substring = true),
            ).forEach(::assertNotShown)
        }
    }

    // The question

    /** "Done when" of WP-6.2. */
    @Test
    fun nothingChangesWithoutAYes() {
        val anna = addAnna()
        app.addClothes(anna, SLEEPSUIT, have = 4, want = 6, sizeKey = "eu68")
        val before = lines(anna)
        start {
            compose.waitFor(hasText(text(R.string.prediction_move_title))).assertIsDisplayed()
            compose.onNode(shows(R.string.prediction_outgrown, "68")).assertIsDisplayed()
            assertEquals(before, lines(anna))
            assertEquals(emptySet<String>(), answered(anna))
        }
        // Left without an answer, it is asked again.
        start {
            compose.waitFor(hasText(text(R.string.prediction_move_title)))
            assertEquals(before, lines(anna))

            compose.onNode(button(R.string.prediction_no)).performClick()
            assertNotShown(hasText(text(R.string.prediction_move_title)))
            compose.waitUntil(timeoutMillis = 10_000) { answered(anna) == setOf("eu68") }
            assertEquals(before, lines(anna))
        }
        // A no is remembered.
        start {
            compose.waitFor(note)
            assertNotShown(hasText(text(R.string.prediction_move_title)))
            assertEquals(before, lines(anna))
        }
    }

    @Test
    fun aYesMovesWhatIsStillWantedAndCanBeUndone() {
        val anna = addAnna()
        app.addClothes(anna, SLEEPSUIT, have = 4, want = 6, sizeKey = "eu68")
        start {
            val question = "The clothes you have in size 68 stay listed there. " +
                "2 pieces of clothing are still wanted in size 68. Move them to size 74?"
            compose.waitFor(hasText(question)).assertIsDisplayed()
            compose.onNode(button(R.string.prediction_move_yes)).performClick()

            compose.waitFor(hasText(text(R.string.prediction_done_moved, "74"))).assertIsDisplayed()
            assertEquals(mapOf("eu68" to (4 to 4), "eu74" to (0 to 2)), counts(anna))
            assertNotShown(hasText(text(R.string.prediction_move_title)))

            compose.waitFor(button(R.string.prediction_undo)).performClick()
            compose.waitFor(hasText(text(R.string.prediction_move_title))).assertIsDisplayed()
            assertEquals(mapOf("eu68" to (4 to 6)), counts(anna))
            assertEquals(emptySet<String>(), answered(anna))
        }
    }

    @Test
    fun aYesTakesAnOutgrownSizeOutOfTheWardrobeOneAtATime() {
        val anna = addAnna()
        app.addClothes(anna, SLEEPSUIT, have = 2, want = 2, sizeKey = "eu68")
        app.addClothes(anna, SLEEPSUIT, have = 1, want = 1, sizeKey = "eu62")
        start {
            val question = "This takes size 68 out of this wardrobe, with the 2 pieces you have there. " +
                "If you keep them for a sibling, choose No."
            compose.waitFor(hasText(question)).assertIsDisplayed()
            compose.onNode(button(R.string.prediction_remove_yes)).performClick()

            compose.waitFor(hasText(text(R.string.prediction_done_removed, "68"))).assertIsDisplayed()
            assertEquals(mapOf("eu62" to (1 to 1)), counts(anna))
            // Size 62 is for another day.
            assertNotShown(hasText(text(R.string.prediction_remove_title)))

            compose.waitFor(button(R.string.prediction_undo)).performClick()
            compose.waitFor(hasText(question)).assertIsDisplayed()
            assertEquals(setOf<String?>("eu62", "eu68"), counts(anna).keys)
        }
    }

    // The size "set by you"

    /** The dialog in which the parents set the size. */
    private fun openDialog() {
        compose.waitFor(note).performClick()
        compose.waitFor(setButton).performClick()
    }

    private fun chooseInDialog(size: String) {
        openDialog()
        val inDialog = tile(size) and hasAnyAncestor(isDialog())
        compose.waitFor(inDialog).performClick()
        compose.waitFor(button(R.string.prediction_set_save)).performClick()
    }

    @Test
    fun theParentsSetTheSizeAndReturnToTheEstimate() {
        val anna = addAnna()
        start {
            compose.waitFor(shows(R.string.prediction_now, "74"))
            chooseInDialog("80")
            compose.waitFor(hasText(text(R.string.prediction_now_set_by_you, "80"))).assertIsDisplayed()
            compose.waitFor(hasText(text(R.string.prediction_done_set, "80"))).assertIsDisplayed()
            // The wardrobe goes to this size, and only the next one is an estimate.
            compose.waitFor(tile("80", R.string.prediction_mark_now_set_description)).assertIsSelected()
            compose.onNode(hasText("Estimate: size 86 likely needed", substring = true)).assertIsDisplayed()

            openDialog()
            compose.waitFor(button(R.string.prediction_set_remove)).performScrollTo().performClick()
            compose.waitFor(shows(R.string.prediction_now, "74")).assertIsDisplayed()
            assertNotShown(hasText(text(R.string.prediction_now_set_by_you, "80")))

            compose.waitFor(hasText(text(R.string.prediction_done_estimate))).assertIsDisplayed()
            compose.waitFor(button(R.string.prediction_undo)).performClick()
            compose.waitFor(hasText(text(R.string.prediction_now_set_by_you, "80"))).assertIsDisplayed()
            runBlocking {
                assertEquals("eu80", app.container.sizeStatus.currentOverride(anna).first()?.sizeKey)
            }
        }
    }

    @Test
    fun theFormForANewSizeSaysThatItEndsTheOneSet() {
        val anna = app.addChild("Anna").id
        runBlocking { app.container.sizeStatus.setOverride(anna, "eu80", LocalDate.now()) }
        start {
            compose.waitForWardrobe()
            compose.onNode(button(R.string.nav_growth)).performClick()
            compose.scrollToAndClick(button(R.string.growth_size))
            // It opens on the size in use now.
            compose.waitFor(tile("80")).assertIsSelected()
            compose.waitFor(hasText(text(R.string.prediction_set_ends, "80"))).performScrollTo().assertIsDisplayed()

            compose.waitFor(button(R.string.growth_save)).performScrollTo().performClick()
            compose.waitForWardrobe()
            runBlocking { assertNull(app.container.sizeStatus.currentOverride(anna).first()) }
        }
    }

    @Test
    fun withLargeTextEverythingCanStillBeReached() {
        RuntimeEnvironment.setFontScale(2f)
        val anna = addAnna()
        app.addClothes(anna, SLEEPSUIT, have = 4, want = 6, sizeKey = "eu68")
        app.addClothes(anna, BODYSUIT, have = 4, want = 6, sizeKey = "eu74")
        start {
            val minimum = with(Density(app)) { 48.dp.toPx() }
            listOf(
                // First, while the list is at its top: scrolling to a size moves only the rail it is on, not the page.
                tile("74"),
                note,
                hasText("Clothing still needed: 2 in size 74"),
                button(R.string.prediction_no),
                button(R.string.prediction_move_yes),
            ).forEach { matcher ->
                val bounds = compose.scrollTo(matcher).assertIsDisplayed().fetchSemanticsNode().touchBoundsInRoot
                assertTrue("${bounds.width} x ${bounds.height}", minOf(bounds.width, bounds.height) >= minimum - 1)
            }
        }
    }
}
