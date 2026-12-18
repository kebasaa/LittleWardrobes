package io.github.kebasaa.littlewardrobes.ui.timeline

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.annotation.StringRes
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.growth.addMeasurement
import io.github.kebasaa.littlewardrobes.ui.growth.addPhoto
import io.github.kebasaa.littlewardrobes.ui.growth.scrollToAndClick
import io.github.kebasaa.littlewardrobes.ui.theme.ThemeMode
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Child photos, their series and reminder, and other events in both themes and with the largest text, in
 * app/build/outputs/screenshots/ (the CI's "screenshots" artifact), as in
 * ui/milestones/MilestonesScreenshotTest. The files of the photos are not on this phone, so the series
 * says so in their place.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w411dp-h891dp-notnight-xhdpi")
class PhotosAndEventsScreenshotTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    @Test
    fun light() = capture(ThemeMode.LIGHT, "light")

    @Test
    fun dark() = capture(ThemeMode.DARK, "dark")

    @Test
    fun largeText() {
        RuntimeEnvironment.setFontScale(2f)
        capture(ThemeMode.LIGHT, "large-text")
    }

    private fun start(test: (ActivityScenario<MainActivity>) -> Unit) {
        compose.launchApp().use { scenario ->
            compose.waitForWardrobe()
            compose.onNode(hasText(app.getString(R.string.nav_timeline)) and hasClickAction()).performClick()
            test(scenario)
        }
    }

    private fun text(@StringRes id: Int): String = app.getString(id)

    private fun button(@StringRes id: Int) = hasText(text(id)) and hasClickAction()

    private fun symbol(@StringRes id: Int) = hasContentDescription(text(id)) and hasClickAction()

    private fun capture(mode: ThemeMode, name: String) {
        runBlocking { app.container.appearanceStore.setThemeMode(mode) }
        val child = app.addChild("Anna").id
        val day = LocalDate.of(2026, 1, 10)
        val measurement = app.addMeasurement(child, day, height = 74.5, weight = 9.4).id
        val photo = app.addTimelineEvent(
            child,
            day,
            TimelineEventType.CHILD_PHOTO,
            description = "First birthday, with the hat from Grandma",
            media = listOf(app.addPhoto("bb")),
        )
        runBlocking {
            app.container.writer.update(app.container.tables.timelineEvents, photo.id) {
                it.copy(measurementId = measurement)
            }
        }
        app.addTimelineEvent(
            child,
            LocalDate.of(2025, 12, 10),
            TimelineEventType.CHILD_PHOTO,
            media = listOf(app.addPhoto("aa")),
        )

        start { scenario ->
            compose.waitFor(button(R.string.timeline_add)).performClick()
            compose.waitFor(button(R.string.timeline_add_event))
            compose.waitForIdle()
            compose.onNode(button(R.string.timeline_add_event)).performClick()
            compose.waitFor(hasText(text(R.string.events_title)) and hasSetTextAction())
                .performTextInput("First day at nursery")
            scenario.save("event-form-$name")
            compose.onNode(symbol(R.string.navigate_back)).performClick()

            compose.scrollToAndClick(hasText("First birthday", substring = true) and hasClickAction())
            compose.waitFor(hasText(text(R.string.media_not_here)))
            scenario.save("photo-series-$name")

            compose.onNode(symbol(R.string.photos_form_edit)).performClick()
            compose.waitFor(button(R.string.photos_remove))
            scenario.save("photo-form-$name")
            compose.onNode(symbol(R.string.navigate_back)).performClick()

            compose.waitFor(symbol(R.string.photos_reminder_open)).performClick()
            compose.waitFor(hasText(text(R.string.photos_reminder_switch)) and isToggleable()).performClick()
            compose.waitFor(hasText(text(R.string.photos_reminder_month))).performScrollTo()
            scenario.save("photo-reminder-$name")
        }
    }

    private fun ActivityScenario<MainActivity>.save(name: String) {
        compose.waitForIdle()
        onActivity { activity ->
            val view = activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val dir = File("build/outputs/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
