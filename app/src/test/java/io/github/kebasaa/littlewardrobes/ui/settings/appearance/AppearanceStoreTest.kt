package io.github.kebasaa.littlewardrobes.ui.settings.appearance

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.kebasaa.littlewardrobes.ui.theme.ThemeMode
import java.io.File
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
class AppearanceStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var store: AppearanceStore

    @Before
    fun createStore() {
        dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(folder.root, "appearance.preferences_pb") },
        )
        store = AppearanceStore(dataStore)
    }

    @After
    fun closeStore() {
        scope.cancel()
    }

    @Test
    fun aFreshInstallIsSystemDefaultWithoutDynamicColour() = runBlocking {
        assertEquals(AppearanceSettings(ThemeMode.SYSTEM, dynamicColor = false), store.settings.first())
    }

    @Test
    fun choicesAreStored() = runBlocking {
        store.setThemeMode(ThemeMode.DARK)
        store.setDynamicColor(true)
        assertEquals(AppearanceSettings(ThemeMode.DARK, dynamicColor = true), store.settings.first())

        store.setThemeMode(ThemeMode.LIGHT)
        assertEquals(AppearanceSettings(ThemeMode.LIGHT, dynamicColor = true), store.settings.first())
    }

    @Test
    fun anUnknownStoredModeFallsBackToSystemDefault() = runBlocking {
        dataStore.edit { it[stringPreferencesKey("theme_mode")] = "SEPIA" }
        assertEquals(ThemeMode.SYSTEM, store.settings.first().themeMode)
    }
}
