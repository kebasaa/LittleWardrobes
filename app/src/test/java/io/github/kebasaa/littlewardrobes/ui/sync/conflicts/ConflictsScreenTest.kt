package io.github.kebasaa.littlewardrobes.ui.sync.conflicts

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncConflictEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncMeta
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import io.github.kebasaa.littlewardrobes.notifications.SyncNotification
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The review after syncing (SYNC-11, SYNC-14): a conflict in words, and either answer. */
@RunWith(RobolectricTestRunner::class)
class ConflictsScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun child(): ChildEntity? = runBlocking { app.container.database.childDao().findById("mia") }

    /** Mia, with a measurement, as another phone and this one changed them at the same time. */
    private fun addConflict(field: String, kept: String, other: String, rowId: String = "mia") = runBlocking {
        val container = app.container
        container.writer.add(container.tables.children, ChildEntity("mia", "Mia", birthDate = LocalDate.of(2026, 1, 5)))
        container.writer.add(
            container.tables.measurements,
            MeasurementEntity("m", "mia", LocalDate.of(2026, 9, 25), heightCm = 70.0),
        )
        container.database.syncConflictDao().insert(
            SyncConflictEntity(
                tableName = if (rowId == "mia") Tables.CHILD else Tables.MEASUREMENT,
                rowId = rowId,
                field = field,
                keptValue = kept,
                otherValue = other,
                otherDevice = "other",
                otherHlc = Hlc(2, 0, "other"),
            ),
        )
    }

    /** Opens the review as the parents do: the Household screen says that there is something to review. */
    private fun start(test: () -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitFor(hasContentDescription(text(R.string.more_options))).performClick()
            compose.waitFor(button(R.string.menu_household)).performClick()
            compose.waitFor(button(R.string.sync_review_button)).performScrollTo().performClick()
            compose.waitFor(hasText(text(R.string.sync_conflicts_title)))
            test()
        }
    }

    private fun waitUntilEmpty() {
        compose.waitFor(hasText(text(R.string.sync_conflicts_none)))
        val open = runBlocking { app.container.syncConflicts.open.first() }
        assertTrue(open.toString(), open.isEmpty())
    }

    @Test
    fun theOtherValueIsTaken() {
        addConflict("name", kept = "\"Mia\"", other = "\"Mimi\"")
        start {
            compose.waitFor(hasText("Name: Mia, or Mimi?"))
            compose.waitFor(hasText(text(R.string.sync_conflict_now, "Mia")))
            compose.waitFor(hasText(text(R.string.sync_conflict_also, "Mimi")))
            compose.waitFor(button(R.string.sync_conflict_take)).performClick()

            waitUntilEmpty()
            assertEquals("Mimi", child()?.name)
        }
    }

    /** What the notification after a daily sync does when it is tapped. */
    @Test
    fun theNotificationOpensTheReview() {
        addConflict("name", kept = "\"Mia\"", other = "\"Mimi\"")
        ActivityScenario.launch<MainActivity>(SyncNotification.intent(app)).use {
            compose.waitFor(hasText(text(R.string.sync_conflicts_title)))
            compose.waitFor(hasText("Name: Mia, or Mimi?"))
        }
    }

    @Test
    fun theValueThatIsThereIsKept() {
        addConflict("name", kept = "\"Mia\"", other = "\"Mimi\"")
        start {
            compose.waitFor(button(R.string.sync_conflict_keep)).performClick()

            waitUntilEmpty()
            assertEquals("Mia", child()?.name)
        }
    }

    @Test
    fun aRemovalIsAnsweredWithTheTwoValues() {
        addConflict(SyncMeta.DELETED_AT, kept = "null", other = "\"${Hlc(2, 0, "other")}\"", rowId = "m")
        start {
            compose.waitFor(button(R.string.sync_conflict_keep_it))
            compose.waitFor(button(R.string.sync_conflict_remove_it)).performClick()

            waitUntilEmpty()
            val measurement = runBlocking { app.container.database.measurementDao().findById("m") }
            assertNotNull(measurement?.sync?.deletedAt)
        }
    }
}
