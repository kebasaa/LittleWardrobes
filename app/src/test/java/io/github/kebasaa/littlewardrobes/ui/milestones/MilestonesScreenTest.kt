package io.github.kebasaa.littlewardrobes.ui.milestones

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.data.repo.MilestoneDetails
import io.github.kebasaa.littlewardrobes.data.repo.details
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.growth.addPhoto
import io.github.kebasaa.littlewardrobes.ui.milestones.record.achievedText
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Milestones tab with its forms, in the app. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class MilestonesScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    /** As in `addChild`. */
    private val birth = LocalDate.of(2025, 1, 10)

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun timeText(achieved: Achieved): String = achievedText(app.resources, achieved, birth)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun field(@StringRes label: Int): SemanticsMatcher = hasText(text(label)) and hasSetTextAction()

    private fun row(name: String): SemanticsMatcher = hasText(name) and hasClickAction()

    private fun records(childId: String): List<MilestoneRecordEntity> =
        runBlocking { app.container.milestones.records(childId).first() }

    private fun saved(childId: String): List<MilestoneDetails> = records(childId).map { it.details }

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    /** Starts the app with its only child and opens the Milestones tab. */
    private fun start(test: (ActivityScenario<MainActivity>) -> Unit) {
        compose.launchApp().use { scenario ->
            compose.waitForWardrobe()
            compose.onNode(button(R.string.nav_milestones)).performClick()
            compose.waitFor(hasSetTextAction())
            test(scenario)
        }
    }

    /** It may be at the side of the others, out of view. */
    private fun openTab(@StringRes label: Int) {
        compose.waitFor(hasText(text(label)) and isSelectable()).performScrollTo().performClick()
    }

    /** Never the whole name, which the search field would then show too. */
    private fun search(query: String) {
        compose.waitFor(hasSetTextAction()).performTextReplacement(query)
    }

    private fun save() {
        compose.waitFor(button(R.string.milestones_save)).performScrollTo().performClick()
    }

    /** Two taps: the milestone and "Save". */
    @Test
    fun aMilestoneIsRecordedForToday() {
        val anna = app.addChild("Anna").id
        start {
            compose.waitFor(hasText(text(R.string.milestones_hint))).assertIsDisplayed()
            compose.waitFor(row("Lifting the head")).performClick()
            save()

            val today = Achieved.OnDate(LocalDate.now())
            compose.waitFor(hasText(timeText(today))).assertIsDisplayed()
            assertEquals(listOf(MilestoneDetails(today)), saved(anna))
            assertEquals("builtin:gross.head_lift", records(anna).single().definitionKey)
        }
    }

    /** "Done when" of WP-4.2. */
    @Test
    fun aMilestoneIsRecordedWithAnApproximateAge() {
        val anna = app.addChild("Anna").id
        start {
            search("waving")
            compose.waitFor(row("Waving goodbye")).performClick()
            compose.waitFor(hasText(text(R.string.milestones_at_age)) and isSelectable()).performClick()
            compose.waitFor(field(R.string.milestones_age_from)).performScrollTo().performTextInput("9")
            compose.waitFor(hasText("At about 9 months"))
            compose.onNode(field(R.string.milestones_age_to)).performScrollTo().performTextInput("11")
            compose.waitFor(hasText("Between 9 and 11 months"))
            compose.onNode(field(R.string.milestones_note)).performScrollTo().performTextInput("to grandma")
            save()

            compose.waitFor(row("Waving goodbye") and hasText("Between 9 and 11 months")).assertIsDisplayed()
            assertEquals(listOf(MilestoneDetails(Achieved.AtAge(9, 11), "to grandma")), saved(anna))
        }
    }

    @Test
    fun anImpossibleAgeIsExplainedAndNotSaved() {
        val anna = app.addChild("Anna").id
        start {
            compose.waitFor(row("Lifting the head")).performClick()
            compose.waitFor(hasText(text(R.string.milestones_at_age)) and isSelectable()).performClick()
            save()
            compose.waitFor(hasText(text(R.string.milestones_age_missing)))

            compose.onNode(field(R.string.milestones_age_from)).performScrollTo().performTextInput("9")
            compose.onNode(field(R.string.milestones_age_to)).performScrollTo().performTextInput("7")
            compose.waitFor(hasText(text(R.string.milestones_age_smaller)))
            compose.onNode(field(R.string.milestones_age_to)).performTextReplacement("900")
            compose.waitFor(hasText(text(R.string.milestones_age_future)))
            save()

            compose.waitForIdle()
            assertEquals(emptyList<MilestoneDetails>(), saved(anna))
        }
    }

    @Test
    fun unsavedInputSurvivesARotation() {
        val anna = app.addChild("Anna").id
        val photos = listOf(app.addPhoto("aa"), app.addPhoto("bb"))
        app.addMilestone(anna, "gross.head_lift", Achieved.OnDate(birth.plusMonths(2)), media = photos)
        start { scenario ->
            compose.waitFor(row("Lifting the head")).performClick()
            compose.waitFor(hasText(text(R.string.milestones_at_age)) and isSelectable()).performClick()
            compose.waitFor(field(R.string.milestones_age_from)).performScrollTo().performTextInput("2")
            compose.waitFor(hasContentDescription(text(R.string.media_picture_position, 2, 2)))
                .performScrollTo()
                .performClick()
            compose.waitFor(hasContentDescription(text(R.string.media_remove))).performClick()
            compose.waitFor(hasContentDescription(text(R.string.media_close))).performClick()
            val bringBack = app.resources.getQuantityString(R.plurals.milestones_media_back, 1, 1)
            compose.waitFor(hasText(bringBack))

            scenario.recreate()

            compose.waitFor(hasText("At about 2 months"))
            compose.waitFor(hasText(bringBack))
            save()
            compose.waitFor(row("Lifting the head") and hasText("At about 2 months"))
            val record = records(anna).single()
            assertEquals(Achieved.AtAge(2), record.details.achieved)
            val media = runBlocking { app.container.milestones.media(record.id).first() }
            assertEquals(listOf("aa"), media.map { it.asset.sha256 })
        }
    }

    @Test
    fun aRecordIsRemovedAndBroughtBack() {
        val anna = app.addChild("Anna").id
        app.addMilestone(anna, "gross.head_lift", Achieved.AtAge(2))
        start {
            compose.waitFor(row("Lifting the head") and hasText("At about 2 months")).performClick()
            compose.waitFor(button(R.string.milestones_remove)).performScrollTo().performClick()

            compose.waitFor(hasText(text(R.string.milestones_record_removed))).assertIsDisplayed()
            assertNotShown(hasText("At about 2 months"))
            assertEquals(emptyList<MilestoneDetails>(), saved(anna))

            compose.waitFor(button(R.string.growth_undo)).performClick()
            compose.waitFor(row("Lifting the head") and hasText("At about 2 months")).assertIsDisplayed()
        }
    }

    /** MS-03: what the search does not find becomes an own milestone, and is recorded right away. */
    @Test
    fun anOwnMilestoneIsAddedFromTheSearchAndRecorded() {
        val anna = app.addChild("Anna").id
        start {
            search("Première blague")
            compose.waitFor(button(R.string.milestones_own_from_search)).performClick()
            compose.waitFor(button(R.string.milestones_own_next)).performScrollTo().performClick()
            compose.waitFor(hasText(text(R.string.milestones_own_domain_missing)))

            compose.onNode(hasText(text(R.string.milestones_domain_social)) and isSelectable())
                .performScrollTo()
                .performClick()
            compose.waitFor(button(R.string.milestones_own_next)).performScrollTo().performClick()
            compose.waitFor(hasText(text(R.string.milestones_form_new)))
            save()

            compose.waitFor(hasText(text(R.string.milestones_domain_social)))
            search("PREMIERE")
            compose.waitFor(row("Première blague")).assertIsDisplayed()
            val own = runBlocking { app.container.milestones.ownMilestones.first() }.single()
            assertEquals(MilestoneRecordEntity.customKey(own.id), records(anna).single().definitionKey)
        }
    }

    @Test
    fun anOwnMilestoneIsEdited() {
        app.addChild("Anna")
        app.addOwnMilestone("First joke")
        start {
            search("joke")
            compose.waitFor(hasContentDescription(text(R.string.milestones_own_actions, "First joke"))).performClick()
            compose.waitFor(button(R.string.milestones_own_edit)).performClick()
            compose.waitFor(field(R.string.milestones_own_name)).performTextReplacement("First good joke")
            save()

            compose.waitFor(row("First good joke")).assertIsDisplayed()
        }
    }

    @Test
    fun anArchivedOneGoesButItsRecordsStay() {
        val anna = app.addChild("Anna").id
        app.addOwnMilestone("First joke")
        val sneeze = app.addOwnMilestone("First sneeze").id
        app.addMilestone(anna, MilestoneRecordEntity.customKey(sneeze), Achieved.AtAge(1))

        fun archive(name: String) {
            compose.waitFor(hasContentDescription(text(R.string.milestones_own_actions, name))).performClick()
            compose.waitFor(button(R.string.milestones_own_archive)).performClick()
            compose.waitFor(hasText(text(R.string.milestones_own_archived))).assertIsDisplayed()
        }
        start {
            search("joke")
            archive("First joke")
            compose.waitFor(button(R.string.milestones_own_from_search))
            compose.waitFor(button(R.string.growth_undo)).performClick()
            compose.waitFor(row("First joke")).assertIsDisplayed()

            search("sneeze")
            archive("First sneeze")
            compose.waitFor(row("First sneeze") and hasText("At about 1 month")).assertIsDisplayed()
            assertEquals(1, records(anna).size)
        }
    }

    /** A sync brings the record of the other parent while the form is open here. */
    @Test
    fun oneRecordedElsewhereInTheMeantimeIsAskedAbout() {
        val anna = app.addChild("Anna").id
        start {
            compose.waitFor(row("Lifting the head")).performClick()
            compose.waitFor(button(R.string.milestones_save))
            app.addMilestone(anna, "gross.head_lift", Achieved.AtAge(1), notes = "at the lake")

            compose.waitFor(hasText(text(R.string.milestones_recorded_meanwhile, "At about 1 month")))
                .assertIsDisplayed()
            save()

            val today = Achieved.OnDate(LocalDate.now())
            compose.waitFor(row("Lifting the head") and hasText(timeText(today))).assertIsDisplayed()
            assertEquals(listOf(MilestoneDetails(today, "at the lake")), saved(anna))
        }
    }

    @Test
    fun theRecordedOnesAreShownAloneAlsoUnknownOnes() {
        val anna = app.addChild("Anna").id
        app.addMilestone(anna, "cognitive.count_to_ten", Achieved.AtAge(12))
        app.addMilestone(anna, "builtin:social.from_a_newer_app", Achieved.AtAge(5))
        start {
            openTab(R.string.milestones_recorded)
            compose.waitFor(row("Counting to ten")).assertIsDisplayed()
            assertNotShown(row("Lifting the head"))

            compose.waitFor(row(text(R.string.milestones_unknown))).performClick()
            compose.waitFor(hasText(text(R.string.milestones_form_edit))).assertIsDisplayed()
        }
    }

    @Test
    fun aTabHasTheMilestonesOfItsDomain() {
        app.addChild("Anna")
        start {
            compose.waitFor(row("Lifting the head")).assertIsDisplayed()
            openTab(R.string.milestones_tab_social)
            compose.waitFor(row("First smile")).assertIsDisplayed()
            assertNotShown(row("Lifting the head"))

            // A search is in all of them, until another tab is chosen.
            search("lifting")
            compose.waitFor(row("Lifting the head")).assertIsDisplayed()
            openTab(R.string.milestones_tab_social)
            compose.waitFor(row("First smile")).assertIsDisplayed()
        }
    }

    /** The "+" adds one that is not in the list, to the domain in view. */
    @Test
    fun anOwnMilestoneStartsWithTheDomainOfItsTab() {
        app.addChild("Anna")
        start {
            openTab(R.string.milestones_tab_social)
            compose.waitFor(row("First smile"))
            compose.waitFor(hasContentDescription(text(R.string.add_description, "Anna"))).performClick()
            compose.waitFor(button(R.string.add_milestone_own)).performSemanticsAction(SemanticsActions.OnClick)
            compose.waitFor(hasText(text(R.string.milestones_domain_social)) and isSelectable()).assertIsSelected()
        }
    }

    @Test
    fun theTabFollowsTheCurrentChild() {
        val anna = app.addChild("Anna").id
        val ben = app.addChild("Ben").id
        app.addMilestone(anna, "gross.head_lift", Achieved.AtAge(1))
        app.addMilestone(ben, "gross.head_lift", Achieved.AtAge(3))
        compose.launchApp().use {
            compose.waitFor(hasText("Anna") and hasClickAction()).performClick()
            compose.waitForWardrobe()
            compose.onNode(button(R.string.nav_milestones)).performClick()
            compose.waitFor(hasText("At about 1 month"))

            compose.waitFor(hasContentDescription(text(R.string.child_switcher_description, "Anna"))).performClick()
            compose.waitFor(hasText("Ben") and isSelectable()).performClick()

            compose.waitFor(hasText("At about 3 months")).assertIsDisplayed()
            assertNotShown(hasText("At about 1 month"))
        }
    }
}
