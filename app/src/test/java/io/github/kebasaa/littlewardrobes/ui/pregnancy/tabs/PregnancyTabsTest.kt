package io.github.kebasaa.littlewardrobes.ui.pregnancy.tabs

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.repo.BabyValues
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntryDetails
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.growth.scrollToAndClick
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancyEntry
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The four sections of a pregnancy, the same as those of a child (PREG-10). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class PregnancyTabsTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private val today = LocalDate.now()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    /** Of the bottom bar. */
    private fun tab(@StringRes label: Int): SemanticsMatcher = hasText(text(label)) and isSelectable()

    /** A value in the list of the Growth tab, which TalkBack reads with its date. */
    private fun row(value: String): SemanticsMatcher =
        hasContentDescription(value, substring = true) and hasClickAction()

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun waitUntilGone(matcher: SemanticsMatcher) {
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun goBack() {
        compose.waitFor(hasContentDescription(text(R.string.navigate_back))).performClick()
    }

    private fun ActivityScenario<MainActivity>.pressBack() {
        onActivity { it.onBackPressedDispatcher.onBackPressed() }
    }

    private fun checkup(daysAgo: Long, vararg babies: Pair<Int, BabyValues>) =
        PregnancyEntryDetails(today.minusDays(daysAgo), PregnancyEntryKind.CHECKUP, babies = babies.toMap())

    @Test
    fun aPregnancyHasTheSameSectionsAsAChild() {
        app.addPregnancy()
        compose.launchApp().use { scenario ->
            val tabs =
                listOf(R.string.nav_wardrobe, R.string.nav_timeline, R.string.nav_growth, R.string.nav_milestones)
            tabs.forEach { compose.waitFor(tab(it)).assertIsDisplayed() }
            compose.onNode(tab(R.string.nav_timeline)).assertIsSelected()

            tabs.forEach { label ->
                compose.onNode(tab(label)).performClick()
                compose.waitFor(tab(label) and isSelected())
                // The avatar stays: the switcher is in every section.
                compose.waitFor(hasContentDescription(text(R.string.child_switcher_description, "Baby")))
                    .assertIsDisplayed()
            }

            // Back to the timeline, and from there to the list.
            scenario.pressBack()
            compose.waitFor(tab(R.string.nav_timeline) and isSelected())
            compose.waitFor(button(R.string.birth_card))
            scenario.pressBack()
            compose.waitFor(button(R.string.start_add)).assertIsDisplayed()
        }
    }

    /** What the bottom bar remembers of a child never opens for a pregnancy, and the other way round. */
    @Test
    fun eachTabStillOpensAfterChangingBetweenAChildAndAPregnancy() {
        app.addChild("Anna")
        app.addPregnancy()
        compose.launchApp().use {
            compose.waitFor(hasText("Anna") and hasClickAction()).performClick()
            compose.waitFor(tab(R.string.nav_growth)).performClick()
            compose.waitFor(hasText(text(R.string.growth_size)))

            compose.waitFor(hasContentDescription(text(R.string.child_switcher_description, "Anna"))).performClick()
            compose.waitFor(hasText("Baby") and isSelectable()).performClick()
            compose.waitFor(button(R.string.birth_card))
            compose.onNode(tab(R.string.nav_growth)).performClick()
            // Both pages have the same title while they are empty, but not the same text.
            compose.waitFor(hasText(text(R.string.pregnancy_growth_empty_text)))
            assertNotShown(hasText(text(R.string.growth_size)))

            compose.waitFor(hasContentDescription(text(R.string.child_switcher_description, "Baby"))).performClick()
            compose.waitFor(hasText("Anna") and isSelectable()).performClick()
            compose.waitFor(tab(R.string.nav_wardrobe) and isSelected())
            compose.onNode(tab(R.string.nav_growth)).performClick()
            compose.waitFor(hasText(text(R.string.growth_size)))
            assertNotShown(hasText(text(R.string.pregnancy_growth_empty_text)))
        }
    }

    @Test
    fun theWardrobeIsThatOfTheChosenBaby() {
        val id = app.addPregnancy(PregnancyDetails(babyCount = 2, names = listOf(null, "Mia")))
        val sleepsuit = "clothing.sleepsuit_footed"
        app.addClothes(FixedIds.expectedBaby(id, 1), sleepsuit, have = 1, want = 3, sizeKey = "eu56")
        app.addClothes(FixedIds.expectedBaby(id, 2), sleepsuit, have = 4, want = 6, sizeKey = "eu56")
        compose.launchApp().use {
            compose.onNode(tab(R.string.nav_wardrobe)).performClick()
            compose.waitFor(hasText("1 of 3")).assertIsDisplayed()

            compose.onNode(hasText("Mia") and isSelectable()).performClick()
            compose.waitFor(hasText("4 of 6")).assertIsDisplayed()
            assertNotShown(hasText("1 of 3"))
        }
    }

    /** Nothing to enter but at a check-up, and the list follows at once. */
    @Test
    fun growthShowsTheValuesOfTheCheckups() {
        val id = app.addPregnancy(PregnancyDetails(dueDate = today.plusDays(84)))
        app.addPregnancyEntry(id, checkup(56, 1 to BabyValues(estimatedWeightG = 330, femurLengthMm = 32.5)))
        app.addPregnancyEntry(id, checkup(28, 1 to BabyValues(heartRateBpm = 150, estimatedWeightG = 650)))
        compose.launchApp().use {
            compose.onNode(tab(R.string.nav_growth)).performClick()
            val weight = text(R.string.pregnancy_estimated_weight)
            compose.waitFor(hasContentDescription(text(R.string.pregnancy_growth_chart, weight))).assertIsDisplayed()
            compose.scrollTo(row("Estimated weight 330\u00A0g")).assertIsDisplayed()
            // The week is calculated, so it is marked as that.
            compose.scrollTo(row("24 weeks")).assertIsDisplayed()
            assertNotShown(row("Femur length"))

            compose.scrollToAndClick(hasText(text(R.string.pregnancy_femur)) and isSelectable())
            compose.scrollTo(row("Femur length 32.5\u00A0mm")).assertIsDisplayed()
            assertNotShown(row("Estimated weight"))

            // The value opens the check-up it is from. Removing that can be undone here.
            compose.scrollToAndClick(row("Femur length"))
            compose.waitFor(button(R.string.pregnancy_entry_remove)).performScrollTo().performClick()
            compose.waitFor(button(R.string.growth_undo)).assertIsDisplayed()
            waitUntilGone(row("Femur length"))
            compose.onNode(button(R.string.growth_undo)).performClick()
            compose.waitFor(hasText(text(R.string.pregnancy_femur)) and isSelectable())
        }
    }

    /** A chart for each kind of value, with the WHO's curves if there are any (PREG-12: without a judgement). */
    @Test
    fun aSwipeChangesBetweenTheCharts() {
        val id = app.addPregnancy(PregnancyDetails(dueDate = today.plusDays(84)))
        app.addPregnancyEntry(id, checkup(112, 1 to BabyValues(crownRumpMm = 55.0)))
        app.addPregnancyEntry(id, checkup(28, 1 to BabyValues(estimatedWeightG = 650, crownRumpMm = 200.0)))
        compose.launchApp().use {
            compose.onNode(tab(R.string.nav_growth)).performClick()
            fun chart(@StringRes value: Int) = hasContentDescription(text(R.string.pregnancy_growth_chart, text(value)))
            val lines = hasText(text(R.string.pregnancy_growth_lines), substring = true)
            compose.waitFor(chart(R.string.pregnancy_estimated_weight))
            compose.scrollTo(lines).assertIsDisplayed()

            compose.scrollTo(chart(R.string.pregnancy_estimated_weight)).performTouchInput { swipeLeft() }
            compose.waitFor(chart(R.string.pregnancy_crown_rump)).assertIsDisplayed()
            compose.waitFor(hasText(text(R.string.pregnancy_crown_rump)) and isSelectable() and isSelected())
            compose.scrollTo(hasText(text(R.string.pregnancy_growth_no_curves))).assertIsDisplayed()
            assertNotShown(lines)
            compose.scrollTo(row("Crown-rump length 55\u00A0mm")).assertIsDisplayed()

            compose.scrollTo(chart(R.string.pregnancy_crown_rump)).performTouchInput { swipeRight() }
            compose.waitFor(chart(R.string.pregnancy_estimated_weight)).assertIsDisplayed()
        }
    }

    @Test
    fun withoutADueDateThereIsAListButNoChart() {
        val id = app.addPregnancy()
        app.addPregnancyEntry(id, checkup(0, 1 to BabyValues(estimatedWeightG = 650)))
        compose.launchApp().use {
            compose.onNode(tab(R.string.nav_growth)).performClick()
            compose.waitFor(hasText(text(R.string.pregnancy_growth_no_due_date))).assertIsDisplayed()
            compose.scrollTo(row("Estimated weight 650\u00A0g")).assertIsDisplayed()
        }
    }

    @Test
    fun theFirstCheckupIsAddedFromGrowth() {
        app.addPregnancy()
        compose.launchApp().use {
            compose.onNode(tab(R.string.nav_growth)).performClick()
            compose.waitFor(hasText(text(R.string.pregnancy_growth_empty_title))).assertIsDisplayed()
            compose.waitFor(button(R.string.pregnancy_entry_add)).performClick()
            compose.waitFor(hasText(text(R.string.pregnancy_entry_new))).assertIsDisplayed()
            goBack()
            compose.waitFor(tab(R.string.nav_growth) and isSelected())
        }
    }

    /** There to look at, but nothing can be recorded before the birth. */
    @Test
    fun theMilestonesAreGreyedOut() {
        app.addPregnancy()
        compose.launchApp().use {
            compose.onNode(tab(R.string.nav_milestones)).performClick()
            compose.waitFor(hasText(text(R.string.pregnancy_milestones_hint))).assertIsDisplayed()
            val headLift = hasText(text(R.string.milestone_gross_head_lift))
            compose.scrollTo(headLift).assertIsDisplayed().assertIsNotEnabled()
            assertNotShown(headLift and hasClickAction())
        }
    }
}
