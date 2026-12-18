package io.github.kebasaa.littlewardrobes.data.repo

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import io.github.kebasaa.littlewardrobes.domain.transfer.suggestions.HandDown
import io.github.kebasaa.littlewardrobes.domain.transfer.suggestions.HandDownAnswers
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The answers to the suggestions to hand clothes down (XFER-08), in their own DataStore file. Not synced:
 * each parent answers for their own phone. One instance per process (AppContainer).
 */
class HandDownAnswerStore(private val dataStore: DataStore<Preferences>) {

    val answers: Flow<HandDownAnswers> = dataStore.data
        // With an unreadable file the suggestions only come once more.
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            val later = mutableMapOf<HandDown, LocalDate>()
            val dismissed = mutableSetOf<HandDown>()
            for ((key, value) in prefs.asMap()) {
                val (answer, handDown) = parse(key.name) ?: continue
                when {
                    answer == LATER && value is Long -> later[handDown] = LocalDate.ofEpochDay(value)
                    answer == DISMISSED && value == true -> dismissed.add(handDown)
                }
            }
            HandDownAnswers(later, dismissed, prefs[UNDONE].orEmpty())
        }
        .distinctUntilChanged()

    /** "Later", answered on this [day]. */
    suspend fun postpone(handDown: HandDown, day: LocalDate) {
        dataStore.edit { it[longPreferencesKey(name(LATER, handDown))] = day.toEpochDay() }
    }

    /** Not again at all. */
    suspend fun dismiss(handDown: HandDown) {
        dataStore.edit { it[booleanPreferencesKey(name(DISMISSED, handDown))] = true }
    }

    /** The transfer with this ID in the history was undone, so its clothes can be suggested again. */
    suspend fun addUndoneTransfer(id: String) {
        dataStore.edit { it[UNDONE] = it[UNDONE].orEmpty() + id }
    }

    private fun name(answer: String, handDown: HandDown): String =
        listOf(answer, handDown.fromChildId, handDown.toChildId, handDown.sizeKey).joinToString("/")

    private fun parse(name: String): Pair<String, HandDown>? {
        val parts = name.split("/")
        return if (parts.size == 4) parts[0] to HandDown(parts[1], parts[2], parts[3]) else null
    }

    companion object {
        private const val LATER = "later"
        private const val DISMISSED = "dismissed"
        private val UNDONE = stringSetPreferencesKey("undone_transfers")

        fun create(context: Context): HandDownAnswerStore = HandDownAnswerStore(
            PreferenceDataStoreFactory.create(
                produceFile = { context.preferencesDataStoreFile("hand_down_answers") },
            ),
        )
    }
}
