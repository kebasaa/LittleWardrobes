package io.github.kebasaa.littlewardrobes

import android.content.Context
import androidx.work.WorkManager
import io.github.kebasaa.littlewardrobes.data.backup.system.GoogleBackupStore
import io.github.kebasaa.littlewardrobes.data.repo.base.LocalDevice
import io.github.kebasaa.littlewardrobes.ui.settings.appearance.AppearanceStore

/**
 * Manual dependency injection (work_plan.md B1): the app-wide objects, created once by
 * [LittleWardrobesApp]. Extension point (B2): one line per feature, e.g. WP-1.2 adds the
 * database, WP-1.4 the child repository. ViewModels get what they need from here through
 * their factory (see AppearanceViewModel.Factory).
 */
class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext

    /** This device's ID and clock for synced changes (SyncedWriter). Never backed up. */
    val localDevice: LocalDevice by lazy { LocalDevice.create(appContext) }

    /** Theme mode and dynamic colour (Settings > Appearance). */
    val appearanceStore: AppearanceStore = AppearanceStore.create(appContext)

    /** Whether Android may back up to the user's Google account (Settings > Google backup). */
    val googleBackupStore: GoogleBackupStore by lazy { GoogleBackupStore(appContext) }

    /**
     * Background work: reminders and opportunistic sync. WorkManager initialises itself on first
     * use (androidx.startup, default configuration); no workers are scheduled yet.
     */
    val workManager: WorkManager by lazy { WorkManager.getInstance(appContext) }
}
