package io.github.kebasaa.littlewardrobes.ui.backup

import android.app.Activity
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsSelected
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
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportManifest
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportPaths
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportScope
import io.github.kebasaa.littlewardrobes.data.backup.export.FakeDocuments
import io.github.kebasaa.littlewardrobes.data.backup.export.unzip
import io.github.kebasaa.littlewardrobes.data.repo.BabyBirth
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.growth.addPhoto
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Backup & export, from the menu to the file. */
@RunWith(RobolectricTestRunner::class)
class BackupScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun scope(title: String): SemanticsMatcher = hasText(title) and isSelectable()

    private val pregnancySwitch = hasText(text(R.string.backup_with_pregnancy)) and isToggleable()

    /** Opens the screen from the list of profiles. */
    private fun start(test: (ActivityScenario<MainActivity>) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitFor(hasContentDescription(text(R.string.more_options))).performClick()
            compose.waitFor(button(R.string.menu_backup)).performClick()
            compose.waitFor(hasText(text(R.string.backup_not_encrypted_title)))
            test(scenario)
        }
    }

    /** Taps the button and answers the file picker. Returns the name that was suggested. */
    private fun ActivityScenario<MainActivity>.choosePlace(isChosen: Boolean = true): String? {
        compose.waitFor(button(R.string.backup_export_button)).performScrollTo().performClick()
        compose.waitForIdle()
        var suggested: String? = null
        onActivity { activity ->
            val request = shadowOf(activity).nextStartedActivityForResult
            assertEquals(Intent.ACTION_CREATE_DOCUMENT, request.intent.action)
            assertEquals("application/zip", request.intent.type)
            suggested = request.intent.getStringExtra(Intent.EXTRA_TITLE)
            if (isChosen) {
                val answer = Intent().setData(FakeDocuments.Address)
                shadowOf(activity).receiveResult(request.intent, Activity.RESULT_OK, answer)
            } else {
                shadowOf(activity).receiveResult(request.intent, Activity.RESULT_CANCELED, null)
            }
        }
        return suggested
    }

    private fun manifestOf(documents: FakeDocuments): ExportManifest =
        ExportManifest.parse(unzip(documents.file.readBytes()).getValue(ExportPaths.MANIFEST).decodeToString())

    /** Nothing need be chosen for a backup, and the user learns that a photo is missing in it. */
    @Test
    fun theHouseholdIsExportedUnlessSomethingElseIsChosen() {
        val documents = FakeDocuments.install(withOutput = true)
        app.addChild("Anna")
        app.addPhoto("a".repeat(64))
        start { scenario ->
            compose.waitFor(hasText(text(R.string.backup_not_encrypted)))
            compose.waitFor(scope(text(R.string.backup_scope_household))).assertIsSelected()

            val name = scenario.choosePlace()

            assertEquals("littlewardrobes-export-household-${LocalDate.now()}.zip", name)
            compose.waitFor(hasText(text(R.string.backup_done_title)))
            compose.waitFor(hasText(text(R.string.backup_done_name, "Chosen name.zip")))
            compose.waitFor(hasText(app.resources.getQuantityString(R.plurals.backup_missing_media, 1, 1)))
            val manifest = manifestOf(documents)
            assertEquals(ExportScope.Household, manifest.scope)
            assertEquals(1, manifest.missingMedia.size)

            compose.waitFor(button(R.string.backup_result_close)).performScrollTo().performClick()
            compose.waitForIdle()
            val results = compose.onAllNodes(hasText(text(R.string.backup_done_title))).fetchSemanticsNodes()
            assertEquals(0, results.size)
        }
    }

    /** The mother's data is only taken along if the user says so. */
    @Test
    fun oneChildIsExportedWithItsPregnancyIfTheUserWants() {
        val documents = FakeDocuments.install(withOutput = true)
        app.addChild("Ben")
        val pregnancy = app.addPregnancy()
        val anna = runBlocking {
            val births = mapOf(1 to BabyBirth(LocalDate.now().minusDays(10), "Anna"))
            app.container.pregnancies.recordBirth(pregnancy, births).single().id
        }
        start { scenario ->
            // Ben has no pregnancy to include.
            compose.waitFor(scope("Ben")).performScrollTo().performClick()
            compose.waitForIdle()
            assertEquals(0, compose.onAllNodes(pregnancySwitch).fetchSemanticsNodes().size)

            compose.waitFor(scope("Anna")).performScrollTo().performClick()
            compose.waitFor(pregnancySwitch).performScrollTo().assertIsOff().performClick()
            val name = scenario.choosePlace()

            assertEquals("littlewardrobes-export-anna-${LocalDate.now()}.zip", name)
            compose.waitFor(hasText(text(R.string.backup_done_title)))
            val expected = ExportScope(ExportScope.Kind.CHILD, anna, withPregnancy = true)
            assertEquals(expected, manifestOf(documents).scope)
        }
    }

    @Test
    fun nothingHappensIfNoPlaceIsChosen() {
        val documents = FakeDocuments.install(withOutput = true)
        app.addChild("Anna")
        start { scenario ->
            scenario.choosePlace(isChosen = false)
            compose.waitFor(button(R.string.backup_export_button))
            assertFalse(documents.file.exists())
        }
    }

    /** An export that was running when the app was ended, in a place that cannot delete files. */
    @Test
    fun theUserLearnsThatAnInterruptedExportLeftAFile() {
        val documents = FakeDocuments.install()
        documents.canDelete = false
        documents.file.writeText("half an export")
        File(app.noBackupFilesDir, "unfinished_export").writeText(FakeDocuments.Address.toString())
        app.addChild("Anna")
        start {
            compose.waitFor(hasText(text(R.string.backup_interrupted)))
            compose.waitFor(hasText(text(R.string.backup_file_left_name, "Chosen name.zip")))
            assertTrue(documents.file.exists())
        }
    }
}
