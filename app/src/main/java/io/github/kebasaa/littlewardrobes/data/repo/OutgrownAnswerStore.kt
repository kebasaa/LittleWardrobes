package io.github.kebasaa.littlewardrobes.data.repo

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The outgrown sizes about which the parents have answered on this phone (PRED-07), in their own
 * DataStore file. Not synced: each parent answers for their own phone. One instance per process
 * (AppContainer).
 */
class OutgrownAnswerStore(private val dataStore: DataStore<Preferences>) {

    /** The keys of the answered sizes of a child. */
    fun answered(childId: String): Flow<Set<String>> = dataStore.data
        // With an unreadable file the questions are only asked once more.
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[stringSetPreferencesKey(childId)].orEmpty() }
        .distinctUntilChanged()

    /** @param isAnswered false to ask again, after the answer was undone. */
    suspend fun setAnswered(childId: String, sizeKey: String, isAnswered: Boolean) {
        val key = stringSetPreferencesKey(childId)
        dataStore.edit { prefs ->
            val answered = prefs[key].orEmpty()
            prefs[key] = if (isAnswered) answered + sizeKey else answered - sizeKey
        }
    }

    companion object {
        fun create(context: Context): OutgrownAnswerStore = OutgrownAnswerStore(
            PreferenceDataStoreFactory.create(
                produceFile = { context.preferencesDataStoreFile("outgrown_answers") },
            ),
        )
    }
}
