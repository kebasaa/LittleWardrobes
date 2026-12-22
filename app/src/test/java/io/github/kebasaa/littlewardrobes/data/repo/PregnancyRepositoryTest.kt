package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.DueDateBasis
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineEntity
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.db.SyncMeta
import io.github.kebasaa.littlewardrobes.data.db.SyncedRow
import io.github.kebasaa.littlewardrobes.data.db.TimelineKind
import io.github.kebasaa.littlewardrobes.data.media.MediaFiles
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedTable
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.domain.merge.ofFields
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PregnancyRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    /** The other parent's phone. */
    @get:Rule
    val otherPhone = AppDatabaseRule("other")

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var pregnancies: PregnancyRepository
    private lateinit var otherPregnancies: PregnancyRepository

    private val day = LocalDate.of(2026, 9, 25)
    private val dueDate = LocalDate.of(2027, 4, 7)
    private val checkup = PregnancyEntryDetails(day, PregnancyEntryKind.CHECKUP)

    @Before
    fun createRepositories() {
        pregnancies = repositoryOn(phone)
        otherPregnancies = repositoryOn(otherPhone)
    }

    private fun repositoryOn(phone: AppDatabaseRule): PregnancyRepository {
        val files = MediaFiles(folder.newFolder(), phone.wall)
        val mediaStore = MediaStore(
            RuntimeEnvironment.getApplication(),
            files,
            phone.db.mediaAssetDao(),
            phone.tables,
            phone.writer,
            phone.wall,
        )
        return PregnancyRepository(phone.db, phone.tables, phone.writer, mediaStore)
    }

    private suspend fun babies(id: String, on: AppDatabaseRule = phone): List<ChildEntity> =
        on.db.childDao().observeByPregnancy(id).first()

    /** The numbers of the babies that are counted: not archived. */
    private suspend fun counted(id: String, on: AppDatabaseRule = phone): List<Int?> =
        babies(id, on).filter { it.archivedAt == null }.map { it.babyIndex }

    private suspend fun profile(id: String): PregnancyProfile = checkNotNull(pregnancies.pregnancy(id).first())

    private suspend fun onlyEntry(id: String): PregnancyEntry = pregnancies.entries(id).first().single()

    private suspend fun addAsset(sha256: String): String = phone.writer.add(
        phone.tables.mediaAssets,
        MediaAssetEntity(FixedIds.mediaAsset(sha256), sha256 = sha256, mimeType = "image/jpeg", byteSize = 1),
    ).id

    // The pregnancy and its babies

    @Test
    fun nothingHasToBeFilledIn() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id

        assertEquals(PregnancyDetails(names = listOf(null)), profile(id).details)
        assertEquals(listOf(FixedIds.expectedBaby(id, 1)), babies(id).map { it.id })
        assertNull(babies(id).single().birthDate)
        assertEquals(listOf(id), pregnancies.ongoing.first().map { it.pregnancy.id })
    }

    @Test
    fun twinsHaveAProfileEach() = runTest {
        val details = PregnancyDetails(dueDate, DueDateBasis.ULTRASOUND, 2, names = listOf(null, "Mia"), note = "a")
        val id = pregnancies.create(details).id

        assertEquals(details, profile(id).details)
        assertEquals(listOf(1, 2), counted(id))
        assertEquals(listOf(null, "Mia"), babies(id).map { it.name })
    }

    @Test
    fun theGenderCanBeKnownFromTheStart() = runTest {
        val girl = PregnancyDetails(dueDate, names = listOf("Mia"), genders = mapOf(1 to Gender.GIRL))
        val one = pregnancies.create(girl).id
        assertEquals(listOf("Mia" to Gender.GIRL), babies(one).map { it.name to it.gender })
        assertEquals(girl, profile(one).details)

        val twins = pregnancies.create(PregnancyDetails(babyCount = 2, genders = mapOf(2 to Gender.BOY))).id
        assertEquals(listOf(Gender.NEUTRAL, Gender.BOY), babies(twins).map { it.gender })
    }

    @Test
    fun theGenderCanBeChangedAtAnyTime() = runTest {
        val unknown = PregnancyDetails(names = listOf(null))
        val girl = unknown.copy(genders = mapOf(1 to Gender.GIRL))
        val boy = unknown.copy(genders = mapOf(1 to Gender.BOY))
        val id = pregnancies.create(unknown).id
        pregnancies.update(id, unknown, girl)
        assertEquals(Gender.GIRL, profile(id).gender)
        pregnancies.update(id, girl, boy)
        assertEquals(Gender.BOY, profile(id).gender)

        // What another phone changed since the form was opened stays, if it was not changed here.
        pregnancies.update(id, girl, girl.copy(names = listOf("Mia")))
        assertEquals("Mia" to Gender.BOY, profile(id).babies.single().let { it.name to it.gender })

        pregnancies.update(id, boy, unknown)
        assertEquals(Gender.NEUTRAL, profile(id).gender)
    }

    /** A baby that is added later, and one that comes back with everything that was known. */
    @Test
    fun anotherBabyHasAGenderOfItsOwn() = runTest {
        val one = PregnancyDetails(names = listOf(null), genders = mapOf(1 to Gender.GIRL))
        val two = PregnancyDetails(babyCount = 2, names = listOf(null, null), genders = one.genders + (2 to Gender.BOY))
        val id = pregnancies.create(one).id
        pregnancies.update(id, one, two)
        assertEquals(listOf(Gender.GIRL, Gender.BOY), profile(id).babies.map { it.gender })

        pregnancies.update(id, two, one)
        pregnancies.update(id, one, two.copy(genders = one.genders))
        assertEquals(listOf(Gender.GIRL, Gender.BOY), profile(id).babies.map { it.gender })
    }

    @Test
    fun anImpossibleNumberOfBabiesIsRefused() = runTest {
        listOf(0, PregnancyRepository.MAX_BABIES + 1).forEach { count ->
            try {
                pregnancies.create(PregnancyDetails(babyCount = count))
                fail("Accepted")
            } catch (_: IllegalArgumentException) {
                // As it should be.
            }
        }
        assertEquals(emptyList<PregnancyProfile>(), pregnancies.ongoing.first())
    }

    /** B11: the profile of a baby that is no longer counted is kept with its wardrobe. */
    @Test
    fun loweringAndRaisingTheNumberKeepsNameAndWardrobe() = runTest {
        val two = PregnancyDetails(babyCount = 2, names = listOf("Ben", "Mia"))
        val one = PregnancyDetails(babyCount = 1, names = listOf("Ben"))
        val id = pregnancies.create(two).id
        val mia = FixedIds.expectedBaby(id, 2)
        val line = phone.writer.add(phone.tables.inventoryLines, InventoryLineEntity("line", mia, "item", "eu56"))

        pregnancies.update(id, two, one)
        assertEquals(one, profile(id).details)
        assertEquals(listOf(1), counted(id))
        assertEquals(2, babies(id).size)

        // The form knows nothing of the name it once had.
        pregnancies.update(id, one, PregnancyDetails(babyCount = 3, names = listOf("Ben", null, null)))
        assertEquals(listOf("Ben", "Mia", null), profile(id).names)
        assertEquals(listOf(1, 2, 3), counted(id))
        assertEquals(line, phone.db.inventoryLineDao().findById("line"))
    }

    /** B11: the parents choose, and everything stays with the baby it belongs to. */
    @Test
    fun theFirstOfTwoBabiesCanBeSetAsideAndBroughtBack() = runTest {
        val two = PregnancyDetails(babyCount = 2, names = listOf("Ben", "Mia"))
        val onlyMia = PregnancyDetails(babyCount = 1, names = listOf("Mia"), setAside = setOf(1))
        val id = pregnancies.create(two).id
        val ben = FixedIds.expectedBaby(id, 1)
        val line = phone.writer.add(phone.tables.inventoryLines, InventoryLineEntity("line", ben, "item", "eu56"))
        val mia = babies(id)[1]

        pregnancies.update(id, two, onlyMia)
        assertEquals(onlyMia, profile(id).details)
        assertEquals(listOf(2), profile(id).babyNumbers)
        assertEquals("Ben", profile(id).nameOf(1))
        assertEquals(listOf(2), counted(id))
        assertEquals(mia, babies(id)[1])
        assertEquals(listOf(mia), phone.db.childDao().observeExpectedBabies().first())
        // Nothing left to do after a merge either.
        pregnancies.alignBabies(id)
        assertEquals(listOf(2), counted(id))

        // The form shows an empty name for the baby that comes back.
        pregnancies.update(id, onlyMia, PregnancyDetails(babyCount = 2, names = listOf(null, "Mia")))
        assertEquals(two, profile(id).details)
        assertEquals(line, phone.db.inventoryLineDao().findById("line"))
    }

    @Test
    fun theMiddleOfThreeBabiesCanBeSetAside() = runTest {
        val three = PregnancyDetails(babyCount = 3, names = listOf(null, "Mia", null))
        val id = pregnancies.create(three).id
        val two = PregnancyDetails(babyCount = 2, names = listOf(null, "Ben"), setAside = setOf(2))
        pregnancies.update(id, three, two)
        assertEquals(two, profile(id).details)
        assertEquals(listOf(null, "Mia", "Ben"), babies(id).map { it.name })
        assertEquals(listOf(1, 3), counted(id))
    }

    /** The number stays the same, so the stored one says nothing about the change. */
    @Test
    fun theOtherBabyCanBeChosenInstead() = runTest {
        val id = pregnancies.create(PregnancyDetails(babyCount = 2)).id
        val second = PregnancyDetails(setAside = setOf(1))
        pregnancies.update(id, PregnancyDetails(babyCount = 2), second)
        pregnancies.update(id, second, PregnancyDetails())
        assertEquals(listOf(1), profile(id).babyNumbers)
        assertEquals(listOf(1), counted(id))
    }

    @Test
    fun onlyWhatWasChangedIsSaved() = runTest {
        val before = PregnancyDetails(dueDate, DueDateBasis.LAST_PERIOD, names = listOf(null), note = "a")
        val id = pregnancies.create(before).id
        // Meanwhile, from the other phone.
        phone.writer.update(phone.tables.pregnancies, id) { it.copy(note = "b") }
        phone.writer.update(phone.tables.children, FixedIds.expectedBaby(id, 1)) { it.copy(name = "Mia") }

        val corrected = before.copy(dueDate = dueDate.minusDays(4), dueDateBasis = DueDateBasis.ULTRASOUND)
        pregnancies.update(id, before, corrected)

        assertEquals(corrected.copy(note = "b", names = listOf("Mia")), profile(id).details)
    }

    @Test
    fun aNameCanBeGivenAndTakenBack() = runTest {
        val unnamed = PregnancyDetails(names = listOf(null))
        val named = PregnancyDetails(names = listOf("Mia"))
        val id = pregnancies.create(unnamed).id
        pregnancies.update(id, unnamed, named)
        assertEquals(listOf("Mia"), profile(id).names)
        pregnancies.update(id, named, unnamed)
        assertEquals(listOf(null), profile(id).names)
    }

    @Test
    fun afterABirthTheBabiesAreLeftAlone() = runTest {
        val before = PregnancyDetails(names = listOf(null))
        val id = pregnancies.create(before).id
        phone.writer.update(phone.tables.pregnancies, id) { it.copy(status = PregnancyStatus.BORN) }
        phone.writer.update(phone.tables.children, FixedIds.expectedBaby(id, 1)) { it.copy(birthDate = dueDate) }

        val boy = mapOf(1 to Gender.BOY)
        val after = PregnancyDetails(babyCount = 2, names = listOf("Mia", null), note = "n", genders = boy)
        pregnancies.update(id, before, after)

        assertEquals(PregnancyDetails(names = listOf(null), note = "n"), profile(id).details)
        assertEquals(1, babies(id).size)
    }

    // The birth

    private val birth = LocalDate.of(2027, 4, 2)

    private suspend fun pregnancy(id: String): PregnancyEntity = checkNotNull(phone.db.pregnancyDao().findById(id))

    private suspend fun children(): List<ChildEntity> = phone.db.childDao().observeChildren().first()

    /** "Done when" of WP-5.4: the same profile, with everything that was prepared. */
    @Test
    fun aBirthCompletesTheProfileOfTheBaby() = runTest {
        phone.writer.add(phone.tables.children, ChildEntity("anna", birthDate = day, sortOrder = 4))
        val id = pregnancies.create(PregnancyDetails(dueDate)).id
        val baby = FixedIds.expectedBaby(id, 1)
        val line = phone.writer.add(phone.tables.inventoryLines, InventoryLineEntity("line", baby, "item", "eu56"))
        val scan = addAsset("aa")
        pregnancies.choosePhoto(id, 1, scan)
        phone.writer.update(phone.tables.children, baby) { it.copy(fourSeasons = true) }
        val before = babies(id).single()

        val born = pregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth, "Mia", Gender.GIRL, 3400, 51.0))).single()

        assertEquals(
            before.copy(
                name = "Mia",
                birthDate = birth,
                birthWeightG = 3400,
                birthLengthCm = 51.0,
                gender = Gender.GIRL,
                sortOrder = 5,
                sync = born.sync,
            ),
            born,
        )
        assertEquals(scan, born.photoAssetId)
        assertEquals(listOf("anna", baby), children().map { it.id })
        assertEquals(line, phone.db.inventoryLineDao().findById("line"))
        assertEquals(PregnancyStatus.BORN, pregnancy(id).status)
        assertEquals(birth, pregnancy(id).endDate)
        assertEquals(emptyList<PregnancyProfile>(), pregnancies.ongoing.first())
        assertEquals(listOf("Mia"), profile(id).names)
        assertEquals(emptyList<ExpectedBaby>(), profile(id).unborn)
    }

    @Test
    fun theDateOfBirthIsEnough() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        val born = pregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth))).single()
        assertEquals(birth, born.birthDate)
        assertEquals(listOf(null, null, null), listOf(born.name, born.birthWeightG, born.birthLengthCm))
        assertEquals(Gender.NEUTRAL, born.gender)
    }

    @Test
    fun twinsCanBeBornOnDifferentDays() = runTest {
        val id = pregnancies.create(PregnancyDetails(babyCount = 2, names = listOf(null, "Mia"))).id
        pregnancies.recordBirth(id, mapOf(2 to BabyBirth(birth.plusDays(1), "Mia"), 1 to BabyBirth(birth)))

        assertEquals(listOf(birth, birth.plusDays(1)), children().map { it.birthDate })
        assertEquals(listOf(null, "Mia"), children().map { it.name })
        assertEquals(birth, profile(id).pregnancy.endDate)
        // Both stay "Baby 1" and "Mia".
        assertEquals(listOf(1, 2), profile(id).babyNumbers)

        // The page of the pregnancy follows a correction in the profile of the child.
        phone.writer.update(phone.tables.children, children()[0].id) { it.copy(birthDate = birth.minusDays(1)) }
        assertEquals(birth.minusDays(1), profile(id).pregnancy.endDate)
    }

    /** Nobody has to enter all of them. The other one is set aside, and can still be entered later. */
    @Test
    fun oneOfTwoBabiesCanBeEnteredAndTheOtherOneLater() = runTest {
        val id = pregnancies.create(PregnancyDetails(babyCount = 2, names = listOf("Ben", "Mia"))).id
        val mia = FixedIds.expectedBaby(id, 2)
        val line = phone.writer.add(phone.tables.inventoryLines, InventoryLineEntity("line", mia, "item", "eu56"))

        pregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth, "Ben")))
        assertEquals(PregnancyStatus.BORN, pregnancy(id).status)
        assertEquals(listOf(1), profile(id).babyNumbers)
        assertEquals(listOf(2 to "Mia"), profile(id).unborn.map { it.number to it.name })
        assertEquals(listOf(1), counted(id))
        assertNull(babies(id)[1].birthDate)

        pregnancies.recordBirth(id, mapOf(2 to BabyBirth(birth.plusDays(20), "Mia")))
        assertEquals(listOf(1, 2), profile(id).babyNumbers)
        assertEquals(listOf(1, 2), counted(id))
        assertEquals(listOf("Ben", "Mia"), children().map { it.name })
        assertEquals(listOf(birth, birth.plusDays(20)), children().map { it.birthDate })
        assertEquals(birth, pregnancy(id).endDate)
        assertEquals(line, phone.db.inventoryLineDao().findById("line"))
    }

    /** The numbers of the babies can have gaps. */
    @Test
    fun aBabySetAsideBeforeTheBirthStaysSetAside() = runTest {
        val two = PregnancyDetails(babyCount = 2, names = listOf(null, null))
        val id = pregnancies.create(two).id
        pregnancies.update(id, two, PregnancyDetails(names = listOf(null), setAside = setOf(1)))
        assertEquals(listOf(2), profile(id).unborn.map { it.number })

        pregnancies.recordBirth(id, mapOf(2 to BabyBirth(birth)))
        assertEquals(listOf(FixedIds.expectedBaby(id, 2)), children().map { it.id })
        assertEquals(listOf(2), counted(id))
        assertNull(babies(id)[0].birthDate)
        assertEquals(listOf(2), profile(id).babyNumbers)
    }

    /** A birth entered by mistake: the same rows, and nothing else that was recorded is lost. */
    @Test
    fun aBirthCanBeUndone() = runTest {
        val details = PregnancyDetails(dueDate, babyCount = 2, names = listOf(null, "Mia"))
        val id = pregnancies.create(details).id
        val first = FixedIds.expectedBaby(id, 1)
        val line = phone.writer.add(phone.tables.inventoryLines, InventoryLineEntity("line", first, "item", "eu56"))
        val scan = addAsset("aa")
        pregnancies.choosePhoto(id, 2, scan)
        pregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth, weightG = 3400), 2 to BabyBirth(birth, "Mia")))
        // Also a profile that was archived since.
        phone.writer.update(phone.tables.children, first) { it.copy(archivedAt = Instant.ofEpochMilli(5_000)) }

        assertTrue(pregnancies.undoBirth(id))
        assertEquals(details, profile(id).details)
        assertEquals(PregnancyStatus.ONGOING, pregnancy(id).status)
        assertNull(pregnancy(id).endDate)
        assertEquals(listOf(id), pregnancies.ongoing.first().map { it.pregnancy.id })
        assertEquals(listOf(1, 2), counted(id))
        assertEquals(emptyList<ChildEntity>(), children())
        assertEquals(listOf(null, null), babies(id).map { it.birthDate })
        // Suggested in the form the next time.
        assertEquals(listOf(3400, null), profile(id).unborn.map { it.birthWeightG })
        assertEquals(listOf(null, scan), babies(id).map { it.photoAssetId })
        assertEquals(line, phone.db.inventoryLineDao().findById("line"))

        // Nothing is left to undo.
        assertFalse(pregnancies.undoBirth(id))
        assertFalse(pregnancies.undoBirth("none"))
        pregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth), 2 to BabyBirth(birth, "Mia")))
        assertEquals(listOf(1, 2), profile(id).babyNumbers)
        // The form was empty there.
        assertNull(babies(id)[0].birthWeightG)
    }

    /** The babies are as they were before the birth: only what the birth has set aside comes back. */
    @Test
    fun undoingABirthBringsBackTheBabiesItHasSetAside() = runTest {
        val three = PregnancyDetails(babyCount = 3, names = listOf("Ben", "Mia", null))
        val id = pregnancies.create(three).id
        pregnancies.update(id, three, three.copy(babyCount = 2, names = listOf("Ben", "Mia"), setAside = setOf(3)))
        val before = profile(id)

        pregnancies.recordBirth(id, mapOf(2 to BabyBirth(birth, "Mia")))
        assertEquals(listOf(2), counted(id))
        assertTrue(pregnancies.undoBirth(id))
        assertEquals(listOf(1, 2), counted(id))
        assertEquals(before.details, profile(id).details)

        // Also if the two were entered one after the other.
        pregnancies.recordBirth(id, mapOf(2 to BabyBirth(birth, "Mia")))
        pregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth, "Ben")))
        assertTrue(pregnancies.undoBirth(id))
        assertEquals(listOf(1, 2), counted(id))
    }

    /** What was recorded for the child is hidden meanwhile, and there again with the next birth. */
    @Test
    fun recordsMadeSinceTheBirthAreKept() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        pregnancies.addEntry(id, checkup)
        val baby = pregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth))).single().id
        // Not the entries of the pregnancy itself.
        assertFalse(pregnancies.hasRecordsSinceBirth(id).first())
        val measurement = phone.writer.add(
            phone.tables.measurements,
            MeasurementEntity("measured", baby, birth.plusDays(20), heightCm = 54.0),
        )
        assertTrue(pregnancies.hasRecordsSinceBirth(id).first())

        pregnancies.undoBirth(id)
        assertFalse(pregnancies.hasRecordsSinceBirth(id).first())
        assertEquals(measurement, phone.db.measurementDao().findById("measured"))

        pregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth.plusDays(2))))
        assertEquals(
            listOf("measured"),
            phone.db.timelineDao().observeByChild(baby).first()
                .filter { it.kind == TimelineKind.MEASUREMENT }
                .map { it.id },
        )
    }

    /** The profile of a linked child is its own. The pregnancy stays completed by it. */
    @Test
    fun undoingABirthLeavesALinkedChildAlone() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        pregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth)))
        addChild()
        pregnancies.link("anna", id, 2)

        assertFalse(pregnancies.undoBirth(id))
        assertEquals(birth, child().birthDate)
        assertEquals(PregnancyStatus.BORN, pregnancy(id).status)
        assertEquals(listOf(2), profile(id).babyNumbers)
        assertEquals(listOf(1), profile(id).unborn.map { it.number })
        // Nor is there anything to undo for a pregnancy with only linked children.
        assertFalse(pregnancies.undoBirth(id))
        assertEquals(birth, child().birthDate)
    }

    @Test
    fun aBirthNeedsAPregnancyAndABaby() = runTest {
        assertEquals(emptyList<ChildEntity>(), pregnancies.recordBirth("none", mapOf(1 to BabyBirth(birth))))
        assertEquals(emptyList<ChildEntity>(), children())
        val id = pregnancies.create(PregnancyDetails()).id
        try {
            pregnancies.recordBirth(id, emptyMap())
            fail("Accepted")
        } catch (_: IllegalArgumentException) {
            // As it should be.
        }
        assertEquals(PregnancyStatus.ONGOING, pregnancy(id).status)
    }

    // A child who already has a profile

    private suspend fun addChild(id: String = "anna", name: String? = "Anna") =
        phone.writer.add(phone.tables.children, ChildEntity(id, name = name, birthDate = birth))

    private suspend fun child(id: String = "anna"): ChildEntity = checkNotNull(phone.db.childDao().findById(id))

    /** PREG-08: the profile stays as it is, and there is never an ongoing pregnancy. */
    @Test
    fun aPregnancyIsAddedAfterwards() = runTest {
        val anna = addChild()
        val id = checkNotNull(pregnancies.createFor("anna", dueDate)).id

        assertEquals(anna.copy(pregnancyId = id, babyIndex = 1, sync = child().sync), child())
        assertFalse(child().beganAsPregnancy())
        assertEquals(PregnancyStatus.BORN, pregnancy(id).status)
        assertEquals(birth, pregnancy(id).endDate)
        assertEquals(dueDate, pregnancy(id).dueDate)
        assertEquals(listOf("anna"), babies(id).map { it.id })
        assertEquals(listOf("Anna"), profile(id).names)
        assertEquals(emptyList<PregnancyProfile>(), pregnancies.ongoing.first())
        // Only one.
        assertNull(pregnancies.createFor("anna"))
        assertNull(pregnancies.createFor("nobody"))

        pregnancies.unlink("anna")
        assertEquals(anna.copy(sync = child().sync), child())
        // Not lost: a closed record in Settings.
        assertEquals(PregnancyStatus.CLOSED, pregnancy(id).status)
        assertEquals(listOf(id), pregnancies.notOngoing.first().map { it.pregnancy.id })
        assertTrue(pregnancies.link("anna", id, 1))
        assertEquals(PregnancyStatus.BORN, pregnancy(id).status)
    }

    @Test
    fun twinsWithProfilesShareAPregnancy() = runTest {
        addChild()
        addChild("ben", "Ben")
        val id = checkNotNull(pregnancies.createFor("anna")).id
        assertTrue(pregnancies.link("ben", id, 2))
        assertEquals(listOf("Anna", "Ben"), profile(id).names)

        pregnancies.unlink("anna")
        assertEquals(PregnancyStatus.BORN, pregnancy(id).status)
        assertEquals(listOf("Ben"), profile(id).names)
        assertNull(child().pregnancyId)
    }

    /** It never had a profile of its own, so the baby gets one now, and what is typed for it is kept. */
    @Test
    fun aPregnancyThatWasAddedAfterwardsCanBeReopened() = runTest {
        addChild()
        val id = checkNotNull(pregnancies.createFor("anna", dueDate)).id
        pregnancies.unlink("anna")

        pregnancies.reopen(id)
        assertEquals(PregnancyStatus.ONGOING, pregnancy(id).status)
        assertEquals(listOf(FixedIds.expectedBaby(id, 1)), babies(id).map { it.id })

        val before = profile(id).details
        pregnancies.update(id, before, before.copy(names = listOf("Mia")))
        assertEquals(listOf("Mia"), profile(id).names)
    }

    /** The child takes the place of the profile that was prepared, which is kept. */
    @Test
    fun aChildIsLinkedToAnOngoingPregnancy() = runTest {
        addChild(name = null)
        val id = pregnancies.create(PregnancyDetails(dueDate, babyCount = 2, names = listOf("Ben", "Mia"))).id
        val mia = FixedIds.expectedBaby(id, 2)

        assertTrue(pregnancies.link("anna", id, 2))
        assertEquals(PregnancyStatus.BORN, pregnancy(id).status)
        assertEquals(listOf(2), profile(id).babyNumbers)
        // Not the name of the profile that was prepared.
        assertEquals(listOf(null), profile(id).names)
        assertEquals(listOf(1), profile(id).unborn.map { it.number })
        assertEquals(listOf("anna"), babies(id).filter { it.archivedAt == null }.map { it.id })

        pregnancies.unlink("anna")
        assertEquals(PregnancyStatus.CLOSED, pregnancy(id).status)
        assertEquals(listOf("Mia"), profile(id).names)
        assertEquals(listOf(mia), babies(id).filter { it.archivedAt == null }.map { it.id })
    }

    /** The profile of such a child is that of the pregnancy; there is nothing to undo. */
    @Test
    fun aChildStaysWithThePregnancyItBeganAs() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        val baby = pregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth))).single()
        pregnancies.unlink(baby.id)
        assertEquals(baby, child(baby.id))
        val other = pregnancies.create(PregnancyDetails()).id
        assertFalse(pregnancies.link(baby.id, other, 1))
        assertEquals(PregnancyStatus.ONGOING, pregnancy(other).status)
    }

    // Two phones

    /**
     * Brings the row [id] from [from] to [to] the way the merge engine will (work_plan.md B8): for each
     * field, the later change counts.
     */
    private suspend fun <T : SyncedRow<T>> mergeRow(from: SyncedTable<T>, to: SyncedTable<T>, id: String) {
        val theirs = from.dao.findById(id) ?: return
        val mine = to.dao.findById(id)
        if (mine == null) {
            to.dao.insert(theirs)
            return
        }
        val theirFields = from.fieldsOf(theirs)
        val myClocks = mine.sync.fieldClocks.ofFields()
        val theirClocks = theirs.sync.fieldClocks.ofFields()
        val fields = to.fieldsOf(mine).mapValues { (field, value) ->
            val isTheirsLater = theirClocks.getValue(field) > myClocks.getValue(field)
            if (isTheirsLater) theirFields.getValue(field) else value
        }
        val clocks = myClocks.mapValues { (field, clock) -> maxOf(clock, theirClocks.getValue(field)) }
        val sync = mine.sync.copy(updatedAt = clocks.values.max(), fieldClocks = clocks)
        val json = JsonObject(
            fields + ("id" to JsonPrimitive(id)) + ("sync" to Json.encodeToJsonElement(SyncMeta.serializer(), sync)),
        )
        to.dao.update(Json.decodeFromJsonElement(to.serializer, json))
    }

    /** Both phones know everything afterwards. */
    private suspend fun sync(id: String) {
        val babyIds = (1..PregnancyRepository.MAX_BABIES).map { FixedIds.expectedBaby(id, it) }
        listOf(phone to otherPhone, otherPhone to phone).forEach { (from, to) ->
            mergeRow(from.tables.pregnancies, to.tables.pregnancies, id)
            babyIds.forEach { mergeRow(from.tables.children, to.tables.children, it) }
        }
    }

    /** @param setAside the babies set aside afterwards. */
    private suspend fun change(
        phone: AppDatabaseRule,
        id: String,
        from: Int,
        to: Int,
        name: String? = null,
        setAside: Set<Int> = emptySet(),
    ) {
        val repository = if (phone === otherPhone) otherPregnancies else pregnancies
        val before = PregnancyDetails(babyCount = from, names = List(from) { null })
        val names = List(to) { index -> name.takeIf { index == to - 1 } }
        val after = PregnancyDetails(babyCount = to, names = names, setAside = setAside)
        // Later than everything before on either phone.
        phone.wall.now = maxOf(this.phone.wall.now, otherPhone.wall.now) + 1_000
        repository.update(id, before, after)
    }

    /** "Done when" of WP-5.3: one profile per baby. */
    @Test
    fun twoPhonesThatRaiseTheNumberMeanTheSameBaby() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        sync(id)

        change(phone, id, from = 1, to = 2, name = "Mia")
        change(otherPhone, id, from = 1, to = 3)
        sync(id)
        pregnancies.alignBabies(id)
        otherPregnancies.alignBabies(id)

        listOf(phone, otherPhone).forEach { on ->
            assertEquals(listOf(1, 2, 3).map { FixedIds.expectedBaby(id, it) }, babies(id, on).map { it.id })
            assertEquals(listOf(1, 2, 3), counted(id, on))
        }
    }

    @Test
    fun theLaterNumberCountsIfOnePhoneLowersAndTheOtherRaisesIt() = runTest {
        val id = pregnancies.create(PregnancyDetails(babyCount = 2, names = listOf(null, null))).id
        sync(id)

        change(phone, id, from = 2, to = 1)
        change(otherPhone, id, from = 2, to = 3)
        sync(id)
        // The first phone has archived baby 2, and the other one has not touched it.
        assertEquals(listOf(1, 3), counted(id))
        assertEquals(listOf(1, 2, 3), profile(id).babyNumbers)
        pregnancies.alignBabies(id)
        assertEquals(listOf(1, 2, 3), counted(id))

        sync(id)
        change(phone, id, from = 3, to = 4)
        change(otherPhone, id, from = 3, to = 1)
        sync(id)
        otherPregnancies.alignBabies(id)
        assertEquals(listOf(1), counted(id, otherPhone))
        assertEquals(4, babies(id, otherPhone).size)
    }

    /** Each phone has set aside the baby that the other one kept. The later choice counts on both. */
    @Test
    fun theLaterChoiceCountsIfTwoPhonesSetAsideDifferentBabies() = runTest {
        val id = pregnancies.create(PregnancyDetails(babyCount = 2)).id
        sync(id)

        change(phone, id, from = 2, to = 1, setAside = setOf(2))
        change(otherPhone, id, from = 2, to = 1, setAside = setOf(1))
        sync(id)
        assertEquals(emptyList<Int?>(), counted(id))
        // The right baby is shown even before anything is aligned.
        assertEquals(listOf(2), profile(id).babyNumbers)

        pregnancies.alignBabies(id)
        otherPregnancies.alignBabies(id)
        listOf(phone, otherPhone).forEach { assertEquals(listOf(2), counted(id, it)) }
        sync(id)
        listOf(phone, otherPhone).forEach { assertEquals(listOf(2), counted(id, it)) }
    }

    @Test
    fun theChosenBabyStaysIfTheOtherPhoneAddedOne() = runTest {
        val id = pregnancies.create(PregnancyDetails(babyCount = 2)).id
        sync(id)

        change(otherPhone, id, from = 2, to = 3)
        change(phone, id, from = 2, to = 1, setAside = setOf(1))
        sync(id)
        pregnancies.alignBabies(id)
        otherPregnancies.alignBabies(id)
        listOf(phone, otherPhone).forEach { assertEquals(listOf(2), counted(id, it)) }
    }

    /** Each parent enters what they know: one child, and nothing that only one of them typed is lost. */
    @Test
    fun twoPhonesThatEnterTheSameBirthMeanTheSameChild() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        val baby = FixedIds.expectedBaby(id, 1)
        sync(id)

        phone.wall.now += 1_000
        pregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth, weightG = 3400)))
        otherPhone.wall.now = phone.wall.now + 1_000
        otherPregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth, name = "Mia", lengthCm = 51.0)))
        sync(id)

        listOf(phone, otherPhone).forEach { on ->
            val child = on.db.childDao().observeChildren().first().single()
            assertEquals(baby, child.id)
            assertEquals(listOf(birth, "Mia"), listOf(child.birthDate, child.name))
            assertEquals(listOf(3400, 51.0), listOf<Number?>(child.birthWeightG, child.birthLengthCm))
            assertEquals(PregnancyStatus.BORN, on.db.pregnancyDao().findById(id)?.status)
        }
    }

    /** While the form was open, a sync has brought the name and the gender. */
    @Test
    fun aBirthKeepsWhatAnotherPhoneHasEnteredSinceTheFormWasOpened() = runTest {
        val before = PregnancyDetails(dueDate)
        val id = pregnancies.create(before).id
        val opened = profile(id).unborn
        pregnancies.update(id, before, before.copy(names = listOf("Mia"), genders = mapOf(1 to Gender.GIRL)))

        val born = pregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth)), before = opened).single()

        assertEquals("Mia" to Gender.GIRL, born.name to born.gender)
    }

    /** No one who was born disappears from the pregnancy, whichever phone was later. */
    @Test
    fun everyBornBabyIsCountedIfTheOtherPhoneEnteredOnlyOne() = runTest {
        val id = pregnancies.create(PregnancyDetails(babyCount = 2)).id
        sync(id)

        phone.wall.now += 1_000
        pregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth), 2 to BabyBirth(birth)))
        otherPhone.wall.now = phone.wall.now + 1_000
        otherPregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth)))
        sync(id)

        assertEquals(listOf(1, 2), profile(id).babyNumbers)
        assertEquals(listOf(birth, birth), babies(id).map { it.birthDate })
    }

    /** The change of the other phone is kept, and the birth stays undone on both. */
    @Test
    fun aBirthIsUndoneWhileTheOtherPhoneEditsTheChild() = runTest {
        val id = pregnancies.create(PregnancyDetails(dueDate)).id
        val baby = pregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth, weightG = 3400))).single().id
        sync(id)

        phone.wall.now += 1_000
        assertTrue(pregnancies.undoBirth(id))
        otherPhone.wall.now = phone.wall.now + 1_000
        otherPhone.writer.update(otherPhone.tables.children, baby) { it.copy(name = "Mia", birthWeightG = 3450) }
        sync(id)

        for (on in listOf(phone, otherPhone)) {
            val row = babies(id, on).single()
            assertNull(row.birthDate)
            assertEquals("Mia", row.name)
            assertEquals(3450, row.birthWeightG)
            assertEquals(PregnancyStatus.ONGOING, on.db.pregnancyDao().findById(id)?.status)
            assertEquals(emptyList<ChildEntity>(), on.db.childDao().observeChildren().first())
        }
    }

    /** The later date of birth counts, so the child is there again. It can be undone once more. */
    @Test
    fun aBirthIsUndoneWhileTheOtherPhoneCorrectsItsDate() = runTest {
        val id = pregnancies.create(PregnancyDetails(dueDate)).id
        val baby = pregnancies.recordBirth(id, mapOf(1 to BabyBirth(birth))).single().id
        sync(id)

        phone.wall.now += 1_000
        assertTrue(pregnancies.undoBirth(id))
        otherPhone.wall.now = phone.wall.now + 1_000
        otherPhone.writer.update(otherPhone.tables.children, baby) { it.copy(birthDate = birth.plusDays(1)) }
        sync(id)
        assertEquals(listOf(baby), children().map { it.id })

        phone.wall.now = otherPhone.wall.now + 1_000
        assertTrue(pregnancies.undoBirth(id))
        sync(id)
        for (on in listOf(phone, otherPhone)) {
            assertNull(babies(id, on).single().birthDate)
            assertEquals(PregnancyStatus.ONGOING, on.db.pregnancyDao().findById(id)?.status)
        }
    }

    @Test
    fun babiesWhoseProfilesHaveNotArrivedYetAreCounted() {
        assertEquals(listOf(1, 2), countedBabies(emptyList(), babyCount = 2))
        assertEquals(listOf(1), countedBabies(emptyList(), babyCount = 0))
        val second = ChildEntity(FixedIds.expectedBaby("p", 2), pregnancyId = "p", babyIndex = 2)
        assertEquals(listOf(2), countedBabies(listOf(second), babyCount = 1))
        assertEquals(listOf(1, 2, 3), countedBabies(listOf(second), babyCount = 3))
    }

    /** A child can be archived after its birth, which is no statement about the pregnancy. */
    @Test
    fun aBornBabyIsCountedEvenIfItsProfileIsArchived() {
        val first = ChildEntity(FixedIds.expectedBaby("p", 1), pregnancyId = "p", babyIndex = 1)
        val born = ChildEntity(
            FixedIds.expectedBaby("p", 2),
            birthDate = dueDate,
            pregnancyId = "p",
            babyIndex = 2,
            archivedAt = Instant.EPOCH,
        )
        val setAside = first.copy(archivedAt = Instant.EPOCH)
        assertEquals(listOf(2), countedBabies(listOf(setAside, born), babyCount = 1))
    }

    /** A twin that was deleted for good here and kept on the other phone, which still counts it. */
    @Test
    fun afterTheBirthOnlyTheChildrenOnThisPhoneAreCounted() {
        val pregnancy = PregnancyEntity("p", babyCount = 2)
        val second = ChildEntity(FixedIds.expectedBaby("p", 2), pregnancyId = "p", babyIndex = 2)
        val completed = pregnancy.copy(status = PregnancyStatus.BORN)
        assertEquals(listOf(2), countedBabies(listOf(second.copy(birthDate = dueDate)), completed))
        // Before the birth, or while no child has arrived yet, the number counts.
        assertEquals(listOf(1, 2), countedBabies(listOf(second), pregnancy))
        assertEquals(listOf(1, 2), countedBabies(emptyList(), completed))
    }

    @Test
    fun aligningChangesNothingIfEverythingFits() = runTest {
        val id = pregnancies.create(PregnancyDetails(babyCount = 2)).id
        val before = babies(id)
        pregnancies.alignBabies(id)
        assertEquals(before, babies(id))
    }

    // Closing

    @Test
    fun aClosedRecordLeavesTheProfilesAndCanBeReopened() = runTest {
        val id = pregnancies.create(PregnancyDetails(dueDate, babyCount = 2, note = "a")).id
        val entry = pregnancies.addEntry(id, checkup)
        val babies = babies(id)

        pregnancies.close(id, day, "b")
        assertEquals(emptyList<PregnancyProfile>(), pregnancies.ongoing.first())
        val closed = pregnancies.notOngoing.first().single().pregnancy
        assertEquals(PregnancyStatus.CLOSED, closed.status)
        assertEquals(day, closed.endDate)
        assertEquals("a\nb", closed.note)
        assertEquals(babies, babies(id))
        assertEquals(entry.id, onlyEntry(id).id)
        assertEquals(emptyList<ChildEntity>(), phone.db.childDao().observeExpectedBabies().first())

        pregnancies.reopen(id)
        val open = pregnancies.ongoing.first().single().pregnancy
        assertNull(open.endDate)
        assertEquals(emptyList<PregnancyProfile>(), pregnancies.notOngoing.first())
        assertEquals(babies, phone.db.childDao().observeExpectedBabies().first())
    }

    @Test
    fun closingNeedsNeitherDateNorNote() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        pregnancies.close(id)
        val closed = pregnancies.notOngoing.first().single().pregnancy
        assertNull(closed.endDate)
        assertNull(closed.note)
    }

    @Test
    fun onlyAClosedRecordCanBeReopened() = runTest {
        phone.writer.add(phone.tables.pregnancies, PregnancyEntity("p", status = PregnancyStatus.BORN, endDate = day))
        pregnancies.reopen("p")
        pregnancies.close("p")
        assertEquals(PregnancyStatus.BORN, profile("p").pregnancy.status)
        assertEquals(day, profile("p").pregnancy.endDate)
    }

    // Entries

    @Test
    fun anEntryKeepsEveryValueAsEntered() = runTest {
        val id = pregnancies.create(PregnancyDetails(babyCount = 2)).id
        val details = PregnancyEntryDetails(
            date = day,
            kind = PregnancyEntryKind.CHECKUP,
            title = "Week 12",
            provider = "Dr Weber",
            notes = "All questions answered",
            motherWeightKg = 64.2,
            bloodPressureSystolic = 118,
            bloodPressureDiastolic = 76,
            fundalHeightCm = 12.5,
            babies = mapOf(
                1 to BabyValues(152, 14, 54.1, 18.3, 68.0, 55.5, 7.1, "head down"),
                2 to BabyValues(heartRateBpm = 148),
            ),
        )
        pregnancies.addEntry(id, details)
        assertEquals(details, onlyEntry(id).details)
    }

    @Test
    fun onlyChangedValuesOfAnEntryAreSaved() = runTest {
        val id = pregnancies.create(PregnancyDetails(babyCount = 2)).id
        val before = checkup.copy(motherWeightKg = 64.0, babies = mapOf(1 to BabyValues(heartRateBpm = 150)))
        val entry = pregnancies.addEntry(id, before).id
        phone.writer.update(phone.tables.pregnancyEntries, entry) { it.copy(notes = "from the other phone") }

        val after = before.copy(
            motherWeightKg = null,
            babies = mapOf(1 to BabyValues(heartRateBpm = 152), 2 to BabyValues(position = "head up")),
        )
        pregnancies.updateEntry(entry, before, after)
        assertEquals(after.copy(notes = "from the other phone"), onlyEntry(id).details)

        // Everything taken out again: the babies have no values.
        pregnancies.updateEntry(entry, after, checkup)
        assertEquals(checkup.copy(notes = "from the other phone"), onlyEntry(id).details)
    }

    @Test
    fun aValueMustBeAboveZero() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        listOf(
            checkup.copy(motherWeightKg = 0.0),
            checkup.copy(babies = mapOf(1 to BabyValues(heartRateBpm = -1))),
        ).forEach { details ->
            try {
                pregnancies.addEntry(id, details)
                fail("Accepted")
            } catch (_: IllegalArgumentException) {
                // As it should be.
            }
        }
        assertEquals(emptyList<PregnancyEntry>(), pregnancies.entries(id).first())
    }

    /** CHD-08, PREG-14: the icon until the parents choose, and their choice stays. */
    @Test
    fun aPictureIsTheProfilePhotoOnlyOnceItIsChosen() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        val scan = addAsset("aa")
        val entry = pregnancies.addEntry(id, checkup, listOf(NewMedia(scan, MediaRole.PICTURE, "Waving"))).id
        assertNull(profile(id).picture)

        pregnancies.choosePhoto(id, 1, scan)
        assertEquals(scan, profile(id).picture?.id)
        pregnancies.addEntry(
            id,
            checkup.copy(date = day.plusDays(1)),
            listOf(NewMedia(addAsset("bb"), MediaRole.PICTURE)),
        )
        pregnancies.removeEntry(entry)
        assertEquals(scan, profile(id).picture?.id)

        pregnancies.choosePhoto(id, 1, null)
        assertNull(profile(id).picture)
    }

    /** Where only one picture fits: the first baby that is counted and has a photo. */
    @Test
    fun twinsHaveTheirOwnPhotoAndGender() = runTest {
        val two = PregnancyDetails(
            babyCount = 2,
            names = listOf(null, null),
            genders = mapOf(1 to Gender.GIRL, 2 to Gender.BOY),
        )
        val id = pregnancies.create(two).id
        val (a, b) = listOf(addAsset("aa"), addAsset("bb"))
        assertEquals(Gender.NEUTRAL, profile(id).gender)

        pregnancies.choosePhoto(id, 2, b)
        assertEquals(listOf(null, b), profile(id).babies.map { it.photo?.id })
        assertEquals(b, profile(id).picture?.id)
        pregnancies.choosePhoto(id, 1, a)
        assertEquals(a, profile(id).picture?.id)

        pregnancies.update(id, two, two.copy(babyCount = 1, names = listOf(null), setAside = setOf(1)))
        assertEquals(b, profile(id).picture?.id)
        assertEquals(Gender.BOY, profile(id).gender)
    }

    @Test
    fun theChosenPhotoStaysAfterTheBirth() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        val child = FixedIds.expectedBaby(id, 1)
        val scan = addAsset("aa")
        pregnancies.choosePhoto(id, 1, scan)
        phone.writer.update(phone.tables.pregnancies, id) { it.copy(status = PregnancyStatus.BORN) }
        phone.writer.update(phone.tables.children, child) { it.copy(birthDate = dueDate) }
        assertEquals(scan, phone.db.pictureDao().observeByChild(child).first()?.id)

        // Now it belongs to the child's own profile.
        pregnancies.choosePhoto(id, 1, null)
        assertEquals(scan, phone.db.pictureDao().observeByChild(child).first()?.id)
    }

    @Test
    fun picturesAreAddedTakenOutAndGivenCaptions() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        val entry = pregnancies.addEntry(
            id,
            checkup,
            listOf(NewMedia(addAsset("aa"), MediaRole.PICTURE), NewMedia(addAsset("bb"), MediaRole.PICTURE, "b")),
        ).id
        val (a, b) = onlyEntry(id).media

        pregnancies.updateEntry(
            entry,
            checkup,
            checkup,
            EntryMediaChanges(
                attach = listOf(NewMedia(addAsset("cc"), MediaRole.REPORT, "c")),
                detach = listOf(a.linkId),
                captions = mapOf(b.linkId to null),
            ),
        )
        val media = onlyEntry(id).media
        assertEquals(listOf("bb" to null, "cc" to "c"), media.map { it.asset.sha256 to it.caption })
        assertEquals(listOf(MediaRole.PICTURE, MediaRole.REPORT), media.map { it.role })
    }

    @Test
    fun entriesAreInOrderOfTheirDatesAndCanBeBroughtBack() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        val later = pregnancies.addEntry(id, checkup.copy(date = day.plusDays(9))).id
        val earlier = pregnancies.addEntry(id, checkup.copy(babies = mapOf(1 to BabyValues(150)))).id
        assertEquals(listOf(earlier, later), pregnancies.entries(id).first().map { it.id })

        assertTrue(pregnancies.removeEntry(earlier))
        assertFalse(pregnancies.removeEntry(earlier))
        assertEquals(later, onlyEntry(id).id)

        pregnancies.restoreEntry(earlier)
        assertEquals(BabyValues(150), pregnancies.entries(id).first().first().details.babies[1])
    }
}
