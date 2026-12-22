package io.github.kebasaa.littlewardrobes.ui.timeline.feed

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeDetails
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.growth.addMeasurement
import io.github.kebasaa.littlewardrobes.ui.growth.addPhoto
import io.github.kebasaa.littlewardrobes.ui.growth.addSize
import io.github.kebasaa.littlewardrobes.ui.growth.ageAt
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.growth.scrollToAndClick
import io.github.kebasaa.littlewardrobes.ui.milestones.addMilestone
import io.github.kebasaa.littlewardrobes.ui.milestones.addOwnMilestone
import io.github.kebasaa.littlewardrobes.ui.timeline.addTimelineEvent
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Timeline tab, in the app. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class TimelineScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    /** As in `addChild`. */
    private val birth = LocalDate.of(2025, 1, 10)

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun cm(number: String) = text(R.string.growth_value_cm, number)

    private fun size(eu: String, age: String) = text(R.string.timeline_size_worn, eu, age)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun card(headline: String): SemanticsMatcher = hasText(headline) and hasClickAction()

    private val all = hasText(text(R.string.timeline_filter_all)) and isSelectable()

    /** The bottom bar has items "Growth" and "Milestones" too. */
    private fun tab(filter: TimelineFilter): SemanticsMatcher =
        hasText(text(filter.label)) and isSelectable() and hasAnySibling(all)

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    /** Waits for the list to have changed after a tap. */
    private fun waitUntilGone(matcher: SemanticsMatcher) {
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun goBack() {
        compose.waitFor(hasContentDescription(text(R.string.navigate_back))).performClick()
    }

    /** Starts the app with its only child and opens the Timeline tab. */
    private fun start(test: (ActivityScenario<MainActivity>) -> Unit) {
        compose.launchApp().use { scenario ->
            compose.waitForWardrobe()
            compose.onNode(button(R.string.nav_timeline)).performClick()
            test(scenario)
        }
    }

    @Test
    fun anEmptyTimelineSaysWhatWillAppear() {
        app.addChild("Anna")
        start {
            compose.waitFor(hasText(text(R.string.timeline_empty_title))).assertIsDisplayed()
            assertNotShown(all)
        }
    }

    /** "Done when" of WP-5.1. */
    @Test
    fun theTabsShowAPartOrEverything() {
        val anna = app.addChild("Anna").id
        app.addMeasurement(anna, birth.plusMonths(6), height = 68.5, photos = listOf(app.addPhoto("aa")))
        app.addMeasurement(anna, birth.plusMonths(4), height = 62.0)
        app.addMilestone(anna, "social.first_smile", Achieved.AtAge(1, 2))
        app.addSize(anna, birth.plusMonths(3), "eu62")
        app.addTimelineEvent(anna, birth.plusMonths(8), TimelineEventType.OTHER, title = "First day at nursery")
        val withPhoto = card(cm("68.5"))
        val measured = card(cm("62"))
        val smile = card("First smile")
        val firstSize = card(size("62", "1–3 months"))
        val nursery = hasText("First day at nursery")
        start {
            listOf(withPhoto, measured, smile, firstSize, nursery).forEach { compose.waitFor(it) }

            compose.waitFor(all).assertIsSelected()
            // Subtracted from what was entered, so no estimate.
            val gain = "${cm("6.5")} taller than in "
            compose.waitFor(withPhoto and hasText(gain, substring = true)).assertIsDisplayed()

            compose.waitFor(tab(TimelineFilter.MILESTONES)).performScrollTo().performClick()
            waitUntilGone(measured)
            compose.waitFor(tab(TimelineFilter.MILESTONES)).assertIsSelected()
            compose.waitFor(smile).assertIsDisplayed()
            listOf(withPhoto, firstSize, nursery).forEach { assertNotShown(it) }

            // The photo belongs to a measurement, which is shown for it.
            compose.waitFor(tab(TimelineFilter.PHOTOS)).performScrollTo().performClick()
            compose.waitFor(withPhoto).assertIsDisplayed()
            listOf(measured, smile, firstSize, nursery).forEach { assertNotShown(it) }

            compose.waitFor(all).performScrollTo().performClick()
            listOf(withPhoto, measured, smile, firstSize, nursery).forEach { compose.waitFor(it) }
        }
    }

    /** None leads to an empty list, and one alone would change nothing. */
    @Test
    fun onlyUsefulFiltersAreThere() {
        val anna = app.addChild("Anna").id
        app.addMeasurement(anna, birth.plusMonths(4), height = 62.0)
        start {
            compose.waitFor(card(cm("62")))
            assertNotShown(all)

            app.addSize(anna, birth.plusMonths(3), "eu62")
            compose.waitFor(tab(TimelineFilter.SIZES))
            compose.waitFor(tab(TimelineFilter.MEASUREMENTS))
            assertNotShown(tab(TimelineFilter.EVENTS))
        }
    }

    /**
     * The month with the child's age in it, and the day; the age again where it was another one on that day. An
     * approximate one is marked and has no date (GEN-02).
     */
    @Test
    fun theCardsSayWhenItWas() {
        val anna = app.addChild("Anna").id
        val day = birth.plusMonths(9)
        app.addMeasurement(anna, day, height = 72.0, note = "At home")
        app.addMilestone(anna, "social.first_smile", Achieved.AtAge(1, 2))
        app.addMilestone(anna, "gross.sit_alone", Achieved.AtAge(7))
        // The day before she turns five months.
        val younger = birth.plusMonths(5).minusDays(1)
        app.addMeasurement(anna, younger, height = 64.0)
        val nineMonths = checkNotNull(ageAt(app.resources, birth, day))
        val fourMonths = checkNotNull(ageAt(app.resources, birth, younger))
        start {
            compose.waitFor(card(cm("72")) and hasText(dayText(day)) and hasText("At home")).assertIsDisplayed()
            val month = monthText(YearMonth.from(day), LocalDate.now())
            compose.waitFor(hasText(month) and hasText(nineMonths)).assertIsDisplayed()
            compose.waitFor(card(cm("64")) and hasText(text(R.string.growth_date_age, dayText(younger), fourMonths)))
                .assertIsDisplayed()
            compose.waitFor(card("First smile") and hasText("Between 1 and 2 months")).assertIsDisplayed()
            compose.waitFor(hasText("At about 7 months")).assertIsDisplayed()
            // What TalkBack reads tells the height from the weight, and always has the year and the age.
            val spoken = "Height ${cm("72")}, " + text(R.string.growth_date_age, formatDate(day), nineMonths)
            compose.waitFor(hasContentDescription(spoken, substring = true)).assertIsDisplayed()
        }
    }

    @Test
    fun childPhotosAndEventsOpenTheirScreens() {
        val anna = app.addChild("Anna").id
        app.addTimelineEvent(
            anna,
            birth.plusMonths(3),
            TimelineEventType.CHILD_PHOTO,
            description = "In the snow",
            media = listOf(app.addPhoto("aa")),
        )
        app.addTimelineEvent(anna, birth.plusMonths(2), TimelineEventType.OTHER)
        // What can be left after a merge: its photo is gone, but it can still be removed.
        app.addTimelineEvent(anna, birth.plusMonths(4), TimelineEventType.CHILD_PHOTO, description = "No photo")
        start {
            compose.scrollToAndClick(card("In the snow"))
            compose.waitFor(hasText(text(R.string.media_picture_position, 1, 1))).assertIsDisplayed()
            goBack()
            compose.scrollToAndClick(card(text(R.string.timeline_kind_event)))
            compose.waitFor(hasText(text(R.string.events_form_edit))).assertIsDisplayed()
            goBack()
            compose.scrollToAndClick(card("No photo"))
            compose.waitFor(hasText(text(R.string.photos_form_edit))).assertIsDisplayed()
        }
    }

    /** Records of a newer app on the other phone, and what can be left after a merge. */
    @Test
    fun incompleteAndUnknownRecordsAreShown() {
        val anna = app.addChild("Anna").id
        val measurement = app.addMeasurement(anna, birth.plusMonths(4), height = 62.0)
        runBlocking {
            app.container.writer.update(app.container.tables.measurements, measurement.id) { it.copy(heightCm = null) }
        }
        app.addSize(anna, birth.plusMonths(3), "eu999")
        app.addMilestone(anna, "social.from_a_newer_app", Achieved.AtAge(5))
        start {
            compose.waitFor(card(text(R.string.growth_no_value))).assertIsDisplayed()
            compose.waitFor(hasText(text(R.string.growth_size_unknown))).assertIsDisplayed().assertHasNoClickAction()
            compose.waitFor(card(text(R.string.milestones_unknown))).performClick()
            compose.waitFor(hasText(text(R.string.milestones_form_edit))).assertIsDisplayed()
        }
    }

    /** Each form is in its own feature; the undo of all of them is here. */
    @Test
    fun entriesAreOpenedRemovedAndBroughtBack() {
        val anna = app.addChild("Anna").id
        app.addMeasurement(anna, birth.plusMonths(6), height = 68.5)
        app.addSize(anna, birth.plusMonths(3), "eu62")
        runBlocking {
            app.container.shoeSizeStatus.create(anna, ShoeSizeDetails(birth.plusMonths(12), "shoe_eu24"))
        }
        val swing = app.addOwnMilestone("First time on a swing").id
        app.addMilestone(anna, "custom:$swing", Achieved.AtAge(5))

        fun removeAndUndo(headline: String, @StringRes remove: Int) {
            compose.waitFor(card(headline)).performClick()
            compose.waitFor(button(remove)).performScrollTo().performClick()
            compose.waitFor(hasText(text(R.string.timeline_removed))).assertIsDisplayed()
            waitUntilGone(card(headline))
            compose.waitFor(button(R.string.growth_undo)).performClick()
            compose.waitFor(card(headline)).assertIsDisplayed()
            waitUntilGone(hasText(text(R.string.timeline_removed)))
        }
        start {
            removeAndUndo(cm("68.5"), R.string.growth_remove_measurement)
            removeAndUndo(size("62", "1–3 months"), R.string.growth_size_remove)
            removeAndUndo("First time on a swing", R.string.milestones_remove)
            removeAndUndo(
                text(R.string.shoes_size_heading, "EU 24", "UK 7 · US 7.5C"),
                R.string.shoes_size_remove,
            )
        }
    }

    /** One measurement a week, until July 2026. The height is the number of the week. */
    private fun addManyMeasurements(childId: String) {
        (1..80).forEach { week ->
            app.addMeasurement(childId, birth.plusWeeks(week.toLong()), height = week.toDouble())
        }
        app.addSize(childId, birth, "eu50")
    }

    @Test
    fun filtersAndPlaceSurviveARotationAndAnotherScreen() {
        addManyMeasurements(app.addChild("Anna").id)
        val old = hasText(cm("10"))
        start { scenario ->
            compose.waitFor(tab(TimelineFilter.MEASUREMENTS)).performClick()
            compose.waitFor(tab(TimelineFilter.MEASUREMENTS) and isSelected())
            compose.scrollTo(old).assertIsDisplayed()

            scenario.recreate()
            compose.waitFor(tab(TimelineFilter.MEASUREMENTS) and isSelected())
            compose.waitFor(old).assertIsDisplayed()

            compose.scrollToAndClick(old)
            compose.waitFor(button(R.string.growth_remove_measurement))
            goBack()
            compose.waitFor(tab(TimelineFilter.MEASUREMENTS) and isSelected())
            compose.waitFor(old).assertIsDisplayed()

            // Another tab and back.
            compose.waitForWardrobe().performClick()
            compose.waitFor(button(R.string.nav_timeline)).performClick()
            compose.waitFor(tab(TimelineFilter.MEASUREMENTS) and isSelected())
            compose.waitFor(old).assertIsDisplayed()
        }
    }

    /** Not at the heading that was at the top before: the newer entries are above it. */
    @Test
    fun everythingStartsAtTheTopAgain() {
        addManyMeasurements(app.addChild("Anna").id)
        start {
            compose.waitFor(tab(TimelineFilter.SIZES)).performScrollTo().performClick()
            waitUntilGone(hasText(cm("80")))
            compose.waitFor(all).performScrollTo().performClick()
            compose.waitFor(hasText(cm("80"))).assertIsDisplayed()
        }
    }

    @Test
    fun aTapOnTheMonthJumpsToAnotherYear() {
        addManyMeasurements(app.addChild("Anna").id)
        fun heading(year: Int, month: Int) =
            hasText(monthText(YearMonth.of(year, month), LocalDate.now())) and hasClickAction()
        // The newest one, 80 weeks after the birth.
        val july = heading(2026, 7)
        val december = heading(2025, 12)
        // The child turned one on 10 January 2026.
        val year2026 = hasText(text(R.string.timeline_year_age, "2026", text(R.string.timeline_ages, 0, 1)))
        val year2025 = hasText(text(R.string.timeline_year_age, "2025", text(R.string.timeline_age, 0)))
        // 26 December 2025: the last of that year.
        val newestOf2025 = hasText(cm("50"))
        start {
            compose.waitFor(hasText(cm("80"))).assertIsDisplayed()
            assertNotShown(newestOf2025)

            compose.waitFor(july).performClick()
            compose.waitFor(year2026 and hasClickAction())
            compose.waitFor(year2025 and hasClickAction()).performClick()

            compose.waitFor(newestOf2025).assertIsDisplayed()
            compose.waitFor(december).assertIsDisplayed()
            assertNotShown(july)
        }
    }

    @Test
    fun theTabFollowsTheCurrentChild() {
        val anna = app.addChild("Anna").id
        val ben = app.addChild("Ben").id
        app.addMeasurement(anna, birth.plusMonths(6), height = 68.5)
        app.addMeasurement(ben, birth.plusMonths(6), height = 94.0)
        compose.launchApp().use {
            compose.waitFor(hasText("Anna") and hasClickAction()).performClick()
            compose.waitForWardrobe()
            compose.onNode(button(R.string.nav_timeline)).performClick()
            compose.waitFor(card(cm("68.5")))

            compose.waitFor(hasContentDescription(text(R.string.child_switcher_description, "Anna"))).performClick()
            compose.waitFor(hasText("Ben") and isSelectable()).performClick()

            compose.waitFor(card(cm("94"))).assertIsDisplayed()
            assertNotShown(card(cm("68.5")))
        }
    }
}
