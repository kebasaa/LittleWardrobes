package io.github.kebasaa.littlewardrobes.ui.settings.pregnancies

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import io.github.kebasaa.littlewardrobes.domain.pregnancy.WeekCount
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * How the parents want the weeks of a pregnancy to be counted, in its own DataStore file
 * ("pregnancy"). Until they choose, it is what is usual in the region of the phone's language
 * settings. Local to the device, like the other display settings. One instance per process.
 */
class WeekCountStore(private val dataStore: DataStore<Preferences>) {

    val weekCount: Flow<WeekCount> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            prefs[WEEK_COUNT]
                ?.let { stored -> WeekCount.entries.firstOrNull { it.name == stored } }
                ?: WeekCount.usualIn(Locale.getDefault().country)
        }
        .distinctUntilChanged()

    suspend fun setWeekCount(weekCount: WeekCount) {
        dataStore.edit { it[WEEK_COUNT] = weekCount.name }
    }

    companion object {
        private val WEEK_COUNT = stringPreferencesKey("week_count")

        fun create(context: Context): WeekCountStore = WeekCountStore(
            PreferenceDataStoreFactory.create(
                produceFile = { context.preferencesDataStoreFile("pregnancy") },
            ),
        )
    }
}
