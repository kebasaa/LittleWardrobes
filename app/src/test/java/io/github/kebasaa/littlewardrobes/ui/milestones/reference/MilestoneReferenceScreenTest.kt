package io.github.kebasaa.littlewardrobes.ui.milestones.reference

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.data.repo.ChildDetails
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneNames
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneReference
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneSex
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.milestones.addMilestone
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The typical ages in the form of a milestone and at the top of the Milestones tab. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class MilestoneReferenceScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private val disclaimer = hasText(text(R.string.common_comparison_disclaimer))

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun assertNoResult() = listOf(
        R.string.milestones_typical_earlier,
        R.string.milestones_typical_earlier_or_within,
        R.string.milestones_typical_within,
        R.string.milestones_typical_within_or_later,
        R.string.milestones_typical_later,
        R.string.milestones_typical_unknown,
    ).forEach { assertNotShown(hasText(text(it))) }

    private fun start(test: () -> Unit) {
        compose.launchApp().use {
            compose.waitForWardrobe()
            compose.onNode(button(R.string.nav_milestones)).performClick()
            compose.waitFor(hasSetTextAction())
            test()
        }
    }

    /** @param query a part of [name], which the search field would show as well. */
    private fun open(query: String, name: String) {
        compose.waitFor(hasSetTextAction()).performTextReplacement(query)
        compose.waitFor(hasText(name) and hasClickAction()).performClick()
    }

    /** The WHO's range with a result, the CDC's sentence, and not the median of the third source. */
    @Test
    fun aRecordedMilestoneIsComparedWithTheRange() {
        val anna = app.addChild("Anna").id
        app.addMilestone(anna, "gross.sit_alone", Achieved.OnDate(LocalDate.of(2025, 7, 10)))
        start {
            open("sitting without", "Sitting without support")

            compose.waitFor(hasText(text(R.string.milestones_typical_within))).performScrollTo().assertIsDisplayed()
            compose.waitFor(
                hasContentDescription(
                    "Typical range (percentiles 1 to 99): 3.8 to 9.2 months. " +
                        "Median, not a target: 5.9 months. Your child: 5.9 months",
                ),
            )
            compose.waitFor(hasText("Most children (about 75\u00A0%) do this by about 9 months."))
            assertNotShown(hasText("Half of the children", substring = true))
            compose.waitFor(disclaimer).performScrollTo().assertIsDisplayed()

            val names = MilestoneNames(app)
            val notes = listOf("who_mgrs_2006", "cdc_ltsae_2022").map { hasText(names.sourceNote(it)) }
            notes.forEach { assertNotShown(it) }
            compose.waitFor(button(R.string.milestones_typical_about_sources)).performScrollTo().performClick()
            notes.forEach { compose.waitFor(it).performScrollTo().assertIsDisplayed() }
        }
    }

    /** The form suggests today, which is nothing the parents have said. */
    @Test
    fun aNewRecordIsComparedOnceItHasAnAge() {
        app.addChild("Anna")
        start {
            open("sitting without", "Sitting without support")
            compose.waitFor(
                hasContentDescription(
                    "Typical range (percentiles 1 to 99): 3.8 to 9.2 months. Median, not a target: 5.9 months",
                ),
            )
            assertNoResult()

            compose.waitFor(hasText(text(R.string.milestones_at_age)) and isSelectable()).performClick()
            compose.waitFor(hasText(text(R.string.milestones_age_from)) and hasSetTextAction())
                .performScrollTo()
                .performTextInput("9")
            compose.waitFor(hasText(text(R.string.milestones_typical_within_or_later)))
            compose.waitFor(hasText(text(R.string.milestones_typical_fits_both)))
            compose.waitFor(hasContentDescription("Your child: about 9 months", substring = true))
        }
    }

    /** Neither the CDC's age nor a median alone gives a result, also when the child was older. */
    @Test
    fun sourcesWithoutARangeGiveNoResult() {
        val anna = app.addChild("Anna").id
        app.addMilestone(anna, "fine.pincer_grip", Achieved.AtAge(14))
        start {
            open("pincer", "Pincer grip")
            compose.waitFor(hasText("Your child: about 14 months"))
            compose.waitFor(hasText("Most children (about 75\u00A0%) do this by about 12 months."))
            compose.waitFor(hasText("Half of the children did this by about 9.4 months (median, not a target)."))
            compose.waitFor(disclaimer)
            assertNoResult()
        }
    }

    @Test
    fun aMilestoneWithoutASourceHasNoTypicalAges() {
        val anna = app.addChild("Anna").id
        app.addMilestone(anna, "gross.belly_crawl", Achieved.AtAge(6))
        start {
            open("crawling on the", "Crawling on the tummy")
            compose.waitFor(hasText(text(R.string.milestones_form_edit)))
            compose.waitFor(hasText(text(R.string.milestones_note)) and hasSetTextAction())
            assertNotShown(hasText(text(R.string.milestones_typical_title)))
            assertNotShown(disclaimer)
        }
    }

    /** The latest one with a range of the WHO is above the list, with the disclaimer; the others are not mentioned. */
    @Test
    fun theLatestMilestoneWithARangeIsOnTop() {
        val anna = app.addChild("Anna").id
        app.addMilestone(anna, "gross.sit_alone", Achieved.OnDate(LocalDate.of(2025, 7, 10)))
        app.addMilestone(anna, "gross.run", Achieved.AtAge(15))
        start {
            val range = "Typical range (percentiles 1 to 99): 3.8 to 9.2 months. Your child: 5.9 months"
            val card = hasContentDescription(range) and hasText("Sitting without support")
            compose.waitFor(card and hasText(text(R.string.milestones_typical_within))).assertIsDisplayed()
            compose.onNode(card and disclaimer and hasText("WHO Motor Development Study: 3.8 to 9.2 months"))
                .assertExists()

            compose.waitFor(hasText(text(R.string.milestones_tab_language)) and isSelectable())
                .performScrollTo().performClick()
            assertNotShown(disclaimer)
            compose.waitFor(hasText(text(R.string.milestones_domain_gross_motor)) and isSelectable())
                .performScrollTo().performClick()
            compose.waitFor(card).performClick()
            compose.waitFor(hasText(text(R.string.milestones_form_edit)))
            compose.waitFor(hasText(text(R.string.milestones_typical_title)))
        }
    }

    @Test
    fun theBarEndsAtARoundAgeAfterTheRangeAndTheChild() {
        fun window(vararg percentiles: Pair<Int, Double>) =
            MilestoneReference.Window("gross.walk_alone", "who_mgrs_2006", MilestoneSex.ALL, mapOf(*percentiles))

        assertEquals(12, barEnd(window(1 to 3.8, 50 to 5.9, 99 to 9.2), untilMonths = 5.9))
        assertEquals(24, barEnd(window(1 to 8.2, 50 to 12.0, 99 to 17.6), untilMonths = 13.0))
        assertEquals(36, barEnd(window(1 to 8.2, 50 to 12.0, 99 to 17.6), untilMonths = 30.0))
    }

    private fun addChildOfDays(days: Long): String = runBlocking {
        app.container.children.create(
            ChildDetails(birthDate = LocalDate.now().minusDays(days), gender = Gender.NEUTRAL, name = "Kim"),
        ).id
    }

    /** 700 days are 23 months. */
    @Test
    fun theMilestonesAroundThisAgeOpenWithATap() {
        val kim = addChildOfDays(700)
        app.addMilestone(kim, "gross.run", Achieved.AtAge(15))
        start {
            compose.waitFor(button(R.string.milestones_typical_around)).assertIsDisplayed()
            assertNotShown(disclaimer)

            compose.onNode(button(R.string.milestones_typical_around)).performClick()
            compose.waitFor(hasText(text(R.string.milestones_typical_around_intro))).assertIsDisplayed()
            compose.waitFor(disclaimer)
            compose.waitFor(
                hasText("Kicking a ball") and
                    hasText("Most children (about 75\u00A0%) do this by about 2 years.") and
                    hasClickAction(),
            ).performClick()
            compose.waitFor(hasText(text(R.string.milestones_form_new)))
        }
    }

    @Test
    fun anOlderChildHasNoMilestonesAroundThisAge() {
        addChildOfDays(3000)
        start {
            compose.waitFor(hasText("Lifting the head"))
            assertNotShown(button(R.string.milestones_typical_around))
        }
    }
}
