package io.github.kebasaa.littlewardrobes.data.sync.protocol

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * "Sync once a day" (SYNC-09, work_plan.md B8 "Triggers and status"): off by default, and each phone decides for
 * itself, so it is in a DataStore file of this phone and not synced or exported. One instance per process.
 */
class SyncSettings(private val dataStore: DataStore<Preferences>) {

    /** Whether the daily sync is on. */
    val isDaily: Flow<Boolean> = dataStore.data
        // An unreadable file means the default: off.
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[DAILY] ?: false }
        .distinctUntilChanged()

    suspend fun setDaily(on: Boolean) {
        dataStore.edit { it[DAILY] = on }
    }

    companion object {
        private val DAILY = booleanPreferencesKey("daily_sync")

        fun create(context: Context): SyncSettings = SyncSettings(
            PreferenceDataStoreFactory.create(produceFile = { context.preferencesDataStoreFile("sync_settings") }),
        )
    }
}
