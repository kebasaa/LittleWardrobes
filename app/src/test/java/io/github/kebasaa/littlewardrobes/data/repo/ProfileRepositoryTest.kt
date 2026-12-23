package io.github.kebasaa.littlewardrobes.data.repo

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.cash.turbine.test
import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.media.MediaFiles
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import java.io.File
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ProfileRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var children: ChildRepository
    private lateinit var pregnancies: PregnancyRepository
    private lateinit var profiles: ProfileRepository

    private val details = ChildDetails(birthDate = LocalDate.of(2025, 10, 18), gender = Gender.BOY)

    @Before
    fun createRepository() {
        dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(folder.root, "current_profile.preferences_pb") },
        )
        children = ChildRepository(phone.db, phone.tables, phone.writer)
        val mediaStore = MediaStore(
            RuntimeEnvironment.getApplication(),
            MediaFiles(folder.root, phone.wall),
            phone.db.mediaAssetDao(),
            phone.tables,
            phone.writer,
            phone.wall,
        )
        pregnancies = PregnancyRepository(phone.db, phone.tables, phone.writer, mediaStore)
        profiles = ProfileRepository(children, pregnancies, CurrentProfileStore(dataStore))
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

    /** PREG-10, PREG-13: beside the children there is the pregnancy, never its baby. */
    @Test
    fun anOngoingPregnancyIsAProfileAfterTheChildren() = runBlocking {
        val pregnancy = pregnancies.create(PregnancyDetails()).id
        val key = ProfileKey(ProfileKind.PREGNANCY, pregnancy)
        assertEquals(key, profiles.state.first().current?.key)
        assertNull(profiles.currentChild.first())
        assertEquals(emptyList<ChildProfile>(), profiles.children.first())

        val child = children.create(details)
        assertEquals(listOf(keyOf(child.id), key), profiles.state.first().profiles.map { it.key })
        profiles.select(keyOf(child.id))
        assertEquals(child, profiles.currentChild.first())
        profiles.select(key)
        assertNull(profiles.currentChild.first())

        // Closed, it is gone without a trace: the child is the only profile.
        pregnancies.close(pregnancy)
        assertEquals(listOf(keyOf(child.id)), profiles.state.first().profiles.map { it.key })
        assertEquals(child, profiles.currentChild.first())
    }

    /** Else the app would go to the welcome screen in between, and from there to the list. */
    @Test
    fun aBirthAndItsUndoGoFromOneProfileStraightToTheOther() = runBlocking {
        val pregnancy = pregnancies.create(PregnancyDetails()).id
        val baby = FixedIds.expectedBaby(pregnancy, 1)
        profiles.state.map { state -> state.profiles.map { it.key.id } }.distinctUntilChanged()
            .test(timeout = 10.seconds) {
                assertEquals(listOf(pregnancy), awaitItem())
                pregnancies.recordBirth(pregnancy, mapOf(1 to BabyBirth(details.birthDate)))
                assertEquals(listOf(baby), awaitItem())
                pregnancies.undoBirth(pregnancy)
                assertEquals(listOf(pregnancy), awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
    }

    /** "Baby" becomes "Baby 1" when a second baby is added to the pregnancy. */
    @Test
    fun aBabyIsNumberedWhenThePregnancyHasSeveral() = runBlocking {
        phone.writer.add(phone.tables.pregnancies, PregnancyEntity("p"))
        phone.writer.add(
            phone.tables.children,
            ChildEntity(FixedIds.expectedBaby("p", 1), birthDate = details.birthDate, pregnancyId = "p", babyIndex = 1),
        )
        assertEquals(listOf(null), profiles.children.first().map { it.number })

        phone.writer.update(phone.tables.pregnancies, "p") { it.copy(babyCount = 2) }
        assertEquals(listOf(1), profiles.children.first().map { it.number })
    }

    /** "Boy" becomes "Boy 1" when a second unnamed boy is added; archiving changes no number. */
    @Test
    fun childrenWithoutANameAreNumbered() = runBlocking {
        val a = children.create(details).id
        assertEquals(listOf(null), profiles.children.first().map { it.number })

        val b = children.create(details).id
        children.reorder(listOf(b, a))
        assertEquals(listOf(2, 1), profiles.children.first().map { it.number })

        children.archive(a)
        assertEquals(listOf(2), profiles.children.first().map { it.number })
        assertEquals(listOf(1), profiles.archivedChildren.first().map { it.number })
    }

    /** Neither sorting the list nor archiving a child changes the colour of another one. */
    @Test
    fun aProfileKeepsItsColour() = runBlocking {
        val ids = listOf(1_000L, 2_000L, 3_000L).map { uuidV7(nowMillis = it) }
        ids.forEach {
            phone.writer.add(phone.tables.children, ChildEntity(it, birthDate = details.birthDate))
        }
        suspend fun colors() = profiles.children.first().associate { it.child.id to it.colorNumber }
        assertEquals(mapOf(ids[0] to 0, ids[1] to 1, ids[2] to 2), colors())

        children.reorder(ids.reversed())
        assertEquals(mapOf(ids[0] to 0, ids[1] to 1, ids[2] to 2), colors())
        children.archive(ids[0])
        assertEquals(mapOf(ids[1] to 1, ids[2] to 2), colors())
        phone.writer.remove(phone.tables.children, ids[1])
        assertEquals(mapOf(ids[2] to 2), colors())

        // The colour of a pregnancy in the list is that of its baby.
        val pregnancy = pregnancies.create(PregnancyDetails()).id
        val shown = profiles.state.first().profiles.single { it.key.id == pregnancy }
        assertEquals(children.colorNumbers.first()[FixedIds.expectedBaby(pregnancy, 1)], shown.colorNumber)
        assertEquals(3, shown.colorNumber)
    }

    /** The "still needed" list of a baby that is not born yet. */
    @Test
    fun expectedBabiesAreNumberedToo() = runBlocking {
        phone.writer.add(phone.tables.pregnancies, PregnancyEntity("p", babyCount = 2))
        val ids = listOf(1, 2).map { index ->
            val id = FixedIds.expectedBaby("p", index)
            phone.writer.add(phone.tables.children, ChildEntity(id, pregnancyId = "p", babyIndex = index)).id
        }
        assertEquals(mapOf(ids[0] to 1, ids[1] to 2), children.numbers.first())
    }

    /** For the copy or move of their clothes. */
    @Test
    fun theBabiesOfAClosedPregnancyAreNumberedToo() = runBlocking {
        phone.writer.add(
            phone.tables.pregnancies,
            PregnancyEntity("p", babyCount = 2, status = PregnancyStatus.CLOSED),
        )
        val ids = listOf(1, 2).map { index ->
            val id = FixedIds.expectedBaby("p", index)
            phone.writer.add(phone.tables.children, ChildEntity(id, pregnancyId = "p", babyIndex = index)).id
        }
        assertEquals(mapOf(ids[0] to 1, ids[1] to 2), children.numbers.first())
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
