package io.github.kebasaa.littlewardrobes.data.repo

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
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

    /** "Baby" becomes "Baby 1" when a second baby is added to the pregnancy. */
    @Test
    fun aChildKnowsHowManyBabiesThePregnancyHas() = runBlocking {
        suspend fun babyCounts() = profiles.children.first().map { it.babyCount }
        phone.writer.add(phone.tables.pregnancies, PregnancyEntity("p"))
        phone.writer.add(
            phone.tables.children,
            ChildEntity(FixedIds.expectedBaby("p", 1), birthDate = details.birthDate, pregnancyId = "p", babyIndex = 1),
        )
        children.create(details)
        assertEquals(listOf(1, 1), babyCounts())

        phone.writer.update(phone.tables.pregnancies, "p") { it.copy(babyCount = 2) }
        assertEquals(listOf(2, 1), babyCounts())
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
