package io.github.kebasaa.littlewardrobes.ui.common

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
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
import io.github.kebasaa.littlewardrobes.data.db.DeviceEntity
import io.github.kebasaa.littlewardrobes.data.db.DeviceRole
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.growth.addPhoto
import io.github.kebasaa.littlewardrobes.ui.growth.scrollToAndClick
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.inventory.closeSheet
import io.github.kebasaa.littlewardrobes.ui.inventory.recordSize
import io.github.kebasaa.littlewardrobes.ui.milestones.addMilestone
import io.github.kebasaa.littlewardrobes.ui.timeline.addTimelineEvent
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A phone with viewing only (SYNC-15): the wardrobe shows what the family has, but offers nothing to change it.
 * The same screen on a phone with full access offers it all.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class ViewingOnlyTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private val sleepsuit = "Sleepsuit (footed)"

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    /** The "+" in the bottom bar. */
    private val add: SemanticsMatcher get() = hasContentDescription(text(R.string.add_description, "Anna"))

    private val haveMore: SemanticsMatcher
        get() = hasContentDescription(text(R.string.inventory_have_more, sleepsuit, 4))

    private val seasonMenu: SemanticsMatcher
        get() = hasContentDescription(
            text(R.string.inventory_season_actions, text(R.string.inventory_season_year_round)),
        )

    /** A child wearing size 68, with 4 of 6 sleepsuits in it. */
    private fun addAnna() {
        val anna = app.addChild("Anna")
        app.recordSize(anna.id, "eu68")
        app.addClothes(anna.id, "clothing.sleepsuit_footed", have = 4, want = 6)
    }

    /** This phone's own row in the household, as a phone with full access writes it when it invites a viewer. */
    private fun makeViewer() = runBlocking {
        val id = app.container.localDevice.id()
        app.container.writer.add(
            app.container.tables.devices,
            DeviceEntity(id, "Phone", certificateFingerprint = id, pairedAt = Instant.now(), role = DeviceRole.VIEWER),
        )
    }

    /**
     * Waits until [matcher] is gone. The screens start as on a phone with full access, until the role has been
     * read from the database.
     */
    private fun waitUntilGone(matcher: SemanticsMatcher) {
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
        assertEquals(0, compose.onAllNodes(matcher).fetchSemanticsNodes().size)
    }

    @Test
    fun aFullPhoneCanChangeTheWardrobe() {
        addAnna()
        compose.launchApp().use {
            compose.waitFor(hasText("4 of 6"))
            compose.waitFor(add)
            compose.waitFor(haveMore)
            compose.waitFor(seasonMenu)
        }
    }

    private fun tab(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and isSelectable()

    @Test
    fun aViewerOpensMilestonesAndEventsToReadThem() {
        val anna = app.addChild("Anna").id
        app.addMilestone(anna, "social.first_smile", Achieved.AtAge(1, 2), notes = "At grandma")
        app.addTimelineEvent(
            anna,
            LocalDate.now().minusDays(3),
            TimelineEventType.OTHER,
            title = "First day at nursery",
            description = "She waved at the door",
            media = listOf(app.addPhoto("aa")),
        )
        makeViewer()
        compose.launchApp().use {
            compose.waitFor(hasContentDescription(text(R.string.more_options)))
            compose.waitFor(tab(R.string.nav_milestones)).performClick()
            waitUntilGone(add)
            compose.waitFor(tab(R.string.milestones_tab_social)).performScrollTo().performClick()
            // Its page, with the note that the list does not show; not its form.
            compose.scrollToAndClick(hasText("Between 1 and 2 months") and hasClickAction())
            compose.waitFor(hasText("At grandma") and hasClickAction().not())
            compose.waitFor(hasContentDescription(text(R.string.navigate_back))).performClick()

            compose.waitFor(tab(R.string.nav_timeline)).performClick()
            compose.waitFor(hasText("First day at nursery") and hasClickAction()).performClick()
            compose.waitFor(hasText("She waved at the door") and hasClickAction().not())
            compose.waitFor(hasContentDescription(text(R.string.navigate_back)))
        }
    }

    @Test
    fun aViewerSeesTheWardrobeButCannotChangeIt() {
        addAnna()
        makeViewer()
        compose.launchApp().use {
            compose.waitFor(hasText("4 of 6"))
            waitUntilGone(add)
            waitUntilGone(haveMore)
            waitUntilGone(seasonMenu)
            // An item still opens, without anything to change it.
            compose.waitFor(hasText("4 of 6")).performClick()
            compose.waitFor(hasText(text(R.string.inventory_want)))
            listOf(
                haveMore,
                hasContentDescription(text(R.string.inventory_want_more, sleepsuit, 6)),
                hasText(text(R.string.customise_note_add)),
                hasText(text(R.string.customise_remove)),
            ).forEach { assertEquals(0, compose.onAllNodes(it).fetchSemanticsNodes().size) }
            compose.closeSheet()
            // Still there: the values, and the way to Backup & export, Settings and the household.
            compose.waitFor(hasText("4 of 6"))
            compose.waitFor(hasContentDescription(text(R.string.more_options)))
        }
    }
}
