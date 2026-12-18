package io.github.kebasaa.littlewardrobes.data.backup.system

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether Android may copy the app's data to the user's Google account (work_plan.md DATA-07).
 * Off until the user turns it on. Local to the device: not synced with the household.
 *
 * SharedPreferences rather than DataStore, because [GoogleBackupAgent] has to read it
 * synchronously, in a process where LittleWardrobesApp and its AppContainer do not exist.
 */
class GoogleBackupStore(context: Context) {
    private val preferences: SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val _enabled = MutableStateFlow(preferences.getBoolean(ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(ENABLED, enabled).apply()
        _enabled.value = enabled
    }

    private companion object {
        /** The file name is also in res/xml/data_extraction_rules.xml and full_backup_content.xml. */
        const val FILE = "google_backup"
        const val ENABLED = "enabled"
    }
}
