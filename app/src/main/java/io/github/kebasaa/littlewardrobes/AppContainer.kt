package io.github.kebasaa.littlewardrobes

import android.content.Context
import androidx.work.WorkManager
import io.github.kebasaa.littlewardrobes.data.backup.system.GoogleBackupStore
import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.DatabaseSyncStore
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.CurrentProfileStore
import io.github.kebasaa.littlewardrobes.data.repo.ProfileRepository
import io.github.kebasaa.littlewardrobes.data.repo.base.LocalDevice
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.ui.settings.appearance.AppearanceStore

/**
 * Manual dependency injection (work_plan.md B1): the app-wide objects, created once by
 * [LittleWardrobesApp]. Extension point (B2): one line per feature, e.g. WP-1.4 adds
 * the child repository. ViewModels get what they need from here through
 * their factory (see AppearanceViewModel.Factory).
 */
class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext

    /** This device's ID and clock for synced changes (SyncedWriter). Never backed up. */
    val localDevice: LocalDevice by lazy { LocalDevice.create(appContext) }

    /** The database, for the queries of its DAOs. Changes to synced rows go through [writer]. */
    val database: AppDatabase by lazy { AppDatabase.create(appContext) }

    /** The synced tables, as [writer] takes them. */
    val tables: SyncedTables by lazy { SyncedTables(database) }

    /** Makes every change to a synced row. */
    val writer: SyncedWriter by lazy {
        SyncedWriter(DatabaseSyncStore(database, localDevice.clock), localDevice.clock)
    }

    /** The child profiles. */
    val children: ChildRepository by lazy { ChildRepository(database, tables, writer) }

    /** The profiles of the start and the switcher, and the current child of the main sections. */
    val profiles: ProfileRepository by lazy { ProfileRepository(children, CurrentProfileStore.create(appContext)) }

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
