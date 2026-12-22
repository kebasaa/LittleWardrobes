package io.github.kebasaa.littlewardrobes.ui.pregnancy.wardrobe

import androidx.annotation.PluralsRes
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
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The way from a closed pregnancy record to copying or moving its wardrobe (B11), and when there is none. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class ClosedWardrobeTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private val entry = hasText(text(R.string.suggestion_closed_wardrobe), substring = true)

    private val disclaimer = hasText(text(R.string.pregnancy_disclaimer))

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun count(@PluralsRes id: Int, count: Int): String = app.resources.getQuantityString(id, count, count)

    private fun button(@StringRes id: Int, vararg args: Any): SemanticsMatcher =
        hasText(text(id, *args)) and hasClickAction()

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun addClothes(childId: String) {
        app.addClothes(childId, "clothing.sleepsuit_footed", have = 4, want = 6, sizeKey = "eu56")
    }

    private fun clothing(childId: String): Int =
        runBlocking { app.container.inventory.lines(childId, InventoryKind.CLOTHING).first().size }

    private fun close(pregnancyId: String) = runBlocking { app.container.pregnancies.close(pregnancyId) }

    /** From the start of the app through Settings to the only closed record. */
    private fun openRecord(test: () -> Unit) {
        compose.launchApp().use {
            compose.waitFor(hasContentDescription(text(R.string.more_options))).performClick()
            compose.waitFor(button(R.string.menu_settings)).performClick()
            compose.waitFor(button(R.string.pregnancy_settings_records)).performScrollTo().performClick()
            compose.waitFor(button(R.string.pregnancy_closed)).performClick()
            compose.waitFor(button(R.string.pregnancy_reopen))
            // The wardrobe is right above it, if it is there.
            compose.scrollTo(disclaimer)
            test()
        }
    }

    @Test
    fun theWardrobeIsMovedFromTheRecord() {
        val anna = app.addChild("Anna").id
        val id = app.addPregnancy()
        val baby = FixedIds.expectedBaby(id, 1)
        addClothes(baby)
        close(id)
        openRecord {
            compose.scrollTo(button(R.string.suggestion_closed_wardrobe)).performClick()
            // Nothing is chosen beforehand.
            compose.waitFor(hasText(count(R.plurals.transfer_selected, 0))).assertIsDisplayed()
            val size = text(R.string.inventory_size_heading, "56", text(R.string.catalogue_size_eu56))
            val item = count(R.plurals.transfer_items, 1)
            compose.onNode(hasContentDescription("$size, $item")).performClick()
            compose.waitFor(hasText(count(R.plurals.transfer_selected, 1)))
            compose.onNode(hasText(text(R.string.transfer_next))).performClick()
            compose.waitFor(hasText(text(R.string.transfer_move_text, "Anna"))).performClick()
            compose.waitFor(hasText(count(R.plurals.transfer_move_confirm, 1))).performClick()
            compose.waitFor(hasText(text(R.string.transfer_done))).performClick()

            // Nothing is left, so the record does not mention a wardrobe any more.
            compose.waitFor(disclaimer)
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(entry).fetchSemanticsNodes().isEmpty() }
            assertEquals(listOf(1, 0), listOf(clothing(anna), clothing(baby)))
        }
    }

    @Test
    fun withSeveralBabiesOnlyTheWardrobesThatHoldSomethingAreNamed() {
        app.addChild("Anna")
        val id = app.addPregnancy(PregnancyDetails(babyCount = 3, names = listOf(null, "Mia", null)))
        addClothes(FixedIds.expectedBaby(id, 2))
        addClothes(FixedIds.expectedBaby(id, 3))
        close(id)
        openRecord {
            compose.scrollTo(button(R.string.suggestion_closed_wardrobe_of, "Mia"))
            compose.scrollTo(button(R.string.suggestion_closed_wardrobe_of, "Baby 3"))
            assertEquals(2, compose.onAllNodes(entry).fetchSemanticsNodes().size)
        }
    }

    @Test
    fun nothingIsShownForAnEmptyWardrobe() {
        app.addChild("Anna")
        close(app.addPregnancy())
        openRecord { assertNotShown(entry) }
    }

    /** The next screen would say that there is no other child. */
    @Test
    fun nothingIsShownIfNobodyCouldReceiveIt() {
        val id = app.addPregnancy()
        addClothes(FixedIds.expectedBaby(id, 1))
        close(id)
        openRecord { assertNotShown(entry) }
    }

    @Test
    fun anOngoingPregnancyDoesNotHaveIt() {
        val id = app.addPregnancy()
        addClothes(FixedIds.expectedBaby(id, 1))
        compose.launchApp().use {
            // Not the tab of the same name.
            compose.waitFor(button(R.string.pregnancy_wardrobe) and !isSelectable()).assertIsDisplayed()
            assertNotShown(entry)
        }
    }
}
