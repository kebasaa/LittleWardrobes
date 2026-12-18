package io.github.kebasaa.littlewardrobes.ui.pregnancy.birth

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** What the parents have answered to the reminder on this phone, by the ID of the pregnancy. */
data class BirthReminderAnswers(
    /** The last day on which it was answered. */
    val answeredOn: Map<String, LocalDate> = emptyMap(),
    /** The pregnancies not to remind of again. */
    val switchedOff: Set<String> = emptySet(),
)

/**
 * The answers to the reminder around the due date (PREG-15), in their own DataStore file. Not synced: each
 * parent answers for their own phone. One instance per process (AppContainer).
 */
class BirthReminderStore(private val dataStore: DataStore<Preferences>) {

    val answers: Flow<BirthReminderAnswers> = dataStore.data
        // With an unreadable file the reminder is only shown once more.
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            val days = mutableMapOf<String, LocalDate>()
            val off = mutableSetOf<String>()
            for ((key, value) in prefs.asMap()) {
                when {
                    key.name.startsWith(ANSWERED) && value is Long ->
                        days[key.name.removePrefix(ANSWERED)] = LocalDate.ofEpochDay(value)
                    key.name.startsWith(OFF) && value == true -> off.add(key.name.removePrefix(OFF))
                }
            }
            BirthReminderAnswers(days, off)
        }
        .distinctUntilChanged()

    /** Not again on this [day]. */
    suspend fun setAnswered(pregnancyId: String, day: LocalDate) {
        dataStore.edit { it[longPreferencesKey(ANSWERED + pregnancyId)] = day.toEpochDay() }
    }

    /** Not again at all. */
    suspend fun switchOff(pregnancyId: String) {
        dataStore.edit { it[booleanPreferencesKey(OFF + pregnancyId)] = true }
    }

    companion object {
        private const val ANSWERED = "answered_"
        private const val OFF = "off_"

        fun create(context: Context): BirthReminderStore = BirthReminderStore(
            PreferenceDataStoreFactory.create(
                produceFile = { context.preferencesDataStoreFile("birth_reminder") },
            ),
        )
    }
}
