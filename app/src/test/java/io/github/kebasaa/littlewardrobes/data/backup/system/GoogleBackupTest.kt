package io.github.kebasaa.littlewardrobes.data.backup.system

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Google backup is opt-in (work_plan.md DATA-07). */
@RunWith(RobolectricTestRunner::class)
class GoogleBackupTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun aFreshInstallDoesNotBackUpToGoogle() {
        assertFalse(GoogleBackupStore(context).enabled.value)
    }

    @Test
    fun theChoiceIsStored() {
        val store = GoogleBackupStore(context)

        store.setEnabled(true)
        assertTrue(store.enabled.value)
        assertTrue(GoogleBackupStore(context).enabled.value)

        store.setEnabled(false)
        assertFalse(GoogleBackupStore(context).enabled.value)
    }

    @Test
    fun onlyATransferToANewPhoneIsAllowedWhileOff() {
        assertFalse(mayBackUp(googleBackupEnabled = false, deviceTransfer = false))
        assertTrue(mayBackUp(googleBackupEnabled = false, deviceTransfer = true))
        assertTrue(mayBackUp(googleBackupEnabled = true, deviceTransfer = false))
    }

    /** Without the agent in the manifest, Android would back up whatever the setting says. */
    @Test
    fun theManifestUsesTheAgent() {
        val info = context.applicationInfo
        assertEquals(GoogleBackupAgent::class.java.name, info.backupAgentName)
        assertTrue(info.flags and ApplicationInfo.FLAG_FULL_BACKUP_ONLY != 0)
    }
}
