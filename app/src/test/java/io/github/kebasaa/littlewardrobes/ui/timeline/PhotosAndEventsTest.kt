package io.github.kebasaa.littlewardrobes.ui.timeline

import android.app.Activity
import android.app.Instrumentation
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
import io.github.kebasaa.littlewardrobes.data.repo.PhotoInterval
import io.github.kebasaa.littlewardrobes.data.repo.PhotoReminderState
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.data.repo.TimelineEventDetails
import io.github.kebasaa.littlewardrobes.data.repo.details
import io.github.kebasaa.littlewardrobes.notifications.PhotoReminderNotification
import io.github.kebasaa.littlewardrobes.ui.children.HomeViewModel
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.growth.addMeasurement
import io.github.kebasaa.littlewardrobes.ui.growth.addPhoto
import io.github.kebasaa.littlewardrobes.ui.growth.ageAt
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Child photos, their series and reminder, and other events, in the app. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // Real pictures.
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class PhotosAndEventsTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    /** As in `addChild`. */
    private val birth = LocalDate.of(2025, 1, 10)

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun symbol(@StringRes id: Int): SemanticsMatcher = hasContentDescription(text(id)) and hasClickAction()

    private fun field(@StringRes label: Int): SemanticsMatcher = hasText(text(label)) and hasSetTextAction()

    private fun position(index: Int, count: Int) = hasText(text(R.string.media_picture_position, index, count))

    private fun dateAndAge(date: LocalDate) =
        hasText(text(R.string.growth_date_age, formatDate(date), checkNotNull(ageAt(app.resources, birth, date))))

    private fun waitUntilGone(matcher: SemanticsMatcher) {
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun startTimeline(test: (ActivityScenario<MainActivity>) -> Unit) {
        compose.launchApp().use { scenario ->
            compose.waitForWardrobe()
            compose.onNode(button(R.string.nav_timeline)).performClick()
            test(scenario)
        }
    }

    /** With the "+" in the bottom bar. */
    private fun add(@StringRes what: Int) {
        compose.waitFor(hasContentDescription(text(R.string.add_description, "Anna"))).performClick()
        compose.waitFor(button(what)).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun save() {
        compose.waitFor(button(R.string.growth_save)).performScrollTo().performClick()
    }

    /** Saves and waits until the form is gone: its fields have the same texts as the next screen. */
    private fun saveAndClose() {
        save()
        waitUntilGone(button(R.string.growth_save))
    }

    private fun events(childId: String): List<TimelineEventEntity> =
        runBlocking { app.container.database.timelineEventDao().observeByChild(childId).first() }

    private fun addChildPhoto(childId: String, date: LocalDate, sha256: String, caption: String? = null) =
        app.addTimelineEvent(
            childId,
            date,
            TimelineEventType.CHILD_PHOTO,
            description = caption,
            media = listOf(app.addPhoto(sha256)),
        )

    /** Opens the photo picker and chooses a photo without a date. */
    private fun ActivityScenario<MainActivity>.choosePhoto() {
        compose.waitFor(button(R.string.media_add_picture)).performScrollTo().performClick()
        compose.waitFor(button(R.string.media_choose)).performClick()
        compose.waitForIdle()
        val uri = Uri.parse("content://photos/1")
        val photo = ByteArrayOutputStream()
        Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, photo)
        shadowOf(app.contentResolver).registerInputStream(uri, ByteArrayInputStream(photo.toByteArray()))
        onActivity { activity ->
            val request = shadowOf(activity).nextStartedActivityForResult
            shadowOf(activity).receiveResult(request.intent, Activity.RESULT_OK, Intent().setData(uri))
        }
    }

    /** TL-05, with a measurement of the same day. */
    @Test
    fun aPhotoIsAdded() {
        val anna = app.addChild("Anna").id
        val today = LocalDate.now()
        val measurement = app.addMeasurement(anna, today, height = 90.0)
        startTimeline { scenario ->
            add(R.string.add_photo)
            save()
            compose.waitFor(hasText(text(R.string.photos_missing))).assertIsDisplayed()

            scenario.choosePhoto()
            compose.waitFor(hasContentDescription(text(R.string.media_picture_position, 1, 1)))
            compose.waitFor(field(R.string.photos_caption)).performScrollTo().performTextInput("With a hat")
            compose.waitFor(hasText(text(R.string.photos_measurement)) and isToggleable())
                .performScrollTo()
                .assertIsOff()
                .performClick()

            scenario.recreate()
            compose.waitFor(hasText(text(R.string.photos_measurement)) and isToggleable()).assertIsOn()
            compose.waitFor(hasContentDescription(text(R.string.media_picture_position, 1, 1)))
            saveAndClose()

            compose.waitFor(hasText("With a hat") and hasClickAction()).assertIsDisplayed()
            val added = events(anna).single()
            assertEquals(TimelineEventType.CHILD_PHOTO, added.type)
            assertEquals(
                TimelineEventDetails(today, description = "With a hat", measurementId = measurement.id),
                added.details,
            )
        }
    }

    /** TL-04. */
    @Test
    fun anEventNeedsATitle() {
        val anna = app.addChild("Anna").id
        startTimeline {
            add(R.string.add_other)
            save()
            compose.waitFor(hasText(text(R.string.events_title_missing))).assertIsDisplayed()
            compose.waitFor(field(R.string.events_title)).performTextInput("First holiday")
            compose.waitFor(field(R.string.events_description)).performScrollTo().performTextInput("By train")
            saveAndClose()

            compose.waitFor(hasText("First holiday") and hasClickAction()).assertIsDisplayed()
            assertEquals(
                TimelineEventDetails(LocalDate.now(), "First holiday", "By train"),
                events(anna).single().details,
            )
        }
    }

    @Test
    fun anEventIsRemovedAndBroughtBack() {
        val anna = app.addChild("Anna").id
        app.addTimelineEvent(anna, birth.plusMonths(8), TimelineEventType.OTHER, title = "First day at nursery")
        val card = hasText("First day at nursery") and hasClickAction()
        startTimeline {
            compose.waitFor(card).performClick()
            compose.waitFor(button(R.string.events_remove)).performScrollTo().performClick()
            compose.waitFor(hasText(text(R.string.timeline_removed))).assertIsDisplayed()
            waitUntilGone(card)
            compose.waitFor(button(R.string.growth_undo)).performClick()
            compose.waitFor(card).assertIsDisplayed()
        }
    }

    /** TL-06 and "Done when" of WP-5.2: starts at the photo that was tapped. */
    @Test
    fun theSeriesIsFlippedThroughInOrder() {
        val anna = app.addChild("Anna").id
        (1..60L).forEach { week -> addChildPhoto(anna, birth.plusWeeks(week), "photo$week", "Week $week") }
        startTimeline { scenario ->
            compose.waitFor(hasText("Week 60") and hasClickAction()).performClick()
            compose.waitFor(position(60, 60)).assertIsDisplayed()
            compose.waitFor(dateAndAge(birth.plusWeeks(60)) and hasText("Week 60")).assertIsDisplayed()
            compose.waitFor(symbol(R.string.photos_next)).assertIsNotEnabled()

            compose.waitFor(symbol(R.string.photos_previous)).performClick()
            compose.waitFor(position(59, 60)).assertIsDisplayed()
            compose.waitFor(dateAndAge(birth.plusWeeks(59)) and hasText("Week 59")).assertIsDisplayed()

            scenario.recreate()
            compose.waitFor(position(59, 60)).assertIsDisplayed()

            compose.waitFor(symbol(R.string.photos_next)).performClick()
            compose.waitFor(position(60, 60)).assertIsDisplayed()
        }
    }

    @Test
    fun aPhotoOfTheSeriesIsChangedRemovedAndBroughtBack() {
        val anna = app.addChild("Anna").id
        val photo = addChildPhoto(anna, birth.plusMonths(3), "a")
        val card = hasContentDescription(text(R.string.timeline_kind_photo), substring = true) and hasClickAction()
        startTimeline {
            compose.waitFor(card).performClick()
            compose.waitFor(symbol(R.string.photos_form_edit)).performClick()
            compose.waitFor(field(R.string.photos_caption)).performScrollTo().performTextInput("Two teeth")
            saveAndClose()
            compose.waitFor(position(1, 1)).assertIsDisplayed()
            compose.waitFor(hasText("Two teeth")).assertIsDisplayed()
            assertEquals(photo.details.copy(description = "Two teeth"), events(anna).single().details)

            compose.waitFor(symbol(R.string.photos_form_edit)).performClick()
            compose.waitFor(button(R.string.photos_remove)).performScrollTo().performClick()
            compose.waitFor(hasText(text(R.string.photos_none))).assertIsDisplayed()
            compose.waitFor(button(R.string.growth_undo)).performClick()
            compose.waitFor(position(1, 1)).assertIsDisplayed()
        }
    }

    /** TL-07. Robolectric lets every app notify. */
    @Test
    fun theReminderIsTurnedOnForOneChild() {
        val anna = app.addChild("Anna").id
        val ben = app.addChild("Ben").id
        fun reminder(childId: String): PhotoReminderState =
            runBlocking { app.container.photoReminders.reminder(childId, LocalDate.now()).first() }
        ActivityScenario.launch<MainActivity>(PhotoReminderNotification.intent(app, anna)).use {
            compose.waitFor(button(R.string.photos_reminder_open)).performScrollTo().performClick()
            val switch = hasText(text(R.string.photos_reminder_switch)) and isToggleable()
            compose.waitFor(switch).assertIsOff().performClick()
            compose.waitFor(hasText(text(R.string.photos_reminder_week)) and isSelectable()).performClick()
            val next = text(R.string.photos_reminder_next, formatDate(LocalDate.now().plusDays(7)))
            compose.waitFor(hasText(next)).assertIsDisplayed()
            compose.waitFor(switch).assertIsOn()
            assertEquals(PhotoInterval.WEEK, reminder(anna).interval)
            assertNull(reminder(ben).nextDue)

            compose.waitFor(switch).performClick()
            waitUntilGone(hasText(next))
            assertNull(reminder(anna).nextDue)
        }
    }

    /** It says which child it is about, since another one can be the current one. */
    @Test
    fun theNotificationOpensThePhotoForm() {
        app.addChild("Anna")
        val ben = app.addChild("Ben").id
        ActivityScenario.launch<MainActivity>(PhotoReminderNotification.intent(app, ben)).use {
            compose.waitFor(hasText(text(R.string.photos_form_new))).assertIsDisplayed()
            compose.waitFor(hasText("Ben")).assertIsDisplayed()
        }
    }

    @Test
    fun theNotificationOpensThePhotoFormInTheOpenApp() {
        val anna = app.addChild("Anna").id
        compose.launchApp().use { scenario ->
            compose.waitForWardrobe()
            scenario.onActivity { activity ->
                Instrumentation().callActivityOnNewIntent(activity, PhotoReminderNotification.intent(app, anna))
            }
            compose.waitFor(hasText(text(R.string.photos_form_new))).assertIsDisplayed()
            // Not again after turning the phone.
            compose.waitFor(hasContentDescription(text(R.string.navigate_back))).performClick()
            compose.waitForWardrobe()
            scenario.recreate()
            compose.waitForWardrobe().assertIsDisplayed()
        }
    }

    /** The notification can be older than that: then the app opens as always. */
    @Test
    fun theNotificationOfAnArchivedOrUnknownChildOnlyOpensTheApp() {
        app.addChild("Anna")
        val ben = app.addChild("Ben").id
        runBlocking { app.container.children.archive(ben) }
        listOf(ben, "unknown").forEach { childId ->
            ActivityScenario.launch<MainActivity>(PhotoReminderNotification.intent(app, childId)).use {
                compose.waitFor(hasText("Anna") and hasClickAction()).assertIsDisplayed()
                compose.onNode(hasText(text(R.string.photos_form_new))).assertDoesNotExist()
            }
        }
    }

    @Test
    fun theNotificationOpensThePhotoFormOnTopOfAPregnancy() {
        val pregnancy = app.addPregnancy()
        compose.launchApp().use { scenario ->
            compose.scrollTo(button(R.string.pregnancy_entry_add))
            runBlocking { app.container.profiles.select(ProfileKey(ProfileKind.PREGNANCY, pregnancy)) }
            val anna = app.addChild("Anna").id
            // Until the screens know her: a reminder is only ever of a child they list. They read the database by
            // themselves, so it is not enough that the repository has her.
            var home: HomeViewModel? = null
            scenario.onActivity { home = ViewModelProvider(it, HomeViewModel.Factory)[HomeViewModel::class.java] }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.waitForIdle()
                home?.state?.value?.profiles?.size == 2
            }
            compose.waitForIdle()
            scenario.onActivity { activity ->
                Instrumentation().callActivityOnNewIntent(activity, PhotoReminderNotification.intent(app, anna))
            }
            compose.waitFor(hasText(text(R.string.photos_form_new))).assertIsDisplayed()
            compose.waitFor(hasContentDescription(text(R.string.navigate_back))).performClick()
            compose.scrollTo(button(R.string.pregnancy_entry_add)).assertIsDisplayed()
        }
    }

    /** It can be read on a locked phone. */
    @Test
    fun theNotificationDoesNotNameTheChild() {
        val anna = app.addChild("Anna").id
        val ben = app.addChild("Ben").id
        val notifications = shadowOf(app.getSystemService(NotificationManager::class.java))
        listOf(anna, ben).forEach { PhotoReminderNotification.show(app, it) }
        assertEquals(2, notifications.size())

        val shown = notifications.allNotifications.map { shadowOf(it) }
        shown.forEach {
            assertEquals(text(R.string.photos_notification_title), it.contentTitle.toString())
            assertEquals(text(R.string.photos_notification_text), it.contentText.toString())
        }
        val childIds = notifications.allNotifications
            .map { PhotoReminderNotification.childIdOf(shadowOf(it.contentIntent).savedIntent) }
        assertEquals(setOf(anna, ben), childIds.toSet())

        PhotoReminderNotification.cancel(app, anna)
        assertEquals(1, notifications.size())
        assertNull(PhotoReminderNotification.childIdOf(Intent(Intent.ACTION_MAIN)))
    }
}
