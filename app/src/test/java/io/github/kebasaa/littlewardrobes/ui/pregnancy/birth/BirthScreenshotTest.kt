package io.github.kebasaa.littlewardrobes.ui.pregnancy.birth

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.growth.scrollToAndClick
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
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
import org.robolectric.shadows.ShadowDialog

/**
 * The birth, the reminder of it and linking in both themes and with the largest text, in
 * app/build/outputs/screenshots/ (the CI's "screenshots" artifact), as in ui/pregnancy/PregnancyScreenshotTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w411dp-h891dp-notnight-xhdpi")
class BirthScreenshotTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    @Test
    fun birthLight() = captureBirth(ThemeMode.LIGHT, "light")

    @Test
    fun birthDark() = captureBirth(ThemeMode.DARK, "dark")

    @Test
    fun birthLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        captureBirth(ThemeMode.LIGHT, "large-text")
    }

    @Test
    fun twinsLight() = captureTwins(ThemeMode.LIGHT, "light")

    @Test
    fun twinsDark() = captureTwins(ThemeMode.DARK, "dark")

    @Test
    fun twinsLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        captureTwins(ThemeMode.LIGHT, "large-text")
    }

    @Test
    fun linkLight() = captureLink(ThemeMode.LIGHT, "light")

    @Test
    fun linkDark() = captureLink(ThemeMode.DARK, "dark")

    @Test
    fun linkLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        captureLink(ThemeMode.LIGHT, "large-text")
    }

    /** The reminder, the row on the page, and the form with one that is missing. */
    private fun captureBirth(mode: ThemeMode, name: String) = start(mode, {
        app.addPregnancy(PregnancyDetails(dueDate = LocalDate.now().plusDays(3)))
    }) { scenario ->
        compose.waitFor(hasText(text(R.string.birth_reminder_title, "Baby")))
        scenario.save("birth-reminder-$name")
        compose.onNode(button(R.string.birth_reminder_later)).performClick()

        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(button(R.string.birth_reminder_later)).fetchSemanticsNodes().isEmpty()
        }
        compose.scrollTo(button(R.string.birth_card))
        scenario.save("birth-card-$name")

        compose.scrollToAndClick(button(R.string.birth_card))
        compose.waitFor(hasText(text(R.string.birth_hint)))
        scenario.save("birth-form-$name")

        compose.waitFor(button(R.string.pregnancy_save)).performScrollTo()
        scenario.save("birth-form-end-$name")
        compose.onNode(button(R.string.pregnancy_save)).performClick()
        compose.waitFor(hasText(text(R.string.child_form_birth_date_missing)))
        scenario.save("birth-form-missing-$name")
    }

    private fun captureTwins(mode: ThemeMode, name: String) = start(mode, {
        app.addPregnancy(PregnancyDetails(babyCount = 2, names = listOf(null, "Mia")))
    }) { scenario ->
        compose.scrollToAndClick(button(R.string.birth_card_several))
        compose.waitFor(hasText(text(R.string.birth_hint_several)))
        scenario.save("birth-twins-$name")
        compose.waitFor(hasText("Baby 1") and isToggleable()).performScrollTo().performClick()
        compose.waitFor(hasText(text(R.string.birth_set_aside))).performScrollTo()
        scenario.save("birth-twins-one-$name")
    }

    @Test
    fun undoLight() = captureUndo(ThemeMode.LIGHT, "light")

    @Test
    fun undoDark() = captureUndo(ThemeMode.DARK, "dark")

    @Test
    fun undoLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        captureUndo(ThemeMode.LIGHT, "large-text")
    }

    private fun captureUndo(mode: ThemeMode, name: String) = start(mode, {
        app.recordBirth(app.addPregnancy(), 1 to LocalDate.of(2025, 1, 10))
    }) { scenario ->
        compose.waitForWardrobe()
        compose.waitFor(hasContentDescription(text(R.string.child_switcher_description, "Baby"))).performClick()
        compose.waitFor(button(R.string.children_manage)).performClick()
        compose.waitFor(hasText("Baby") and hasClickAction()).performClick()
        compose.waitFor(button(R.string.birth_undo)).performScrollTo()
        scenario.save("birth-undo-profile-$name")
        compose.onNode(button(R.string.birth_undo)).performClick()
        compose.waitFor(hasText(text(R.string.birth_undo_text)))
        scenario.save("birth-undo-$name")
    }

    /** The pregnancy in the profile of a child, and what it can be. */
    private fun captureLink(mode: ThemeMode, name: String) = start(mode, {
        val id = app.addPregnancy(PregnancyDetails(dueDate = LocalDate.of(2025, 1, 14), names = listOf("Mia")))
        app.recordBirth(id, 1 to LocalDate.of(2025, 1, 10))
        // The same day, so it can be a twin.
        app.addChild("Anna")
    }) { scenario ->
        compose.waitFor(hasText("Anna") and hasClickAction()).performScrollTo().performClick()
        compose.waitForWardrobe()
        compose.waitFor(hasContentDescription(text(R.string.child_switcher_description, "Anna"))).performClick()
        compose.waitFor(button(R.string.children_manage)).performClick()
        compose.waitFor(hasText("Anna") and hasClickAction()).performClick()
        compose.waitFor(button(R.string.birth_link_add)).performScrollTo()
        scenario.save("birth-link-profile-$name")
        compose.onNode(button(R.string.birth_link_add)).performClick()
        compose.waitFor(hasText(text(R.string.birth_link_same, "Mia")) and isSelectable())
        scenario.save("birth-link-$name")
    }

    private fun start(mode: ThemeMode, prepare: () -> Unit, test: (ActivityScenario<MainActivity>) -> Unit) {
        runBlocking { app.container.appearanceStore.setThemeMode(mode) }
        prepare()
        compose.launchApp().use(test)
    }

    private fun ActivityScenario<MainActivity>.save(name: String) {
        compose.waitForIdle()
        onActivity { activity ->
            val view = activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            view.draw(canvas)
            // A dialog is a window of its own, in the middle of the screen.
            val dialog = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView
            if (dialog != null) {
                canvas.translate((view.width - dialog.width) / 2f, (view.height - dialog.height) / 2f)
                dialog.draw(canvas)
            }
            val dir = File("build/outputs/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
