package io.github.kebasaa.littlewardrobes.ui.settings.pregnancies

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.kebasaa.littlewardrobes.domain.pregnancy.WeekCount
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WeekCountStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val locale = Locale.getDefault()
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var store: WeekCountStore

    @Before
    fun createStore() {
        dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(folder.root, "pregnancy.preferences_pb") },
        )
        store = WeekCountStore(dataStore)
    }

    @After
    fun closeStore() {
        Locale.setDefault(locale)
        scope.cancel()
    }

    @Test
    fun withoutAChoiceItIsWhatIsUsualInThePhonesRegion() = runBlocking {
        Locale.setDefault(Locale.forLanguageTag("en-CH"))
        assertEquals(WeekCount.CURRENT, store.weekCount.first())
        Locale.setDefault(Locale.forLanguageTag("en-ZA"))
        assertEquals(WeekCount.COMPLETED, store.weekCount.first())
        Locale.setDefault(Locale.forLanguageTag("en"))
        assertEquals(WeekCount.COMPLETED, store.weekCount.first())
    }

    @Test
    fun theChoiceOfTheParentsCountsInEveryRegion() = runBlocking {
        Locale.setDefault(Locale.forLanguageTag("de-CH"))
        store.setWeekCount(WeekCount.COMPLETED)
        assertEquals(WeekCount.COMPLETED, store.weekCount.first())
        Locale.setDefault(Locale.forLanguageTag("en-ZA"))
        store.setWeekCount(WeekCount.CURRENT)
        assertEquals(WeekCount.CURRENT, store.weekCount.first())
    }

    @Test
    fun anUnknownStoredChoiceIsIgnored() = runBlocking {
        Locale.setDefault(Locale.forLanguageTag("en-ZA"))
        dataStore.edit { it[stringPreferencesKey("week_count")] = "MOON" }
        assertEquals(WeekCount.COMPLETED, store.weekCount.first())
    }
}
