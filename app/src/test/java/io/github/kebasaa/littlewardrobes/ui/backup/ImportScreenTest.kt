package io.github.kebasaa.littlewardrobes.ui.backup

import android.app.Activity
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.backup.export.FakeDocuments
import io.github.kebasaa.littlewardrobes.data.backup.restore.DocumentSource
import io.github.kebasaa.littlewardrobes.data.backup.restore.ImportState
import io.github.kebasaa.littlewardrobes.data.backup.restore.export
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhones
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The import as the parents see it, on a new phone and on one that has records. */
@RunWith(RobolectricTestRunner::class)
class ImportScreenTest {
    @get:Rule(order = 0)
    val phones = SyncPhones()

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun count(matcher: SemanticsMatcher): Int = compose.onAllNodes(matcher).fetchSemanticsNodes().size

    /** An export of another phone with a child of this name, as the file that the picker gives. */
    private fun fileWith(name: String) {
        val content = runBlocking {
            val old = phones.add("old")
            old.addChild("child", name)
            old.export()
        }
        FakeDocuments.install().file.writeBytes(content)
    }

    private fun ActivityScenario<MainActivity>.chooseFile() {
        compose.waitFor(button(R.string.backup_import_choose)).performScrollTo().performClick()
        compose.waitForIdle()
        onActivity { activity ->
            val request = shadowOf(activity).nextStartedActivityForResult
            assertEquals(Intent.ACTION_OPEN_DOCUMENT, request.intent.action)
            assertArrayEquals(
                arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"),
                request.intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES),
            )
            val answer = Intent().setData(FakeDocuments.Address)
            shadowOf(activity).receiveResult(request.intent, Activity.RESULT_OK, answer)
        }
    }

    private fun openBackupScreen() {
        compose.waitFor(hasContentDescription(text(R.string.more_options))).performClick()
        compose.waitFor(button(R.string.menu_backup)).performClick()
    }

    @Test
    fun aNewPhoneStartsWithABackup() {
        fileWith("Emma")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitFor(button(R.string.backup_import_welcome)).performScrollTo().performClick()
            scenario.chooseFile()

            compose.waitFor(hasText(text(R.string.backup_import_profiles, "Emma")))
            compose.waitFor(hasText(app.resources.getQuantityString(R.plurals.backup_import_added, 1, 1)))
            // There is nothing yet that could stay as it is.
            assertEquals(0, count(hasText(text(R.string.backup_import_newer_stays))))
            compose.waitFor(button(R.string.backup_import_start)).performScrollTo().performClick()

            compose.waitFor(hasText(text(R.string.backup_import_done_title)))
            compose.waitFor(hasText(app.resources.getQuantityString(R.plurals.backup_import_was_added, 1, 1)))
            compose.waitFor(button(R.string.backup_result_close)).performScrollTo().performClick()

            // Back at the start, which is the list of profiles now.
            compose.waitFor(hasText(text(R.string.children_select_title)))
            compose.waitFor(hasText("Emma") and hasClickAction())
        }
    }

    /** As the user does it with the screen, but without one. */
    private fun importFile() {
        val imports = app.container.imports
        imports.open(DocumentSource(app, FakeDocuments.Address))
        runBlocking {
            withTimeout(30_000) {
                imports.state.first { it is ImportState.Ready }
                imports.start(bringBackDeleted = false)
                imports.state.first { it is ImportState.Done }
            }
        }
        imports.dismiss()
    }

    @Test
    fun aDeletedChildComesBackOnlyIfTheUserSaysSo() {
        fileWith("Emma")
        importFile()
        runBlocking { app.container.erasure.eraseChild("child") }
        app.addChild("Anna")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            openBackupScreen()
            scenario.chooseFile()

            compose.waitFor(hasText(text(R.string.backup_import_deleted, "Emma")))
            compose.waitFor(hasText(text(R.string.backup_import_nothing)))
            assertEquals(0, count(button(R.string.backup_import_start)))

            val bringBack = hasText(text(R.string.backup_import_bring_back)) and isToggleable()
            compose.waitFor(bringBack).performScrollTo().assertIsOff().performClick()
            compose.waitFor(button(R.string.backup_import_start)).performScrollTo().performClick()

            compose.waitFor(hasText(text(R.string.backup_import_back, "Emma")))
            assertEquals(2, runBlocking { app.container.profiles.state.first() }.profiles.size)
        }
    }

    @Test
    fun aFileThatIsNoExportChangesNothing() {
        FakeDocuments.install().file.writeText("A letter")
        app.addChild("Anna")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            openBackupScreen()
            scenario.chooseFile()
            compose.waitFor(hasText(text(R.string.backup_import_failed_title)))
            compose.waitFor(hasText(text(R.string.backup_import_not_an_export)))
            compose.waitFor(hasText(text(R.string.backup_import_unchanged)))
            // And the user can try another file.
            compose.waitFor(button(R.string.backup_import_choose))
            assertEquals(1, runBlocking { app.container.profiles.state.first() }.profiles.size)
        }
    }
}
