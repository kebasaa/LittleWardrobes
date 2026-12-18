package io.github.kebasaa.littlewardrobes.data.repo

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** What a profile is (work_plan.md B11). The names are stored: never rename one. */
enum class ProfileKind { CHILD, PREGNANCY }

/** Which profile: the kind and the ID of its row. */
data class ProfileKey(val kind: ProfileKind, val id: String)

/**
 * The profile this phone showed last, in its own DataStore file. Not synced: each parent looks at
 * the child they want. The profile may be archived or removed by now; [ProfileRepository] checks
 * that, so read the current profile there. One instance per process (AppContainer).
 */
class CurrentProfileStore(private val dataStore: DataStore<Preferences>) {

    val key: Flow<ProfileKey?> = dataStore.data
        // An unreadable file only means that nothing is chosen.
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            val kind = ProfileKind.entries.firstOrNull { it.name == prefs[KIND] }
            val id = prefs[ID]
            if (kind != null && id != null) ProfileKey(kind, id) else null
        }
        .distinctUntilChanged()

    suspend fun set(key: ProfileKey) {
        dataStore.edit {
            it[KIND] = key.kind.name
            it[ID] = key.id
        }
    }

    companion object {
        private val KIND = stringPreferencesKey("kind")
        private val ID = stringPreferencesKey("id")

        fun create(context: Context): CurrentProfileStore = CurrentProfileStore(
            PreferenceDataStoreFactory.create(
                produceFile = { context.preferencesDataStoreFile("current_profile") },
            ),
        )
    }
}
