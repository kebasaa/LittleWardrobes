package io.github.kebasaa.littlewardrobes.ui.common.media

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
import io.github.kebasaa.littlewardrobes.data.repo.NewMedia
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntryDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.Profile
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.growth.addMeasurement
import io.github.kebasaa.littlewardrobes.ui.growth.addPhoto
import io.github.kebasaa.littlewardrobes.ui.growth.scrollToAndClick
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancyEntry
import io.github.kebasaa.littlewardrobes.ui.timeline.addTimelineEvent
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Set image as profile picture" in the menu of an opened photo (CHD-08, PREG-14), in the app. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class ProfilePictureMenuTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private val day = LocalDate.of(2026, 3, 2)

    private val menu = hasContentDescription(text(R.string.media_picture_options)) and hasClickAction()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    /**
     * The only one of its entry. It has exactly this description: where the page of a pregnancy shows all
     * pictures together, they have a date in it.
     */
    private fun thumbnail(@StringRes position: Int): SemanticsMatcher =
        hasContentDescription(text(position, 1, 1)) and hasClickAction()

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    /** The only profile, as the list, the switcher and the pages show it. */
    private fun profile(): Profile = runBlocking { app.container.profiles.state.first() }.profiles.single()

    private fun addScan(pregnancyId: String, media: NewMedia) {
        app.addPregnancyEntry(
            pregnancyId,
            PregnancyEntryDetails(day, PregnancyEntryKind.ULTRASOUND),
            listOf(media),
        )
    }

    private fun chooseInMenu() {
        compose.waitFor(menu).performClick()
        compose.waitFor(button(R.string.media_profile_picture)).performClick()
    }

    private fun waitForConfirmation() {
        compose.waitFor(hasText(text(R.string.media_profile_picture_set)))
    }

    @Test
    fun aRegularPhotoBecomesThePicture() {
        val anna = app.addChild("Anna").id
        val photo = app.addPhoto("aa")
        app.addTimelineEvent(
            anna,
            day,
            TimelineEventType.CHILD_PHOTO,
            description = "With a hat",
            media = listOf(photo),
        )
        compose.launchApp().use {
            compose.waitFor(button(R.string.nav_timeline)).performClick()
            compose.scrollToAndClick(hasText("With a hat", substring = true) and hasClickAction())
            assertNull(profile().picture)

            chooseInMenu()
            waitForConfirmation()
            assertEquals(photo, profile().picture?.id)
        }
    }

    /** In the viewer that all other photos open in. */
    @Test
    fun aPhotoOfAMeasurementBecomesThePicture() {
        val anna = app.addChild("Anna").id
        val photo = app.addPhoto("aa")
        app.addMeasurement(anna, day, head = 46.5, photos = listOf(photo))
        compose.launchApp().use {
            compose.waitFor(button(R.string.nav_growth)).performClick()
            compose.waitFor(hasText(text(R.string.growth_tab_head)) and isSelectable()).performClick()
            // The chart shows it for the selected value, the list below for the measurement.
            val photos = compose.onAllNodes(thumbnail(R.string.media_picture_position))
            compose.waitUntil(timeoutMillis = 10_000) { photos.fetchSemanticsNodes().isNotEmpty() }
            photos.onFirst().performSemanticsAction(SemanticsActions.OnClick)

            chooseInMenu()
            waitForConfirmation()
            assertEquals(photo, profile().picture?.id)
        }
    }

    @Test
    fun aScanBecomesThePictureOfTheOnlyBaby() {
        val scan = app.addPhoto("aa")
        addScan(app.addPregnancy(), NewMedia(scan, MediaRole.PICTURE))
        compose.launchApp().use {
            compose.scrollToAndClick(thumbnail(R.string.media_picture_position))
            chooseInMenu()
            waitForConfirmation()
            assertEquals(scan, profile().picture?.id)
        }
    }

    @Test
    fun withTwoBabiesTheAppAsksWhosePictureItIs() {
        val scan = app.addPhoto("aa")
        val id = app.addPregnancy(PregnancyDetails(babyCount = 2, names = listOf(null, "Mia")))
        addScan(id, NewMedia(scan, MediaRole.PICTURE))
        val question = hasText(text(R.string.media_profile_picture_whose))
        compose.launchApp().use {
            compose.scrollToAndClick(thumbnail(R.string.media_picture_position))
            chooseInMenu()
            compose.waitFor(question)
            compose.waitFor(hasText("Baby 1") and hasClickAction())
            compose.onNode(button(R.string.child_form_cancel)).performClick()
            assertNotShown(question)
            assertNull(profile().picture)

            chooseInMenu()
            compose.waitFor(hasText("Mia") and hasClickAction()).performClick()
            waitForConfirmation()
            val babies = (profile() as PregnancyProfile).babies
            assertEquals(listOf(null, scan), babies.map { it.photo?.id })
        }
    }

    @Test
    fun videosAndReportsDoNotOfferIt() {
        val video = runBlocking {
            app.container.writer.add(
                app.container.tables.mediaAssets,
                MediaAssetEntity(FixedIds.mediaAsset("bb"), sha256 = "bb", mimeType = "video/mp4", byteSize = 1),
            ).id
        }
        val id = app.addPregnancy()
        addScan(id, NewMedia(app.addPhoto("aa"), MediaRole.PICTURE))
        addScan(id, NewMedia(video, MediaRole.PICTURE))
        addScan(id, NewMedia(app.addPhoto("cc"), MediaRole.REPORT))
        compose.launchApp().use {
            listOf(R.string.media_video_position, R.string.media_report_position).forEach { kind ->
                compose.scrollToAndClick(thumbnail(kind))
                compose.waitFor(hasText(text(kind, 1, 1)))
                assertNotShown(menu)
                compose.onNode(hasContentDescription(text(R.string.media_close))).performClick()
                assertNotShown(hasText(text(kind, 1, 1)))
            }
            compose.scrollToAndClick(thumbnail(R.string.media_picture_position))
            compose.waitFor(menu)
        }
    }
}
