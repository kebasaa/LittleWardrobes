package io.github.kebasaa.littlewardrobes.data.repo

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.Gender
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProfileRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var children: ChildRepository
    private lateinit var profiles: ProfileRepository

    private val details = ChildDetails(birthDate = LocalDate.of(2025, 10, 18), gender = Gender.BOY)

    @Before
    fun createRepository() {
        dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(folder.root, "current_profile.preferences_pb") },
        )
        children = ChildRepository(phone.db, phone.tables, phone.writer)
        profiles = ProfileRepository(children, CurrentProfileStore(dataStore))
    }

    @After
    fun closeStore() {
        scope.cancel()
    }

    private fun keyOf(id: String) = ProfileKey(ProfileKind.CHILD, id)

    private suspend fun currentId(): String? = profiles.state.first().current?.key?.id

    @Test
    fun withoutAChildThereIsNoCurrentProfile() = runBlocking {
        assertEquals(ProfilesState(emptyList(), null), profiles.state.first())
        assertNull(profiles.currentChild.first())
    }

    @Test
    fun theOnlyChildIsTheCurrentOne() = runBlocking {
        val child = children.create(details)
        assertEquals(child.id, currentId())
        assertEquals(child, profiles.currentChild.first())
    }

    @Test
    fun ofSeveralChildrenTheChosenOneIsCurrent() = runBlocking {
        val a = children.create(details).id
        val b = children.create(details).id
        assertEquals(listOf(a, b), profiles.state.first().profiles.map { it.key.id })
        assertNull(currentId())

        profiles.select(keyOf(b))
        assertEquals(b, currentId())
    }

    /** The chosen child is archived or removed, here or by a sync. */
    @Test
    fun aChosenProfileThatIsGoneIsNotCurrent() = runBlocking {
        val a = children.create(details).id
        val b = children.create(details).id
        val c = children.create(details).id
        profiles.select(keyOf(c))

        children.archive(c)
        assertNull(currentId())

        phone.writer.remove(phone.tables.children, b)
        assertEquals(a, currentId())

        children.archive(a)
        assertEquals(ProfilesState(emptyList(), null), profiles.state.first())

        children.unarchive(c)
        assertEquals(c, currentId())
    }

    @Test
    fun anUnknownKindOfProfileIsIgnored() = runBlocking {
        val a = children.create(details).id
        children.create(details)
        dataStore.edit {
            it[stringPreferencesKey("kind")] = "PET"
            it[stringPreferencesKey("id")] = a
        }
        assertNull(currentId())
    }
}
