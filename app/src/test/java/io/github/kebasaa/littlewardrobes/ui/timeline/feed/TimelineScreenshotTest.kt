package io.github.kebasaa.littlewardrobes.ui.timeline.feed

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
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
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.growth.addMeasurement
import io.github.kebasaa.littlewardrobes.ui.growth.addPhoto
import io.github.kebasaa.littlewardrobes.ui.growth.addSize
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.milestones.addMilestone
import io.github.kebasaa.littlewardrobes.ui.theme.ThemeMode
import io.github.kebasaa.littlewardrobes.ui.timeline.addTimelineEvent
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
 * The Timeline tab in both themes and with the largest text, in app/build/outputs/screenshots/ (the
 * CI's "screenshots" artifact), as in ui/milestones/MilestonesScreenshotTest. The files of the photos
 * are not on this phone, so a symbol stands in their place.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w411dp-h891dp-notnight-xhdpi")
class TimelineScreenshotTest {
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

    @Test
    fun withoutAnything() {
        runBlocking { app.container.appearanceStore.setThemeMode(ThemeMode.LIGHT) }
        app.addChild("Anna")
        start { scenario ->
            compose.waitFor(hasText(app.getString(R.string.timeline_empty_title)))
            scenario.save("timeline-empty-light")
        }
    }

    private fun start(test: (ActivityScenario<MainActivity>) -> Unit) {
        compose.launchApp().use { scenario ->
            compose.waitForWardrobe()
            compose.onNode(hasText(app.getString(R.string.nav_timeline)) and hasClickAction()).performClick()
            test(scenario)
        }
    }

    private fun capture(mode: ThemeMode, name: String) {
        runBlocking { app.container.appearanceStore.setThemeMode(mode) }
        val child = app.addChild("Anna").id
        app.addTimelineEvent(
            child,
            LocalDate.of(2026, 3, 2),
            TimelineEventType.OTHER,
            title = "First day at nursery",
            description = "She waved, and went straight to the building blocks.",
        )
        app.addMilestone(child, "gross.walk_alone", Achieved.OnDate(LocalDate.of(2026, 2, 14)))
        app.addMeasurement(
            child,
            LocalDate.of(2026, 1, 10),
            height = 74.5,
            weight = 9.4,
            head = 45.5,
            note = "First birthday",
            photos = listOf(app.addPhoto("aa")),
        )
        app.addSize(child, LocalDate.of(2025, 12, 1), "eu74")
        app.addMilestone(child, "gross.sit_alone", Achieved.AtAge(6, 8), media = listOf(app.addPhoto("bb")))
        app.addTimelineEvent(
            child,
            LocalDate.of(2025, 4, 20),
            TimelineEventType.CHILD_PHOTO,
            description = "Three months old",
            media = listOf(app.addPhoto("cc")),
        )
        app.addMilestone(child, "social.first_smile", Achieved.OnDate(LocalDate.of(2025, 2, 24)))

        start { scenario ->
            compose.waitFor(hasText("First day at nursery"))
            scenario.save("timeline-$name")

            compose.scrollTo(hasText("First smile"))
            scenario.save("timeline-photo-$name")

            val milestones = hasText(app.getString(R.string.timeline_filter_milestones)) and
                SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)
            compose.onNode(milestones).performScrollTo().performClick()
            compose.waitFor(milestones and isSelected())
            scenario.save("timeline-filtered-$name")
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
