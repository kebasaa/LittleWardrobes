package io.github.kebasaa.littlewardrobes.ui.sync

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.DeviceEntity
import io.github.kebasaa.littlewardrobes.data.sync.identity.SelfSignedCertificate
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Household screen (SYNC-04, SYNC-06): this phone, the paired ones, renaming and removing. */
@RunWith(RobolectricTestRunner::class)
class HouseholdScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    /**
     * Another phone of the household, as a sync would have brought it.
     *
     * @param isPaired whether this phone is one of the household too; not after a restore from a backup.
     */
    private fun addPhone(name: String, isPaired: Boolean = true): String = runBlocking {
        val id = SelfSignedCertificate.generate().fingerprint
        if (isPaired) app.container.peers.renameThisDevice("This phone")
        app.container.writer.add(app.container.tables.devices, DeviceEntity(id, name, id, Instant.now()))
        id
    }

    /** Opens the screen from the list of profiles. */
    private fun start(test: () -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitFor(hasContentDescription(text(R.string.more_options))).performClick()
            compose.waitFor(button(R.string.menu_household)).performClick()
            compose.waitFor(hasText(text(R.string.sync_household_intro)))
            test()
        }
    }

    private fun rename(to: String) {
        compose.waitFor(hasSetTextAction()).performTextReplacement(to)
        compose.waitFor(button(R.string.sync_save)).performClick()
    }

    @Test
    fun aPhoneOnItsOwnHasNoOtherPhones() = start {
        compose.waitFor(hasText(text(R.string.sync_paired_none)))
        compose.waitFor(hasText(text(R.string.sync_this_phone_not_paired)))
        compose.waitFor(button(R.string.sync_invite_button)).performScrollTo()
        compose.waitFor(button(R.string.sync_join_button)).performScrollTo()
    }

    @Test
    fun thisPhoneIsRenamed() = start {
        compose.waitFor(button(R.string.sync_rename_this_phone)).performClick()
        rename("Kitchen tablet")

        compose.waitFor(hasText("Kitchen tablet"))
        assertEquals("Kitchen tablet", runBlocking { app.container.peers.thisDevice.first() }?.name)
    }

    /** A restore or a move to a new phone brings the household's phones, but not that this phone is one of them. */
    @Test
    fun aRestoredPhoneSaysThatItHasToBePairedAgain() {
        addPhone("Pixel B", isPaired = false)
        start { compose.waitFor(hasText(text(R.string.sync_restored_notice))) }
    }

    @Test
    fun aPhoneOfTheHouseholdIsNotTakenForARestoredOne() {
        addPhone("Pixel B")
        start {
            compose.waitFor(hasText("Pixel B"))
            compose.onNode(hasText(text(R.string.sync_restored_notice))).assertDoesNotExist()
        }
    }

    @Test
    fun aPairedPhoneIsRenamedAndRemoved() {
        val ben = addPhone("Pixel B")
        start {
            compose.waitFor(hasText("Pixel B"))
            compose.waitFor(hasContentDescription(text(R.string.sync_device_menu, "Pixel B"))).performClick()
            compose.waitFor(hasText(text(R.string.sync_rename))).performClick()
            rename("Ben's Pixel")

            compose.waitFor(hasText("Ben's Pixel"))
            assertEquals("Ben's Pixel", runBlocking { app.container.peers.find(ben) }?.name)

            compose.waitFor(hasContentDescription(text(R.string.sync_device_menu, "Ben's Pixel"))).performClick()
            compose.waitFor(hasText(text(R.string.sync_remove))).performClick()
            compose.waitFor(hasText(text(R.string.sync_remove_title, "Ben's Pixel")))
            compose.waitFor(button(R.string.sync_remove_confirm)).performClick()

            compose.waitFor(hasText(text(R.string.sync_paired_none)))
            // Removed, not deleted: the household still knows it.
            assertNotNull(runBlocking { app.container.peers.find(ben) }?.revokedAt)
            assertTrue(runBlocking { app.container.peers.trusted.first() }.isEmpty())
        }
    }

    @Test
    fun theButtonsOpenPairing() = start {
        compose.waitFor(button(R.string.sync_join_button)).performScrollTo().performClick()
        compose.waitFor(hasText(text(R.string.sync_join_instructions)))
    }
}
