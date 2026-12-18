package io.github.kebasaa.littlewardrobes.data.backup.system

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.os.Build
import android.os.ParcelFileDescriptor

/**
 * Android calls this for its own backup (manifest: android:backupAgent). Nothing goes to the
 * user's Google account unless they turned it on in Settings (work_plan.md B4, DATA-07). A
 * direct transfer to a new phone always works, since it does not leave the user's devices.
 * Which files are copied is defined in res/xml/data_extraction_rules.xml and
 * full_backup_content.xml.
 *
 * Runs without LittleWardrobesApp: Android starts the process with a plain Application.
 */
class GoogleBackupAgent : BackupAgent() {

    override fun onFullBackup(data: FullBackupDataOutput) {
        // Android 8 does not say what kind of copy this is, so it counts as a Google backup.
        val deviceTransfer = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            (data.transportFlags and FLAG_DEVICE_TO_DEVICE_TRANSFER) != 0
        if (mayBackUp(GoogleBackupStore(this).enabled.value, deviceTransfer)) {
            super.onFullBackup(data)
        }
    }

    // Key/value backup is not used (android:fullBackupOnly), but these two are abstract.
    override fun onBackup(
        oldState: ParcelFileDescriptor?,
        data: BackupDataOutput?,
        newState: ParcelFileDescriptor?,
    ) = Unit

    override fun onRestore(
        data: BackupDataInput?,
        appVersionCode: Int,
        newState: ParcelFileDescriptor?,
    ) = Unit
}

internal fun mayBackUp(googleBackupEnabled: Boolean, deviceTransfer: Boolean): Boolean =
    googleBackupEnabled || deviceTransfer
