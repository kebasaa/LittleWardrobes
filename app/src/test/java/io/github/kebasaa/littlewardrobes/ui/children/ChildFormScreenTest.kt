package io.github.kebasaa.littlewardrobes.ui.children

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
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
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.ui.growth.addChildWithBirthWeight
import io.github.kebasaa.littlewardrobes.ui.theme.ThemeMode
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The form of a child in the app (CHD-09): a birth, a due date, and changing from one to the other. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // For the screenshots.
@Config(qualifiers = "en-rUS-w411dp-h891dp-notnight-xhdpi")
class ChildFormScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    /** In the next month, whatever today is. */
    private val due: LocalDate = LocalDate.now().plusMonths(1).withDayOfMonth(15)

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun field(@StringRes label: Int): SemanticsMatcher = hasText(text(label)) and hasSetTextAction()

    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodes(matcher).fetchSemanticsNodes().size)
    }

    private fun children(): List<ChildEntity> = runBlocking { app.container.children.children.first() }

    private fun pregnancies(): List<PregnancyProfile> = runBlocking { app.container.pregnancies.ongoing.first() }

    /** Starts the app without a child and opens the form. */
    private fun startNewChild(test: (ActivityScenario<MainActivity>) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitFor(button(R.string.children_add)).performClick()
            compose.waitFor(button(R.string.child_form_save))
            test(scenario)
        }
    }

    /** In the date picker, where a part of the calendar is out of sight with large text. */
    private fun tapInCalendar(matcher: SemanticsMatcher) {
        compose.waitFor(matcher).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun chooseToday() {
        compose.waitFor(button(R.string.child_form_birth_date)).performScrollTo().performClick()
        tapInCalendar(hasText("Today, ", substring = true))
        compose.onNode(button(R.string.child_form_ok)).performClick()
    }

    /** [due], with no date yet or one in this month. */
    private fun chooseDueDate() {
        compose.waitFor(button(R.string.child_form_birth_date)).performScrollTo().performClick()
        tapInCalendar(hasContentDescription("Change to next month"))
        tapInCalendar(hasText(due.format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.US)), substring = true))
        compose.onNode(button(R.string.child_form_ok)).performClick()
        compose.waitFor(button(R.string.child_form_due_date))
    }

    private fun chooseGirl() {
        compose.waitFor(hasText(text(R.string.child_label_girl)) and isSelectable()).performScrollTo().performClick()
    }

    private fun type(@StringRes label: Int, text: String) {
        compose.waitFor(field(label)).performScrollTo().performTextInput(text)
    }

    private fun save() {
        compose.waitFor(button(R.string.child_form_save)).performScrollTo().performClick()
    }

    @Test
    fun aChildBornTodayHasAWeightAndALength() = startNewChild {
        // At the top, without unfolding anything.
        compose.onNode(hasText(text(R.string.child_form_birth_values_later))).performScrollTo().assertIsDisplayed()
        compose.onNode(field(R.string.child_form_name)).performScrollTo().assertIsDisplayed()
        assertNotShown(hasText(text(R.string.child_form_sizes)))

        chooseToday()
        chooseGirl()
        type(R.string.child_form_birth_weight, "3,45")
        compose.waitFor(hasText(text(R.string.child_form_birth_weight_is, "3450")))
        type(R.string.child_form_birth_length, "50,5")
        save()

        compose.waitForWardrobe()
        val child = children().single()
        assertEquals(LocalDate.now(), child.birthDate)
        assertEquals(3450, child.birthWeightG)
        assertEquals(50.5, child.birthLengthCm)
        assertEquals(emptyList<PregnancyProfile>(), pregnancies())
    }

    @Test
    fun aLengthThatCannotBeRightIsNotSaved() = startNewChild {
        chooseToday()
        chooseGirl()
        type(R.string.child_form_birth_length, "505")
        save()

        compose.waitFor(hasText(text(R.string.child_form_birth_length_invalid)))
        assertEquals(emptyList<ChildEntity>(), children())
    }

    @Test
    fun aDateInTheFutureStartsAPregnancy() = startNewChild {
        chooseGirl()
        chooseDueDate()

        compose.waitFor(hasText(text(R.string.child_form_due_date_notice))).performScrollTo().assertIsDisplayed()
        assertNotShown(field(R.string.child_form_birth_weight))
        assertNotShown(field(R.string.child_form_birth_length))
        assertNotShown(hasText(text(R.string.child_form_due_date_check)))
        assertNotShown(hasText(text(R.string.child_form_due_date_not_saved)))
        type(R.string.child_form_name, "Mia")
        save()

        // Its page, as after adding a pregnancy.
        compose.waitFor(hasText(text(R.string.pregnancy_empty_title))).assertIsDisplayed()
        val profile = pregnancies().single()
        assertEquals(due, profile.pregnancy.dueDate)
        assertEquals(listOf<String?>("Mia"), profile.names)
        assertEquals(emptyList<ChildEntity>(), children())
        val babyId = FixedIds.expectedBaby(profile.pregnancy.id, 1)
        val baby = runBlocking { app.container.children.child(babyId).first() }
        assertEquals(Gender.GIRL, baby?.gender)
        assertNull(baby?.birthDate)
    }

    /** Nothing typed is lost if the date was wrong. */
    @Test
    fun theWeightComesBackWithADateOfBirth() = startNewChild {
        chooseGirl()
        type(R.string.child_form_birth_weight, "3450")
        chooseDueDate()
        assertNotShown(field(R.string.child_form_birth_weight))
        compose.waitFor(hasText(text(R.string.child_form_due_date_not_saved)))

        compose.onNode(button(R.string.child_form_due_date)).performScrollTo().performClick()
        tapInCalendar(hasContentDescription("Change to previous month"))
        tapInCalendar(hasText("Today, ", substring = true))
        compose.onNode(button(R.string.child_form_ok)).performClick()

        compose.waitFor(field(R.string.child_form_birth_weight) and hasText("3450"))
        save()
        compose.waitForWardrobe()
        assertEquals(3450, children().single().birthWeightG)
        assertEquals(emptyList<PregnancyProfile>(), pregnancies())
    }

    private fun openProfileOf(name: String) {
        compose.waitForWardrobe()
        compose.waitFor(hasContentDescription(text(R.string.child_switcher_description, name))).performClick()
        compose.waitFor(button(R.string.children_manage)).performClick()
        compose.waitFor(hasText(name) and hasClickAction()).performClick()
    }

    @Test
    fun theWeightAndLengthCanBeAddedLater() {
        app.addChild("Anna")
        ActivityScenario.launch(MainActivity::class.java).use {
            openProfileOf("Anna")
            type(R.string.child_form_birth_weight, "3400")
            type(R.string.child_form_birth_length, "51")
            save()

            // In the list, not in the field of the form: only then it is saved.
            compose.waitFor(hasText("Anna") and hasClickAction() and !hasSetTextAction()).assertIsDisplayed()
            val child = children().single()
            assertEquals(3400, child.birthWeightG)
            assertEquals(51.0, child.birthLengthCm)
        }
    }

    @Test
    fun theFormShowsTheStoredValues() {
        app.addChildWithBirthWeight("Anna", lengthCm = 50.5)
        ActivityScenario.launch(MainActivity::class.java).use {
            openProfileOf("Anna")
            compose.waitFor(field(R.string.child_form_birth_weight) and hasText("3400"))
            compose.waitFor(field(R.string.child_form_birth_length) and hasText("50.5"))
            assertNotShown(hasText(text(R.string.child_form_birth_values_later)))
        }
    }

    private fun viewModel(childId: String?) =
        ChildFormViewModel(childId, SavedStateHandle(), app.container.children, app.container.pregnancies)

    /** Without a screen nothing else runs what a view model posts to the main thread. */
    private fun waitUntil(condition: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!condition()) {
            assertTrue("Nothing happened for 10 seconds", System.nanoTime() < end)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    /** The gender of a baby that is expected may not be known, and a far date is only asked about. */
    @Test
    fun aDueDateAloneIsEnough() {
        val today = LocalDate.of(2026, 12, 18)
        val viewModel = viewModel(childId = null)
        viewModel.edit { it.copy(birthDate = today.plusYears(1)) }
        assertTrue(viewModel.form!!.isTooFarAhead(today))
        viewModel.save(today)

        waitUntil { viewModel.result != null }
        val pregnancy = pregnancies().single().pregnancy
        val key = ProfileKey(ProfileKind.PREGNANCY, pregnancy.id)
        assertEquals(ChildFormViewModel.Result.Created(key), viewModel.result)
        assertEquals(today.plusYears(1), pregnancy.dueDate)
        assertEquals(0, viewModel.failedSaves)
    }

    /** Neither a pregnancy nor a date of birth in the future for a child who has a profile. */
    @Test
    fun anExistingChildIsNeverExpectedAgain() {
        val anna = app.addChild("Anna")
        val viewModel = viewModel(anna.id)
        waitUntil { viewModel.form != null }
        val today = LocalDate.now()
        viewModel.edit { it.copy(birthDate = today.plusDays(1)) }
        viewModel.save(today)

        assertEquals(1, viewModel.failedSaves)
        assertNull(viewModel.result)
        assertEquals(anna.birthDate, children().single().birthDate)
        assertEquals(emptyList<PregnancyProfile>(), pregnancies())
    }

    @Test
    fun screenshotsLight() = capture(ThemeMode.LIGHT, "light")

    @Test
    fun screenshotsDark() = capture(ThemeMode.DARK, "dark")

    @Test
    fun screenshotsWithLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        capture(ThemeMode.LIGHT, "large-text")
    }

    /** In app/build/outputs/screenshots/. The empty form is in ui/theme/ThemeScreenshotTest. */
    private fun capture(mode: ThemeMode, name: String) {
        runBlocking { app.container.appearanceStore.setThemeMode(mode) }
        startNewChild { scenario ->
            chooseToday()
            chooseGirl()
            type(R.string.child_form_birth_weight, "3,45")
            type(R.string.child_form_birth_length, "505")
            save()
            // With the explanation of the weight and the error of the length.
            compose.waitFor(hasText(text(R.string.child_form_birth_length_invalid))).performScrollTo()
            scenario.save("child-form-birth-values-$name")
            chooseDueDate()
            scenario.save("child-form-due-date-$name")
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
