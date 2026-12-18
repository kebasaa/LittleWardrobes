package io.github.kebasaa.littlewardrobes.data.repo

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import io.github.kebasaa.littlewardrobes.domain.prediction.SizePredictor
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * @property childIds the children whose reminder is on. Some of them may no longer be listed.
 * @property warningWeeks how long before a size is needed the parents want to know, for all children.
 */
data class SizeReminderSettings(
    val childIds: Set<String> = emptySet(),
    val warningWeeks: Int = SizePredictor.DEFAULT_WARNING_WEEKS,
)

/** What this phone has told about the sizes of a child, by size key and not by date. */
data class ReportedSizes(
    val sizes: Set<String> = emptySet(),
    /** Those of [sizes] for which it was also said that pieces are still needed. */
    val withMissing: Set<String> = emptySet(),
    val lastShown: LocalDate? = null,
)

/**
 * The size reminders of this phone (PRED-05) in their own DataStore file: the settings, and what was
 * reported already. Not synced: each parent decides for their own phone. One instance per process
 * (AppContainer).
 */
class SizeReminderStore(private val dataStore: DataStore<Preferences>) {

    private val preferences: Flow<Preferences> = dataStore.data
        // With an unreadable file all reminders are off, as before they were turned on.
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }

    val settings: Flow<SizeReminderSettings> = preferences
        .map { prefs ->
            SizeReminderSettings(
                childIds = prefs[CHILD_IDS].orEmpty(),
                warningWeeks = prefs[WARNING_WEEKS] ?: SizePredictor.DEFAULT_WARNING_WEEKS,
            )
        }
        .distinctUntilChanged()

    /** What was reported is kept when a reminder is turned off, so that turning it on again repeats nothing. */
    suspend fun setOn(childId: String, isOn: Boolean) {
        dataStore.edit { prefs ->
            val on = prefs[CHILD_IDS].orEmpty()
            prefs[CHILD_IDS] = if (isOn) on + childId else on - childId
        }
    }

    /** Adds to the number that is stored, so that quick taps add up, and stays within the limits. */
    suspend fun changeWarningWeeks(by: Int) {
        dataStore.edit { prefs ->
            val weeks = prefs[WARNING_WEEKS] ?: SizePredictor.DEFAULT_WARNING_WEEKS
            prefs[WARNING_WEEKS] = (weeks + by).coerceIn(MIN_WARNING_WEEKS, MAX_WARNING_WEEKS)
        }
    }

    suspend fun reported(childId: String): ReportedSizes {
        val prefs = preferences.first()
        return ReportedSizes(
            sizes = prefs[sizesKey(childId)].orEmpty(),
            withMissing = prefs[withMissingKey(childId)].orEmpty(),
            lastShown = prefs[lastShownKey(childId)]?.let { LocalDate.ofEpochDay(it) },
        )
    }

    suspend fun setReported(childId: String, reported: ReportedSizes) {
        dataStore.edit { prefs ->
            // The day only ever moves on.
            reported.lastShown?.let { prefs[lastShownKey(childId)] = it.toEpochDay() }
            prefs[withMissingKey(childId)] = reported.withMissing
            prefs[sizesKey(childId)] = reported.sizes
        }
    }

    companion object {
        /** Less is too late to buy anything, more is too far ahead for an estimate. */
        const val MIN_WARNING_WEEKS = 2
        const val MAX_WARNING_WEEKS = 12

        private val CHILD_IDS = stringSetPreferencesKey("child_ids")
        private val WARNING_WEEKS = intPreferencesKey("warning_weeks")

        private fun sizesKey(childId: String) = stringSetPreferencesKey("sizes_$childId")
        private fun withMissingKey(childId: String) = stringSetPreferencesKey("with_missing_$childId")
        private fun lastShownKey(childId: String) = longPreferencesKey("last_shown_$childId")

        fun create(context: Context): SizeReminderStore = SizeReminderStore(
            PreferenceDataStoreFactory.create(
                produceFile = { context.preferencesDataStoreFile("size_reminders") },
            ),
        )
    }
}
