package io.github.kebasaa.littlewardrobes.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.inventory.recordSize
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The "+" in the bottom bar opens the form of each thing that it offers, from every tab. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class AddSheetTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun tab(@StringRes label: Int): SemanticsMatcher = hasText(text(label)) and isSelectable()

    private fun openSheet(name: String) {
        compose.waitFor(hasContentDescription(text(R.string.add_description, name))).performClick()
        compose.waitFor(hasText(text(R.string.add_title, name))).assertIsDisplayed()
    }

    /** Also if a part of the sheet is out of sight. */
    private fun choose(@StringRes choice: Int) {
        compose.waitFor(button(choice)).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun goBack() {
        compose.waitFor(hasContentDescription(text(R.string.navigate_back))).performClick()
        compose.waitFor(tab(R.string.nav_wardrobe))
    }

    @Test
    fun forAChildEachChoiceOpensItsForm() {
        val anna = app.addChild("Anna")
        app.recordSize(anna.id, "eu68")
        compose.launchApp().use {
            compose.waitFor(tab(R.string.nav_growth)).performClick()
            compose.waitFor(tab(R.string.nav_growth) and isSelected())

            openSheet("Anna")
            choose(R.string.add_measurement)
            compose.waitFor(hasText(text(R.string.growth_form_new))).assertIsDisplayed()
            goBack()

            openSheet("Anna")
            choose(R.string.add_photo)
            compose.waitFor(hasText(text(R.string.photos_form_new))).assertIsDisplayed()
            goBack()

            // Clothes go to the size in use now.
            openSheet("Anna")
            choose(R.string.inventory_clothing)
            compose.waitFor(hasText(text(R.string.inventory_add_items))).assertIsDisplayed()
            goBack()

            // Which kind of size is asked first.
            openSheet("Anna")
            choose(R.string.add_size)
            choose(R.string.shoes_size_form_new)
            compose.waitFor(hasText(text(R.string.shoes_size_choose))).assertIsDisplayed()
            goBack()

            // A milestone is chosen from the list, where its tab shows it.
            openSheet("Anna")
            choose(R.string.add_milestone)
            compose.waitFor(tab(R.string.nav_milestones) and isSelected())
            openSheet("Anna")
            compose.waitFor(button(R.string.add_milestone_own))
        }
    }

    /** Two rows of the sheet: what fits the tab is above everything else. */
    @Test
    fun theFittingChoiceIsOnTop() {
        app.addChild("Anna")
        compose.launchApp().use {
            compose.waitFor(tab(R.string.nav_timeline)).performClick()
            compose.waitFor(tab(R.string.nav_timeline) and isSelected())
            openSheet("Anna")
            val photo = compose.waitFor(button(R.string.add_photo)).fetchSemanticsNode().boundsInRoot
            val measurement = compose.waitFor(button(R.string.add_measurement)).fetchSemanticsNode().boundsInRoot
            assertTrue("$photo, $measurement", photo.bottom <= measurement.top)
            assertTrue("$photo, $measurement", photo.width > measurement.width)
        }
    }

    @Test
    fun forAPregnancyAnEntryStartsWithItsKind() {
        app.addPregnancy(PregnancyDetails())
        compose.launchApp().use {
            openSheet("Baby")
            // Before the birth there is no size to record.
            assertEquals(0, compose.onAllNodes(button(R.string.add_size)).fetchSemanticsNodes().size)
            choose(R.string.pregnancy_kind_ultrasound)
            compose.waitFor(hasText(text(R.string.pregnancy_entry_new))).assertIsDisplayed()
            compose.waitFor(tab(R.string.pregnancy_kind_ultrasound) and isSelected())
        }
    }
}
